package com.hmilyld.daytrail.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.backup.AutoBackupStatus
import com.hmilyld.daytrail.data.backup.BackupSettings
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.location.SamplingProfilesState
import com.hmilyld.daytrail.location.TempoProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 主题模式。
 *
 * 默认跟随系统。用户可在设置页强制浅色或深色——
 * 地图类应用在户外强光下，强制浅色往往比跟随系统更易读。
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** 主题色种子。默认「苔石」使用路石图标的手工暖纸方案；其余种子只派生强调色族并在暖纸底上轻微染色。 */
enum class ThemeAccent {
    CAIRN,
    TEAL,
    PURPLE,
    ROSE,
    SLATE,
}

/** 底部导航样式：悬浮玻璃胶囊，或占一条高度的标准 Material 底栏（兼容 / 省电回退）。 */
enum class NavStyle {
    GLASS,
    STANDARD,
}

/**
 * 一次记录会话的状态。
 *
 * 注意：这个状态**不持久化**。它是进程内的运行状态，由 RecordingService 持有。
 * 早期版本把它写进 DataStore，导致进程被杀后重开时界面仍显示「记录中」，
 * 但服务早已不存在，用户以为在记录其实没有。见 AppContainer.recordingState。
 */
enum class RecordingState {
    IDLE,
    RECORDING,
    PAUSED,
}

private val Context.dataStore: DataStore<Preferences> by
    preferencesDataStore(name = "daytrail_settings")

/**
 * 用户设置的唯一读写入口。全部通过 DataStore，不碰 SharedPreferences。
 *
 * 只存「跨会话仍然有效」的设置；运行状态不放这里。
 */
class SettingsStore(
    private val context: Context,
) {
    /**
     * 采样模式列表与当前选中项。
     *
     * 默认值的唯一真值来源是 [SamplingProfiles]；这里只负责读写与迁移。
     * 旧用户没有新键时按旧 `sampling_tier` ordinal 选中对应内置项（一次迁移，不写回）。
     */
    val samplingProfiles: Flow<SamplingProfilesState> =
        context.dataStore.data
            .map { prefs -> samplingStateOf(prefs) }
            .distinctUntilChanged()

    /**
     * 长时间静止时自动降到 1 小时一次采样。
     *
     * 默认开启：夜里不动的时候按 10 分钟采一晚上没有任何信息量。
     * 关掉之后采样间隔只由速度决定，回到旧行为。
     */
    val autoSleep: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_AUTO_SLEEP] ?: true }

    /**
     * 连上 WiFi 时整体暂停采样。
     *
     * 默认开启：家、公司、商场的 WiFi 覆盖范围内，采到的点只有漂移与纠偏，
     * 而室内每次定位都可能空搜 GNSS 十几秒。关掉之后回到纯粹按速度采样的旧行为，
     * 适合手机连着车载或随身 WiFi 的场景——那意味着全程 WiFi 在线。
     */
    val parkOnWifi: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_PARK_ON_WIFI] ?: true }

    /**
     * 历史停留的地点归属是否已经回填过。
     *
     * 用持久标志而不是「地点表是否为空」：一个从来没有 8 分钟停留的用户
     * 地点表永远是空的，每次启动都会把所有日期重算一遍。
     */
    val placesBackfillDone: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_PLACES_BACKFILL] ?: false }

    /**
     * 用户上次是否在记录（意图，不是运行状态）。
     *
     * 只用于开机提醒；界面的「记录中」仍然只看内存状态（4.11）。
     */
    val recordingIntent: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_RECORDING_INTENT] ?: false }

    val onboardingCompleted: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_ONBOARDING_COMPLETED] ?: false }

    /**
     * 用户是否已同意隐私政策，且已单独同意处理行踪轨迹（敏感个人信息）。
     *
     * 这是**记录功能与地图初始化**的前置条件：
     * - `DayTrailApplication` 据此决定给高德 SDK 传 true 还是 false；
     * - `DayTrailApp` 据此决定进引导页还是主界面（升级到引入同意的版本时，
     *   老用户会重新走一遍引导）。
     */
    val privacyAccepted: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_PRIVACY_ACCEPTED] ?: false }

    /** 启动时自动检查更新。默认开：开源应用的更新提示越少打扰越好，但不能没有。 */
    val autoUpdateCheck: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_AUTO_UPDATE] ?: true }

    /**
     * 上次「尝试」检查更新的时间（不管成功与否都算）。
     *
     * 记的是尝试而不是成功：限流期间如果只在成功时记录，每次启动都会再撞一次。
     * 网络不通的情况由 [UpdateChecker] 单独处理，不写这个值。
     */
    val lastUpdateCheckAt: Flow<Long> =
        context.dataStore.data.map { prefs -> prefs[KEY_LAST_UPDATE_CHECK] ?: 0L }

    /** 用户点过「稍后」的版本，之后不再自动提示。 */
    val skippedUpdateVersion: Flow<String?> =
        context.dataStore.data.map { prefs -> prefs[KEY_SKIPPED_UPDATE] }

    val themeMode: Flow<ThemeMode> =
        context.dataStore.data.map { prefs ->
            val ordinal = prefs[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.ordinal
            ThemeMode.entries.getOrElse(ordinal) { ThemeMode.SYSTEM }
        }

    val themeAccent: Flow<ThemeAccent> =
        context.dataStore.data.map { prefs ->
            val ordinal = prefs[KEY_THEME_ACCENT] ?: ThemeAccent.CAIRN.ordinal
            ThemeAccent.entries.getOrElse(ordinal) { ThemeAccent.CAIRN }
        }

    val navStyle: Flow<NavStyle> =
        context.dataStore.data.map { prefs ->
            val ordinal = prefs[KEY_NAV_STYLE] ?: NavStyle.GLASS.ordinal
            NavStyle.entries.getOrElse(ordinal) { NavStyle.GLASS }
        }

    /** 切换底部导航标签时是否震动一下。默认开启；属于设备偏好，不进备份也不在 DataStore 外存副本。 */
    val navHaptics: Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[KEY_NAV_HAPTICS] ?: true }

    /** 上次备份时间（毫秒），0 表示从未备份。只进白名单，不参与 SDK 初始化。 */
    val lastBackupAt: Flow<Long> =
        context.dataStore.data.map { prefs -> prefs[KEY_LAST_BACKUP_AT] ?: 0L }

    /**
     * 自动备份配置。
     *
     * 与 [lastBackupAt] 分开：那是「结果」，这里是「用户的选择」。
     * 也不进 [BackupSettings] 白名单——目录 URI 是设备相关的。
     */
    val autoBackupConfig: Flow<AutoBackupConfig> =
        context.dataStore.data.map { prefs -> autoBackupConfigOf(prefs) }

    /** 上次成功时间（毫秒），0 表示还没成功过一次。 */
    val lastAutoBackupAt: Flow<Long> =
        context.dataStore.data.map { prefs -> prefs[KEY_LAST_AUTO_BACKUP_AT] ?: 0L }

    /** 上次文件大小，用于界面估算「保留 N 份约占多少」。 */
    val lastAutoBackupSize: Flow<Long> =
        context.dataStore.data.map { prefs -> prefs[KEY_LAST_AUTO_BACKUP_SIZE] ?: 0L }

    /** 上次尝试时间（成功或失败），界面用它算出真实的下次重试时间。 */
    val lastAutoBackupAttemptAt: Flow<Long> =
        context.dataStore.data.map { prefs -> prefs[KEY_LAST_AUTO_BACKUP_ATTEMPT_AT] ?: 0L }

    /** 上次结果。null 表示还没跑过。 */
    val lastAutoBackupStatus: Flow<AutoBackupStatus?> =
        context.dataStore.data.map { prefs ->
            AutoBackupStatus.parse(prefs[KEY_LAST_AUTO_BACKUP_STATUS])
        }

    /** 连续失败次数。今日页的提示条据此决定要不要出现。 */
    val autoBackupFailureStreak: Flow<Int> =
        context.dataStore.data.map { prefs -> prefs[KEY_AUTO_BACKUP_FAILURE_STREAK] ?: 0 }

    /** 用户关闭提示条时的失败次数，避免同一次失败反复打扰。 */
    val autoBackupDismissedFailures: Flow<Int> =
        context.dataStore.data.map { prefs -> prefs[KEY_AUTO_BACKUP_DISMISSED_FAILURES] ?: 0 }

    /**
     * 一次读齐 runner 需要的字段。
     *
     * 分成几次 `first()` 会读到不同快照：例如刚判定「到期」、还没开始写，
     * 另一个入口已经写了尝试时间。一次读完省掉这类竞态。
     */
    suspend fun autoBackupState(): AutoBackupState {
        val prefs = context.dataStore.data.first()
        return AutoBackupState(
            config = autoBackupConfigOf(prefs),
            lastSuccessAtMs = prefs[KEY_LAST_AUTO_BACKUP_AT] ?: 0L,
            lastAttemptAtMs = prefs[KEY_LAST_AUTO_BACKUP_ATTEMPT_AT] ?: 0L,
        )
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_BACKUP_ENABLED] = enabled
            // 关掉就把失败计数与上次结果清干净：下次再打开时不该立刻弹「连续失败」，
            // 那是上一段配置留下的事。
            if (!enabled) {
                prefs[KEY_AUTO_BACKUP_FAILURE_STREAK] = 0
                prefs[KEY_AUTO_BACKUP_DISMISSED_FAILURES] = 0
                prefs.remove(KEY_LAST_AUTO_BACKUP_STATUS)
            }
        }
    }

    suspend fun setAutoBackupIntervalDays(days: Int) {
        context.dataStore.edit { prefs -> prefs[KEY_AUTO_BACKUP_INTERVAL_DAYS] = days }
    }

    suspend fun setAutoBackupTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(KEY_AUTO_BACKUP_TREE_URI)
            } else {
                prefs[KEY_AUTO_BACKUP_TREE_URI] = uri
            }
        }
    }

    suspend fun setAutoBackupKeepCount(count: Int) {
        context.dataStore.edit { prefs -> prefs[KEY_AUTO_BACKUP_KEEP_COUNT] = count }
    }

    /**
     * 记录一次成功。
     *
     * 顺带更新 [KEY_LAST_BACKUP_AT]：自动备份也是备份，否则设置页会一边每天
     * 生成备份，一边挂着「很久没备份」的警告。
     */
    suspend fun markAutoBackupSuccess(
        timestampMs: Long,
        sizeBytes: Long,
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_AUTO_BACKUP_AT] = timestampMs
            prefs[KEY_LAST_AUTO_BACKUP_ATTEMPT_AT] = timestampMs
            prefs[KEY_LAST_AUTO_BACKUP_SIZE] = sizeBytes
            prefs[KEY_LAST_AUTO_BACKUP_STATUS] = AutoBackupStatus.OK.name
            prefs[KEY_AUTO_BACKUP_FAILURE_STREAK] = 0
            // 「已关闭的失败次数」也要归零：否则成功一次之后，新的失败序列
            // 要攒到比上次关闭时更多次才会重新出现提示条。
            prefs[KEY_AUTO_BACKUP_DISMISSED_FAILURES] = 0
            prefs[KEY_LAST_BACKUP_AT] = timestampMs
        }
    }

    /** 记录一次失败：只写尝试时间与原因，成功时间保持不变。 */
    suspend fun markAutoBackupFailure(
        timestampMs: Long,
        status: AutoBackupStatus,
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_AUTO_BACKUP_ATTEMPT_AT] = timestampMs
            prefs[KEY_LAST_AUTO_BACKUP_STATUS] = status.name
            prefs[KEY_AUTO_BACKUP_FAILURE_STREAK] =
                (prefs[KEY_AUTO_BACKUP_FAILURE_STREAK] ?: 0) + 1
        }
    }

    suspend fun dismissAutoBackupBanner(streak: Int) {
        context.dataStore.edit { prefs -> prefs[KEY_AUTO_BACKUP_DISMISSED_FAILURES] = streak }
    }

    private fun autoBackupConfigOf(prefs: Preferences): AutoBackupConfig {
        val defaults = AutoBackupConfig()
        return AutoBackupConfig(
            enabled = prefs[KEY_AUTO_BACKUP_ENABLED] ?: defaults.enabled,
            intervalDays = prefs[KEY_AUTO_BACKUP_INTERVAL_DAYS] ?: defaults.intervalDays,
            treeUri = prefs[KEY_AUTO_BACKUP_TREE_URI],
            keepCount = prefs[KEY_AUTO_BACKUP_KEEP_COUNT] ?: defaults.keepCount,
        )
    }

    /** 内置模式的本地化名称：自定义名称不能和它们重复，纯逻辑层通过参数拿到。 */
    private fun builtinNames(): Set<String> =
        setOf(
            context.getString(R.string.tier_power),
            context.getString(R.string.tier_balanced),
            context.getString(R.string.tier_high),
        )

    private fun samplingStateOf(prefs: Preferences): SamplingProfilesState =
        SamplingPrefs.readState(prefs, builtinNames())

    /**
     * 在同一个 DataStore 事务里读取最新状态、应用变换并写回。
     *
     * 变换必须基于事务内读到的 `current`，不能用界面上的旧快照，否则连点或并发写会互相覆盖。
     * 变换返回 null 或没有实际变化时不写库。
     */
    private suspend fun editSamplingProfiles(
        transform: (SamplingProfilesState, Set<String>) -> SamplingProfilesState?,
    ) {
        context.dataStore.edit { prefs ->
            val reserved = builtinNames()
            val current = SamplingPrefs.readState(prefs, reserved)
            val next = transform(current, reserved) ?: return@edit
            if (next == current) return@edit
            SamplingPrefs.writeState(prefs, next)
        }
    }

    suspend fun selectSamplingProfile(id: String) {
        editSamplingProfiles { state, _ -> SamplingProfiles.select(state, id) }
    }

    suspend fun saveBuiltinSamplingProfile(
        id: String,
        tempo: TempoProfile,
    ) {
        editSamplingProfiles { state, _ -> SamplingProfiles.updateBuiltin(state, id, tempo) }
    }

    suspend fun resetBuiltinSamplingProfile(id: String) {
        editSamplingProfiles { state, _ -> SamplingProfiles.resetBuiltin(state, id) }
    }

    suspend fun addCustomSamplingProfile(
        id: String,
        rawName: String,
        tempo: TempoProfile,
    ) {
        editSamplingProfiles { state, reserved ->
            SamplingProfiles.addCustom(state, id, rawName, tempo, reserved)
        }
    }

    suspend fun updateCustomSamplingProfile(
        id: String,
        rawName: String,
        tempo: TempoProfile,
    ) {
        editSamplingProfiles { state, reserved ->
            SamplingProfiles.updateCustom(state, id, rawName, tempo, reserved)
        }
    }

    suspend fun deleteCustomSamplingProfile(id: String) {
        editSamplingProfiles { state, _ -> SamplingProfiles.deleteCustom(state, id) }
    }

    suspend fun setAutoSleep(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_AUTO_SLEEP] = enabled }
    }

    suspend fun setParkOnWifi(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_PARK_ON_WIFI] = enabled }
    }

    suspend fun setPlacesBackfillDone() {
        context.dataStore.edit { prefs -> prefs[KEY_PLACES_BACKFILL] = true }
    }

    suspend fun setRecordingIntent(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_RECORDING_INTENT] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setPrivacyAccepted(accepted: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_PRIVACY_ACCEPTED] = accepted }
    }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_AUTO_UPDATE] = enabled }
    }

    suspend fun setLastUpdateCheckAt(timestampMs: Long) {
        context.dataStore.edit { prefs -> prefs[KEY_LAST_UPDATE_CHECK] = timestampMs }
    }

    suspend fun setSkippedUpdateVersion(version: String?) {
        context.dataStore.edit { prefs ->
            if (version == null) {
                prefs.remove(KEY_SKIPPED_UPDATE)
            } else {
                prefs[KEY_SKIPPED_UPDATE] = version
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs -> prefs[KEY_THEME_MODE] = mode.ordinal }
    }

    suspend fun setThemeAccent(accent: ThemeAccent) {
        context.dataStore.edit { prefs -> prefs[KEY_THEME_ACCENT] = accent.ordinal }
    }

    suspend fun setNavStyle(style: NavStyle) {
        context.dataStore.edit { prefs -> prefs[KEY_NAV_STYLE] = style.ordinal }
    }

    suspend fun setNavHaptics(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_NAV_HAPTICS] = enabled }
    }

    suspend fun setLastBackupAt(timestampMs: Long) {
        context.dataStore.edit { prefs -> prefs[KEY_LAST_BACKUP_AT] = timestampMs }
    }

    /** 生成设置白名单快照。枚举写 name，绝不写 ordinal。 */
    suspend fun backupSnapshot(createdAtMs: Long): BackupSettings {
        val prefs = context.dataStore.data.first()
        val samplingBackup = SamplingPrefs.backupFields(prefs, builtinNames())
        val theme =
            ThemeMode.entries.getOrElse(prefs[KEY_THEME_MODE] ?: 0) { ThemeMode.SYSTEM }
        return BackupSettings(
            // 旧版本必读字段：当前选自定义模式时写省电档兜底。
            samplingTier = samplingBackup.legacyTierName,
            // 固定 true：开关已经退役，这个键只为让旧版本还能解析设置文件（见 BackupSettings）。
            learningEnabled = true,
            autoSleep = prefs[KEY_AUTO_SLEEP] ?: true,
            autoUpdateCheck = prefs[KEY_AUTO_UPDATE] ?: true,
            parkOnWifi = prefs[KEY_PARK_ON_WIFI] ?: true,
            themeMode = theme.name,
            lastBackupAt = createdAtMs,
            samplingSelectedId = samplingBackup.selectedId,
            samplingProfilesJson = samplingBackup.profilesJson,
        )
    }

    /** 恢复设置。未知枚举值退回默认，不因为一份老备份把设置写坏。 */
    suspend fun applyBackupSettings(settings: BackupSettings) {
        val reserved = builtinNames()
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_SLEEP] = settings.autoSleep
            prefs[KEY_AUTO_UPDATE] = settings.autoUpdateCheck
            prefs[KEY_PARK_ON_WIFI] = settings.parkOnWifi
            prefs[KEY_THEME_MODE] = themeModeFromBackup(settings.themeMode).ordinal
            prefs[KEY_LAST_BACKUP_AT] = settings.lastBackupAt
            SamplingPrefs.restoreFromBackup(
                prefs = prefs,
                selectedId = settings.samplingSelectedId,
                profilesJson = settings.samplingProfilesJson,
                legacyTierName = settings.samplingTier,
                reservedNames = reserved,
            )
        }
    }

    private companion object {
        val KEY_AUTO_SLEEP = booleanPreferencesKey("auto_sleep")
        val KEY_PARK_ON_WIFI = booleanPreferencesKey("park_on_wifi")
        val KEY_PLACES_BACKFILL = booleanPreferencesKey("places_backfill_done")
        val KEY_RECORDING_INTENT = booleanPreferencesKey("recording_intent")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_PRIVACY_ACCEPTED = booleanPreferencesKey("privacy_accepted")
        val KEY_AUTO_UPDATE = booleanPreferencesKey("auto_update_check")
        val KEY_LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_at")
        val KEY_SKIPPED_UPDATE = stringPreferencesKey("skipped_update_version")
        val KEY_THEME_MODE = intPreferencesKey("theme_mode")
        val KEY_THEME_ACCENT = intPreferencesKey("theme_accent")
        val KEY_NAV_STYLE = intPreferencesKey("nav_style")
        val KEY_NAV_HAPTICS = booleanPreferencesKey("nav_haptics")
        val KEY_LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val KEY_AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val KEY_AUTO_BACKUP_INTERVAL_DAYS = intPreferencesKey("auto_backup_interval_days")
        val KEY_AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val KEY_AUTO_BACKUP_KEEP_COUNT = intPreferencesKey("auto_backup_keep_count")
        val KEY_LAST_AUTO_BACKUP_AT = longPreferencesKey("last_auto_backup_at")
        val KEY_LAST_AUTO_BACKUP_ATTEMPT_AT = longPreferencesKey("last_auto_backup_attempt_at")
        val KEY_LAST_AUTO_BACKUP_SIZE = longPreferencesKey("last_auto_backup_size")
        val KEY_LAST_AUTO_BACKUP_STATUS = stringPreferencesKey("last_auto_backup_status")
        val KEY_AUTO_BACKUP_FAILURE_STREAK = intPreferencesKey("auto_backup_failure_streak")
        val KEY_AUTO_BACKUP_DISMISSED_FAILURES =
            intPreferencesKey("auto_backup_dismissed_failures")
    }
}
