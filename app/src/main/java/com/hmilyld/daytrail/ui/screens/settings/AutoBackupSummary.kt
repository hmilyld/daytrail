package com.hmilyld.daytrail.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.backup.AutoBackupStatus
import com.hmilyld.daytrail.data.prefs.AutoBackupConfig
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 设置页那一行的副标题。`warning` 决定是否用告警色。 */
data class AutoBackupSummary(
    val text: String,
    val warning: Boolean,
)

/**
 * 组合期可观察的 Locale。
 *
 * 在 composable 里直接写 `Locale.getDefault()` 会被 lint 判 error（NonObservableLocale）：
 * 换语言时读不到变化。必须走 `LocalConfiguration`。
 */
@Composable
internal fun autoBackupLocale(): Locale = LocalConfiguration.current.locales[0]

/**
 * 自动备份的副标题。
 *
 * 优先级按「用户最需要知道哪件事」排：没开启 → 目录不可用 → 上次失败 → 正常摘要。
 * 只显示正常摘要会把「授权已失效」和「刚失败」藏在详情页里，用户不会点进去。
 */
@Composable
internal fun autoBackupSummary(
    config: AutoBackupConfig,
    lastSuccessAtMs: Long,
    status: AutoBackupStatus?,
    hasPermission: Boolean,
): AutoBackupSummary {
    if (!config.enabled) {
        return AutoBackupSummary(stringResource(R.string.settings_auto_backup_off), false)
    }
    if (config.treeUri.isNullOrBlank() || !hasPermission) {
        return AutoBackupSummary(
            stringResource(R.string.settings_auto_backup_needs_folder),
            true,
        )
    }
    val failure = status?.takeIf { it.isFailure }
    if (failure != null) {
        return AutoBackupSummary(
            String.format(
                autoBackupLocale(),
                stringResource(R.string.settings_auto_backup_failed),
                autoBackupStatusLabel(failure),
            ),
            true,
        )
    }
    val frequency = autoBackupFrequencyLabel(config.intervalDays)
    val last =
        if (lastSuccessAtMs == 0L) {
            stringResource(R.string.auto_backup_never)
        } else {
            formatAutoBackupDate(lastSuccessAtMs)
        }
    return AutoBackupSummary(
        if (lastSuccessAtMs == 0L) {
            String.format(
                autoBackupLocale(),
                stringResource(R.string.settings_auto_backup_summary_never),
                frequency,
                config.keepCount,
            )
        } else {
            String.format(
                autoBackupLocale(),
                stringResource(R.string.settings_auto_backup_summary),
                frequency,
                last,
                config.keepCount,
            )
        },
        false,
    )
}

@Composable
internal fun autoBackupFrequencyLabel(days: Int): String =
    when (days) {
        1 -> stringResource(R.string.auto_backup_frequency_daily)
        7 -> stringResource(R.string.auto_backup_frequency_weekly)
        14 -> stringResource(R.string.auto_backup_frequency_biweekly)
        else -> stringResource(R.string.auto_backup_frequency_days, days)
    }

@Composable
internal fun autoBackupStatusLabel(status: AutoBackupStatus): String =
    when (status) {
        // 成功时没有「原因」可说；调用方只在失败时使用这个函数。
        AutoBackupStatus.OK -> ""
        AutoBackupStatus.NO_DESTINATION ->
            stringResource(R.string.auto_backup_reason_no_destination)
        AutoBackupStatus.PERMISSION_LOST -> stringResource(R.string.auto_backup_reason_permission)
        AutoBackupStatus.NO_SPACE -> stringResource(R.string.auto_backup_reason_no_space)
        AutoBackupStatus.FAILED -> stringResource(R.string.auto_backup_reason_failed)
    }

private val autoBackupDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())

internal fun formatAutoBackupDate(timestampMs: Long): String =
    autoBackupDateFormatter.format(Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()))

/** 备份文件几十 MB，用 MB；很小的库退到 KB，别显示成「0.0 MB」。 */
internal fun formatAutoBackupSize(bytes: Long): String =
    when {
        bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
