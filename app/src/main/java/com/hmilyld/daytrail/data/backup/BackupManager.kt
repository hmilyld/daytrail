package com.hmilyld.daytrail.data.backup

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.hmilyld.daytrail.BuildConfig
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.db.DayTrailDatabase
import com.hmilyld.daytrail.data.prefs.RecordingState
import com.hmilyld.daytrail.data.prefs.SettingsStore
import com.hmilyld.daytrail.location.RecordingStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant

/** 备份结果。 */
sealed interface BackupResult {
    data class Success(
        val tableRowCounts: Map<String, Long>,
        val sizeBytes: Long,
    ) : BackupResult

    data class Failure(
        val message: String,
    ) : BackupResult
}

/** 恢复前的校验结果，界面据此决定直接恢复还是先弹二次确认。 */
data class RestoreInspection(
    val manifest: BackupManifest,
    val check: ManifestCheck,
    val rowCounts: Map<String, Long>,
    /**
     * 备份里的设置文件是否读得出来。
     *
     * 读不出来**不阻断恢复**：数据库才是用户要找的东西，设置丢了重设一次就好；
     * 为了一份坏掉的设置文件拒绝整份备份，等于让用户拿不回轨迹。
     * 界面必须在确认页与完成页都把这件事说清楚，不能静默沿用旧设置。
     */
    val settingsReadable: Boolean = true,
)

sealed interface InspectionResult {
    data class Ready(
        val inspection: RestoreInspection,
    ) : InspectionResult

    data class Rejected(
        val reason: String,
    ) : InspectionResult
}

sealed interface RestorePrepareResult {
    data class Success(
        val manifest: BackupManifest,
        val rowCounts: Map<String, Long>,
        /** 设置是否跟着恢复了。false 时界面要告诉用户「设置未恢复」。 */
        val settingsRestored: Boolean,
    ) : RestorePrepareResult

    data class Failure(
        val message: String,
    ) : RestorePrepareResult
}

/**
 * 备份 / 恢复的 Android 胶水层。
 *
 * 纯逻辑（manifest 校验、zip 防护、启动期文件替换）都在同包的其他类里，
 * 这里只负责 SAF、SQLite 一致性快照、行数和 SHA-256。
 *
 * 所有大文件都走流式：长期用户的数据库可能有几十上百 MB，
 * 一次性读入内存会在低内存设备上 OOM。
 */
class BackupManager(
    private val context: Context,
    private val database: DayTrailDatabase,
    private val settingsStore: SettingsStore,
    private val recordingState: RecordingStateHolder,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 备份互斥锁。
     *
     * 手动备份、恢复前的安全备份、自动备份三者都会跑 `VACUUM INTO`：
     * 两个同时进行会在 cache 里抢同一个目录，也白白消耗两倍 IO。
     * 自动备份用 [tryWithBackupLock]（撞上就跳过本轮），手动备份阻塞等待——
     * 用户主动点的那次不能被静默丢弃。
     */
    private val backupMutex = Mutex()

    fun suggestedName(): String = BackupNaming.suggestedFileName(System.currentTimeMillis())

    suspend fun backup(uri: Uri): BackupResult =
        withContext(Dispatchers.IO) {
            backupMutex.withLock { backupLocked(uri) }
        }

    private suspend fun backupLocked(uri: Uri): BackupResult =
        try {
            val createdAt = System.currentTimeMillis()
            var size = 0L
            val manifest =
                context.contentResolver.openOutputStream(uri)?.use { raw ->
                    val counting = CountingOutputStream(raw)
                    val written = writeArchive(counting, createdAt)
                    size = counting.count
                    written
                } ?: return BackupResult.Failure(
                    context.getString(R.string.backup_write_failed),
                )
            settingsStore.setLastBackupAt(createdAt)
            BackupResult.Success(manifest.tableRowCounts, size)
        } catch (error: Exception) {
            BackupResult.Failure(
                error.message ?: context.getString(R.string.backup_write_failed),
            )
        }

    /** 恢复前自动备份当前数据用。写到应用私有 cache，不需要 SAF。 */
    suspend fun backupTo(file: File): BackupResult =
        withContext(Dispatchers.IO) {
            backupMutex.withLock { backupToLocked(file) }
        }

    private suspend fun backupToLocked(file: File): BackupResult =
        try {
            file.parentFile?.mkdirs()
            val manifest =
                file.outputStream().use { raw ->
                    writeArchive(raw, System.currentTimeMillis())
                }
            BackupResult.Success(manifest.tableRowCounts, file.length())
        } catch (error: Exception) {
            BackupResult.Failure(
                error.message ?: context.getString(R.string.backup_write_failed),
            )
        }

    /**
     * 自动备份的入口：拿不到锁就返回 null。
     *
     * 用 `tryLock` 而不是排队：自动备份迟到几个小时没有损失，
     * 但让它在用户手动备份后面排队，会让「备份中」的状态看起来卡住。
     */
    internal suspend fun <T> tryWithBackupLock(block: suspend () -> T): T? {
        if (!backupMutex.tryLock()) return null
        return try {
            block()
        } finally {
            backupMutex.unlock()
        }
    }

    /**
     * 自动备份用：把归档流式写到已打开的 [output]。
     *
     * 调用方负责拿锁与目标文件的生命周期；这里只做快照与组装。
     */
    internal suspend fun writeArchiveTo(
        output: OutputStream,
        createdAtMs: Long,
    ): BackupManifest = writeArchive(output, createdAtMs)

    /**
     * 清掉上次被中断留下的快照。
     *
     * 手动备份几个月才一次，残留可以忽略；自动备份每天一次，杀进程一次就多一份
     * 和数据库等大的文件。调用方必须已经持有备份锁，否则可能删掉正在写的快照。
     */
    internal fun clearStaleSnapshots() {
        val dir = File(context.cacheDir, SNAPSHOT_DIR)
        dir.listFiles()?.forEach { file -> file.delete() }
    }

    /** 只读校验，不改任何数据。 */
    suspend fun inspect(uri: Uri): InspectionResult =
        withContext(Dispatchers.IO) {
            val snapshot = inspectArchive(uri)
            when (snapshot) {
                is InspectionSnapshot.Failure ->
                    InspectionResult.Rejected(snapshot.reason)
                is InspectionSnapshot.Ready ->
                    InspectionResult.Ready(
                        RestoreInspection(
                            manifest = snapshot.manifest,
                            check = snapshot.check,
                            rowCounts = snapshot.rowCounts,
                            settingsReadable = snapshot.settingsReadable,
                        ),
                    )
            }
        }

    /**
     * 准备恢复：先校验并把数据库流式写到临时文件，再自动备份当前数据，
     * 最后提交 staged 文件并应用设置。真正替换发生在下次启动。
     */
    suspend fun prepareRestore(
        uri: Uri,
        allowDifferentApplicationId: Boolean,
    ): RestorePrepareResult =
        withContext(Dispatchers.IO) {
            backupMutex.withLock { prepareRestoreLocked(uri, allowDifferentApplicationId) }
        }

    private suspend fun prepareRestoreLocked(
        uri: Uri,
        allowDifferentApplicationId: Boolean,
    ): RestorePrepareResult {
        if (recordingState.state.value != RecordingState.IDLE) {
            return RestorePrepareResult.Failure(
                context.getString(R.string.backup_recording_blocked),
            )
        }

        val paths = BackupRestore.paths(context)
        val temp = File(paths.db.parentFile, BackupRestore.TEMP_NAME)
        temp.parentFile?.mkdirs()
        temp.delete()

        val staged = stageArchive(uri, temp, allowDifferentApplicationId)
        if (staged is StageResult.Failure) {
            temp.delete()
            return RestorePrepareResult.Failure(staged.reason)
        }
        val ready = staged as StageResult.Ready

        // 当前数据必须能成功备份，否则中止恢复——这是最后一道保险。
        val safety =
            backupToLocked(File(context.cacheDir, "restore-backup/daytrail-before-restore.zip"))
        if (safety is BackupResult.Failure) {
            temp.delete()
            return RestorePrepareResult.Failure(
                context.getString(R.string.backup_restore_safety_failed, safety.message),
            )
        }

        val committed =
            runCatching {
                if (paths.restore.exists()) paths.restore.delete()
                if (!temp.renameTo(paths.restore)) error("无法写入恢复文件")
                BackupRestore.writePending(paths, ready.manifest.createdAt)
            }
        if (committed.isFailure) {
            temp.delete()
            return RestorePrepareResult.Failure(
                committed.exceptionOrNull()?.message
                    ?: context.getString(R.string.backup_write_failed),
            )
        }

        // 设置写失败不回滚数据库：备份文件本身是完好的，用户可以再试一次。
        // settings 为 null 表示设置文件读不出来，直接跳过；写入失败也要如实上报，
        // 否则完成页会告诉用户「设置已恢复」，而实际上档位和外观都没变。
        val settingsRestored =
            ready.settings?.let { settings ->
                runCatching { settingsStore.applyBackupSettings(settings) }.isSuccess
            } ?: false
        return RestorePrepareResult.Success(
            manifest = ready.manifest,
            rowCounts = ready.manifest.tableRowCounts,
            settingsRestored = settingsRestored,
        )
    }

    // ---- 读取与校验 ----

    private sealed interface InspectionSnapshot {
        data class Ready(
            val manifest: BackupManifest,
            val check: ManifestCheck,
            val rowCounts: Map<String, Long>,
            val settingsReadable: Boolean,
        ) : InspectionSnapshot

        data class Failure(
            val reason: String,
        ) : InspectionSnapshot
    }

    /** 流式读取：manifest/settings 很小，db 边读边算 SHA-256。 */
    private fun inspectArchive(uri: Uri): InspectionSnapshot {
        var manifestBytes: ByteArray? = null
        var settingsBytes: ByteArray? = null
        var dbSha: String? = null

        val result =
            readArchive(uri) { name, data ->
                when (name) {
                    BackupArchive.MANIFEST -> manifestBytes = data.readBytes()
                    BackupArchive.SETTINGS -> settingsBytes = data.readBytes()
                    BackupArchive.DATABASE -> dbSha = sha256(data)
                }
            }
        if (result is ArchiveResult.Failure) {
            return InspectionSnapshot.Failure(
                reasonText(result.reason),
            )
        }

        // settings 读不出来不再拒绝恢复：数据是用户要找的东西，设置丢了重设一次就行。
        // 这里只记下这个事实，由界面在确认页与完成页明确提示，不静默沿用旧设置。
        val settingsReadable =
            settingsBytes?.toString(Charsets.UTF_8)?.let { parseSettings(it) != null } ?: false
        val manifest =
            manifestBytes
                ?.toString(Charsets.UTF_8)
                ?.let { BackupManifest.parse(it) }
                ?: return InspectionSnapshot.Failure(
                    context.getString(R.string.backup_reason_manifest),
                )
        val check = manifest.check(DayTrailDatabase.DB_VERSION, BuildConfig.APPLICATION_ID)
        manifest.rejectReason(check)?.let { reason ->
            return InspectionSnapshot.Failure(reasonText(reason))
        }
        val actualSha =
            dbSha
                ?: return InspectionSnapshot.Failure(
                    context.getString(R.string.backup_reason_missing),
                )
        if (!actualSha.equals(manifest.dbSha256, ignoreCase = true)) {
            return InspectionSnapshot.Failure(context.getString(R.string.backup_reason_sha))
        }
        return InspectionSnapshot.Ready(manifest, check, manifest.tableRowCounts, settingsReadable)
    }

    private sealed interface StageResult {
        data class Ready(
            val manifest: BackupManifest,
            /** 读不出来就是 null——数据库照常恢复，设置不恢复。 */
            val settings: BackupSettings?,
        ) : StageResult

        data class Failure(
            val reason: String,
        ) : StageResult
    }

    /**
     * 把 db 流式写到 [temp]，同时算 SHA-256；全部校验通过才返回 Ready。
     * 任何一步失败都只删临时文件，不碰 `.restore` 和当前数据库。
     */
    private fun stageArchive(
        uri: Uri,
        temp: File,
        allowDifferentApplicationId: Boolean,
    ): StageResult {
        var manifestBytes: ByteArray? = null
        var settingsBytes: ByteArray? = null
        var dbSha: String? = null

        val result =
            readArchive(uri) { name, data ->
                when (name) {
                    BackupArchive.MANIFEST -> manifestBytes = data.readBytes()
                    BackupArchive.SETTINGS -> settingsBytes = data.readBytes()
                    BackupArchive.DATABASE -> {
                        val digest = MessageDigest.getInstance("SHA-256")
                        temp.outputStream().buffered().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val read = data.read(buffer)
                                if (read < 0) break
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                            }
                        }
                        dbSha = digest.digest().toHex()
                    }
                }
            }
        if (result is ArchiveResult.Failure) {
            return StageResult.Failure(reasonText(result.reason))
        }

        val manifest =
            manifestBytes
                ?.toString(Charsets.UTF_8)
                ?.let { BackupManifest.parse(it) }
                ?: return StageResult.Failure(context.getString(R.string.backup_reason_manifest))
        val check = manifest.check(DayTrailDatabase.DB_VERSION, BuildConfig.APPLICATION_ID)
        manifest.rejectReason(check)?.let { return StageResult.Failure(reasonText(it)) }
        if (check.needsAppIdConfirmation && !allowDifferentApplicationId) {
            return StageResult.Failure(context.getString(R.string.backup_reason_app_id))
        }
        val actualSha =
            dbSha ?: return StageResult.Failure(context.getString(R.string.backup_reason_missing))
        if (!actualSha.equals(manifest.dbSha256, ignoreCase = true)) {
            return StageResult.Failure(context.getString(R.string.backup_reason_sha))
        }
        // 设置读不出来也继续：丢掉设置比丢掉整份数据好得多；
        // 调用方据 null 判断「设置未恢复」，在完成页告诉用户。
        val settings =
            settingsBytes
                ?.toString(Charsets.UTF_8)
                ?.let { parseSettings(it) }
        return StageResult.Ready(manifest, settings)
    }

    private fun readArchive(
        uri: Uri,
        onEntry: (name: String, data: InputStream) -> Unit,
    ): ArchiveResult =
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                BackupArchive.read(input, onEntry)
            } ?: ArchiveResult.Failure(ArchiveFailure.MALFORMED_ZIP)
        } catch (_: Exception) {
            ArchiveResult.Failure(ArchiveFailure.MALFORMED_ZIP)
        }

    // ---- 写入 ----

    private suspend fun writeArchive(
        output: OutputStream,
        createdAtMs: Long,
    ): BackupManifest {
        val snapshot = snapshotDatabase()
        try {
            ensureSpace(snapshot.length())
            val createdAt = Instant.ofEpochMilli(createdAtMs).toString()
            val counts = database.rowCounts(BackupManifest.TABLES)
            val settings = settingsStore.backupSnapshot(createdAtMs)
            val manifest =
                BackupManifest(
                    formatVersion = BackupManifest.FORMAT_VERSION,
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    dbVersion = DayTrailDatabase.DB_VERSION,
                    applicationId = BuildConfig.APPLICATION_ID,
                    createdAt = createdAt,
                    tableRowCounts = counts,
                    dbSha256 = sha256(snapshot),
                )
            BackupArchive.writeStreaming(
                output = output,
                manifest = BackupManifest.encode(manifest).toByteArray(Charsets.UTF_8),
                database = snapshot,
                settings = json.encodeToString(settings).toByteArray(Charsets.UTF_8),
            )
            return manifest
        } finally {
            snapshot.delete()
        }
    }

    /** 一致性快照：VACUUM INTO 不关闭数据库，也不影响正在进行的录制。 */
    private fun snapshotDatabase(): File {
        val dir = File(context.cacheDir, SNAPSHOT_DIR)
        dir.mkdirs()
        val target = File(dir, "snapshot-${System.currentTimeMillis()}.db")
        if (target.exists()) target.delete()
        val escaped = target.absolutePath.replace("'", "''")
        val ok =
            runCatching {
                database.openHelper.writableDatabase.execSQL("VACUUM INTO '$escaped'")
            }.isSuccess
        if (!ok) {
            // 老设备或特殊 ROM 不支持 VACUUM INTO：先 FULL checkpoint 再复制主库。
            database.openHelper.writableDatabase.execSQL("PRAGMA wal_checkpoint(FULL)")
            context.getDatabasePath(DayTrailDatabase.NAME).copyTo(target, overwrite = true)
        }
        return target
    }

    private fun ensureSpace(needed: Long) {
        val dir = File(context.cacheDir, SNAPSHOT_DIR)
        val available = StatFs(dir.absolutePath).availableBytes
        // 快照 + zip 各占一份，留 2 倍余量。
        if (available < needed * 2) {
            error(context.getString(R.string.backup_no_space))
        }
    }

    private fun parseSettings(text: String): BackupSettings? =
        runCatching { json.decodeFromString<BackupSettings>(text) }.getOrNull()

    private fun sha256(file: File): String = file.inputStream().buffered().use { sha256(it) }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }

    private fun reasonText(reason: ArchiveFailure): String =
        context.getString(
            when (reason) {
                ArchiveFailure.UNSAFE_NAME -> R.string.backup_reason_unsafe
                ArchiveFailure.UNKNOWN_ENTRY -> R.string.backup_reason_unknown
                ArchiveFailure.ENTRY_TOO_LARGE, ArchiveFailure.TOTAL_TOO_LARGE ->
                    R.string.backup_reason_too_large
                ArchiveFailure.MISSING_ENTRY -> R.string.backup_reason_missing
                ArchiveFailure.MALFORMED_ZIP -> R.string.backup_reason_malformed
            },
        )

    private fun reasonText(reason: ManifestReject): String =
        context.getString(
            when (reason) {
                ManifestReject.FORMAT_TOO_NEW -> R.string.backup_reject_format
                ManifestReject.DB_TOO_NEW -> R.string.backup_reject_db
                ManifestReject.TABLES_INCOMPLETE -> R.string.backup_reject_tables
            },
        )

    private companion object {
        /** 一致性快照与磁盘余量检查都落在这个目录（`cacheDir/backup`）。 */
        const val SNAPSHOT_DIR = "backup"
    }
}

/** 计数字节数，用于报告备份文件大小。 */
internal class CountingOutputStream(
    private val delegate: OutputStream,
) : OutputStream() {
    var count = 0L
        private set

    override fun write(value: Int) {
        delegate.write(value)
        count++
    }

    override fun write(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ) {
        delegate.write(buffer, offset, length)
        count += length
    }

    override fun flush() {
        delegate.flush()
    }

    override fun close() {
        delegate.close()
    }
}
