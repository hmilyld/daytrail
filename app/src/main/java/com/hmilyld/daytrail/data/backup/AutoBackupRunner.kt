package com.hmilyld.daytrail.data.backup

import android.content.Context
import android.net.Uri
import com.hmilyld.daytrail.data.diagnostics.DiagnosticLog
import com.hmilyld.daytrail.data.prefs.AutoBackupConfig
import com.hmilyld.daytrail.data.prefs.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 自动备份的编排。
 *
 * 三条触发路径（WorkManager / 打开应用 / 立即执行）全部走 [run]：
 * 「要不要备份」的语义只有这一份，Worker 只负责把进程叫醒。
 *
 * 不在这里判断「有没有新数据」：那需要额外的持久状态与跨天、录制中的计算口径，
 * 收益只是省一次每周几十 MB 的写入，不值。真正防止目录无限增长的是保留策略。
 */
class AutoBackupRunner(
    private val context: Context,
    private val manager: BackupManager,
    private val settingsStore: SettingsStore,
    private val tree: AutoBackupTree,
    private val log: DiagnosticLog,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _running = MutableStateFlow(false)

    /** 「立即执行一次」按钮据此显示进度，避免连点。 */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /**
     * 读取目标文件夹的实时状态。
     *
     * 界面用它显示「下载 / DayTrail」与「授权已失效」，不直接碰 SAF。
     */
    suspend fun destination(treeUriText: String?): AutoBackupDestination? =
        withContext(Dispatchers.IO) {
            val text = treeUriText?.takeIf { it.isNotBlank() } ?: return@withContext null
            val uri = Uri.parse(text)
            AutoBackupDestination(
                displayName = tree.displayName(uri),
                hasPermission = tree.hasPermission(uri),
            )
        }

    /**
     * 用户选完文件夹后立刻落授权并做可写探测。
     *
     * 当场发现只读 provider、配额受限的账号、刚被系统收回的授权——
     * 留到第一次备份再失败，用户早就忘了自己选过什么。
     */
    suspend fun adoptDestination(uri: Uri): AutoBackupDestinationResult =
        withContext(Dispatchers.IO) {
            val granted =
                runCatching { tree.takePersistablePermission(uri) }.isSuccess
            if (!granted || !tree.hasPermission(uri)) {
                return@withContext AutoBackupDestinationResult.PermissionDenied
            }
            if (!tree.probeWritable(uri)) {
                return@withContext AutoBackupDestinationResult.NotWritable
            }
            AutoBackupDestinationResult.Ready
        }

    suspend fun run(
        trigger: AutoBackupTrigger,
        ignoreSchedule: Boolean = false,
    ): AutoBackupOutcome =
        withContext(Dispatchers.IO) {
            if (!_running.compareAndSet(expect = false, update = true)) {
                return@withContext AutoBackupOutcome.Skipped(AutoBackupSkip.BUSY)
            }
            try {
                execute(trigger, ignoreSchedule)
            } finally {
                _running.value = false
            }
        }

    private suspend fun execute(
        trigger: AutoBackupTrigger,
        ignoreSchedule: Boolean,
    ): AutoBackupOutcome {
        val state = settingsStore.autoBackupState()
        val config = state.config

        // 手动执行不受开关限制：用户已经明确点了按钮，静默什么都不做是最糟的反馈。
        val manual = ignoreSchedule
        if (!config.enabled && !manual) return AutoBackupOutcome.Skipped(AutoBackupSkip.DISABLED)

        val now = clock()
        if (!manual) {
            val skip =
                when (trigger) {
                    // 周期任务：WorkManager 保证不早跑，只挡同一轮里的重复。
                    AutoBackupTrigger.WORKER ->
                        !AutoBackupPlan.isWorkerRunUseful(
                            nowMs = now,
                            lastSuccessAtMs = state.lastSuccessAtMs,
                            lastAttemptAtMs = state.lastAttemptAtMs,
                        )
                    // 打开应用补跑：按「距上次成功多久」判断，并用尝试时间做失败节流。
                    AutoBackupTrigger.APP_OPEN, AutoBackupTrigger.MANUAL ->
                        AutoBackupPlan.isDue(
                            nowMs = now,
                            lastSuccessAtMs = state.lastSuccessAtMs,
                            lastAttemptAtMs = state.lastAttemptAtMs,
                            intervalDays = config.intervalDays,
                        ) is AutoBackupPlan.Verdict.NotYet
                }
            if (skip) return AutoBackupOutcome.Skipped(AutoBackupSkip.NOT_DUE)
        }

        // 行踪数据写进用户文件夹（可能被网盘同步），撤回同意后必须停手。
        if (!settingsStore.privacyAccepted.first()) {
            return AutoBackupOutcome.Skipped(AutoBackupSkip.PRIVACY_NOT_ACCEPTED)
        }

        val treeText = config.treeUri
        if (treeText.isNullOrBlank()) {
            // 开关开着却没有目录：界面会挡住这条路径，走到这里说明配置被写坏了。
            return fail(now, AutoBackupStatus.NO_DESTINATION, trigger)
        }

        val treeUri = Uri.parse(treeText)
        return try {
            val result =
                manager.tryWithBackupLock {
                    // 恢复准备也持有这把锁；在锁里再看一次，避免刚 staged 完就插进来备份旧库。
                    if (BackupRestore.paths(context).pending.exists()) {
                        return@tryWithBackupLock AutoBackupOutcome.Skipped(
                            AutoBackupSkip.PENDING_RESTORE,
                        )
                    }
                    write(treeUri, config, now, trigger)
                }
            result ?: AutoBackupOutcome.Skipped(AutoBackupSkip.BUSY)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            fail(now, classify(error), trigger)
        }
    }

    private suspend fun write(
        treeUri: Uri,
        config: AutoBackupConfig,
        nowMs: Long,
        trigger: AutoBackupTrigger,
    ): AutoBackupOutcome {
        manager.clearStaleSnapshots()

        val entries = tree.list(treeUri)
        // 上次被中断留下的半成品。互斥保证此刻没有别的实例在写。
        entries
            .filter { AutoBackupRetention.isOrphan(it.name) }
            .forEach { tree.delete(treeUri, it.documentId) }

        val finalName =
            BackupNaming.uniqueFileName(
                base = BackupNaming.autoFileName(nowMs),
                existing = entries.map { it.name }.toSet(),
            )

        // 支持改名才走 `.part`：否则「写成功但改名失败」会让保留策略认不出这份备份。
        val usePart = tree.supportsRename(treeUri)
        val document = tree.createFile(treeUri, if (usePart) "$finalName.part" else finalName)
        val documentId = tree.documentIdOf(document)

        val size =
            try {
                var written = 0L
                context.contentResolver.openOutputStream(document)?.use { raw ->
                    val counting = CountingOutputStream(raw)
                    manager.writeArchiveTo(counting, nowMs)
                    written = counting.count
                } ?: throw IOException("无法打开备份文件")
                written
            } catch (error: Exception) {
                // 半成品不能留在目录里：既占地方，也会让用户以为备份成功了。
                tree.delete(treeUri, documentId)
                throw error
            }

        if (usePart && !tree.rename(treeUri, documentId, finalName)) {
            tree.delete(treeUri, documentId)
            throw IOException("目标文件夹不支持改名")
        }

        settingsStore.markAutoBackupSuccess(nowMs, size)

        // 清理旧份失败不影响这次备份的结论：数据已经安全落盘。
        val deleted = runCatching { prune(treeUri, config.keepCount) }.getOrDefault(0)

        log.record(
            CATEGORY,
            "auto ok ${size / 1024}KB deleted=$deleted trigger=${trigger.name}",
        )
        return AutoBackupOutcome.Done(sizeBytes = size, deletedOldFiles = deleted)
    }

    /** 只删 `daytrail-auto-` 前缀的旧份，用户自己放进文件夹的东西一律不碰。 */
    private fun prune(
        treeUri: Uri,
        keepCount: Int,
    ): Int {
        val entries = tree.list(treeUri)
        val doomed =
            AutoBackupRetention
                .toDelete(
                    files = entries.map { it.toFile() },
                    keepCount = keepCount,
                ).toSet()
        if (doomed.isEmpty()) return 0
        return entries.count { entry ->
            entry.name in doomed &&
                tree.delete(treeUri, entry.documentId)
        }
    }

    private suspend fun fail(
        atMs: Long,
        status: AutoBackupStatus,
        trigger: AutoBackupTrigger,
    ): AutoBackupOutcome {
        settingsStore.markAutoBackupFailure(atMs, status)
        log.record(CATEGORY, "auto fail ${status.name} trigger=${trigger.name}")
        return AutoBackupOutcome.Failed(status)
    }

    /**
     * 从异常反推失败原因。
     *
     * 授权失效只能是 `SecurityException`——**不能**只看持久授权列表：目录被删掉时
     * 授权仍然在，问题要等写入才暴露。空间不足在 Android 的 `java.io` 上拿不到 errno，
     * 只能认 provider 抛上来的消息。
     */
    private fun classify(error: Throwable): AutoBackupStatus =
        when {
            error is SecurityException -> AutoBackupStatus.PERMISSION_LOST
            error.isNoSpace() -> AutoBackupStatus.NO_SPACE
            else -> AutoBackupStatus.FAILED
        }

    private fun Throwable.isNoSpace(): Boolean =
        generateSequence(this) { it.cause }.any { cause ->
            val message = cause.message ?: return@any false
            message.contains("ENOSPC", ignoreCase = true) ||
                message.contains("No space", ignoreCase = true)
        }

    private companion object {
        /** 诊断日志的分类名。与记录服务、推送共用同一张表，只靠这个字段区分。 */
        const val CATEGORY = "backup"
    }
}
