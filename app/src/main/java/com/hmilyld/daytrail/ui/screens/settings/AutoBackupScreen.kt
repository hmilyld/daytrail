package com.hmilyld.daytrail.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.backup.AutoBackupDestination
import com.hmilyld.daytrail.data.backup.AutoBackupDestinationResult
import com.hmilyld.daytrail.data.backup.AutoBackupOutcome
import com.hmilyld.daytrail.data.backup.AutoBackupPlan
import com.hmilyld.daytrail.data.backup.AutoBackupSkip
import com.hmilyld.daytrail.data.backup.AutoBackupStatus
import com.hmilyld.daytrail.data.prefs.AutoBackupConfig
import com.hmilyld.daytrail.ui.components.CalloutBanner
import com.hmilyld.daytrail.ui.components.CalloutTone
import com.hmilyld.daytrail.ui.components.SoftPrimaryButton
import com.hmilyld.daytrail.ui.components.trailSegmentedColors
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 自动备份设置。
 *
 * 两个必须在这里说清的事实：
 * 1. 文件写在用户选的文件夹里，不上传任何服务器；
 * 2. 卸载后文件仍在，但配置会丢，换机后要重新选一次目录。
 *
 * 「授权是否有效」用实时查询，不读 DataStore：用户可能刚从系统设置撤销授权，
 * 也可能把目录删了，界面不能一直显示「已就绪」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoBackupScreen(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by
        container.settingsStore.autoBackupConfig.collectAsStateWithLifecycle(
            initialValue = AutoBackupConfig(),
        )
    val lastSuccessAt by
        container.settingsStore.lastAutoBackupAt.collectAsStateWithLifecycle(initialValue = 0L)
    val lastSize by
        container.settingsStore.lastAutoBackupSize.collectAsStateWithLifecycle(initialValue = 0L)
    val lastStatus by
        container.settingsStore.lastAutoBackupStatus.collectAsStateWithLifecycle(
            initialValue = null,
        )
    val lastAttemptAt by
        container.settingsStore.lastAutoBackupAttemptAt.collectAsStateWithLifecycle(
            initialValue = 0L,
        )
    val coordinator = container.autoBackupCoordinator
    val running by coordinator.running.collectAsStateWithLifecycle()
    val event by coordinator.event.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var destination by remember { mutableStateOf<AutoBackupDestination?>(null) }
    LaunchedEffect(config.treeUri) {
        destination = container.autoBackupRunner.destination(config.treeUri)
    }

    // 文案必须在组合期解析（换成其它语言时 stringResource 才会跟着更新）。
    val locale = autoBackupLocale()
    val introText = stringResource(R.string.auto_backup_intro)
    val folderDeniedText = stringResource(R.string.auto_backup_folder_denied)
    val folderUnwritableText = stringResource(R.string.auto_backup_folder_unwritable)
    val needFolderText = stringResource(R.string.auto_backup_need_folder)
    val runningText = stringResource(R.string.auto_backup_running)
    val pendingRestoreText = stringResource(R.string.auto_backup_skipped_pending_restore)
    val privacyRequiredText = stringResource(R.string.auto_backup_privacy_required)
    val doneTemplate = stringResource(R.string.auto_backup_done)
    val doneKeptTemplate = stringResource(R.string.auto_backup_done_kept)
    val failedTemplate = stringResource(R.string.auto_backup_failed)
    val reasonNoDestination = stringResource(R.string.auto_backup_reason_no_destination)
    val reasonPermission = stringResource(R.string.auto_backup_reason_permission)
    val reasonNoSpace = stringResource(R.string.auto_backup_reason_no_space)
    val reasonFailed = stringResource(R.string.auto_backup_reason_failed)

    /** `report` 不是 @Composable，不能在里面调 stringResource，所以先在这里解析好。 */
    fun statusLabel(status: AutoBackupStatus): String =
        when (status) {
            AutoBackupStatus.OK -> ""
            AutoBackupStatus.NO_DESTINATION -> reasonNoDestination
            AutoBackupStatus.PERMISSION_LOST -> reasonPermission
            AutoBackupStatus.NO_SPACE -> reasonNoSpace
            AutoBackupStatus.FAILED -> reasonFailed
        }

    fun show(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun report(outcome: AutoBackupOutcome) {
        val message =
            when (outcome) {
                is AutoBackupOutcome.Done ->
                    if (outcome.deletedOldFiles > 0) {
                        String.format(
                            locale,
                            doneTemplate,
                            formatAutoBackupSize(outcome.sizeBytes),
                            outcome.deletedOldFiles,
                        )
                    } else {
                        String.format(
                            locale,
                            doneKeptTemplate,
                            formatAutoBackupSize(outcome.sizeBytes),
                        )
                    }
                is AutoBackupOutcome.Failed ->
                    String.format(
                        locale,
                        failedTemplate,
                        statusLabel(outcome.status),
                    )
                is AutoBackupOutcome.Skipped ->
                    when (outcome.reason) {
                        AutoBackupSkip.PRIVACY_NOT_ACCEPTED -> privacyRequiredText
                        AutoBackupSkip.PENDING_RESTORE -> pendingRestoreText
                        AutoBackupSkip.BUSY -> runningText
                        AutoBackupSkip.NO_DESTINATION -> needFolderText
                        AutoBackupSkip.DISABLED, AutoBackupSkip.NOT_DUE -> null
                    }
            }
        message?.let(::show)
    }

    // 手动执行走应用级 scope：离开页面、旋转屏幕都不会把备份取消掉。
    // 结果通过一次性事件回来，展示后立即消费；事件带 id，两次结果相同也能再次提示。
    LaunchedEffect(event) {
        val current = event ?: return@LaunchedEffect
        report(current.outcome)
        coordinator.consumeEvent()
    }

    fun runNow() {
        coordinator.runNow()
    }

    /** 开关、频率变化都要同步 WorkManager：否则排期还停在旧参数上。 */
    fun applyConfig(next: AutoBackupConfig) {
        scope.launch { container.autoBackupScheduler.sync(next) }
    }

    fun setEnabled(enabled: Boolean) {
        scope.launch {
            val current = container.settingsStore.autoBackupConfig.first()
            if (enabled && current.treeUri.isNullOrBlank()) {
                show(needFolderText)
                return@launch
            }
            container.settingsStore.setAutoBackupEnabled(enabled)
            applyConfig(current.copy(enabled = enabled))
            // 打开就立刻备份一次：WorkManager 的首轮在周期之后，否则用户当天什么都看不到。
            if (enabled) {
                coordinator.runNow()
            }
        }
    }

    fun setInterval(days: Int) {
        scope.launch {
            container.settingsStore.setAutoBackupIntervalDays(days)
            val current = container.settingsStore.autoBackupConfig.first()
            applyConfig(current.copy(intervalDays = days))
        }
    }

    fun setKeepCount(count: Int) {
        scope.launch { container.settingsStore.setAutoBackupKeepCount(count) }
    }

    val folderLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                when (val result = container.autoBackupRunner.adoptDestination(uri)) {
                    AutoBackupDestinationResult.Ready -> {
                        container.settingsStore.setAutoBackupTreeUri(uri.toString())
                        val current = container.settingsStore.autoBackupConfig.first()
                        applyConfig(current.copy(treeUri = uri.toString()))
                        // 选完目录就已经可以跑了：立刻给用户一份可验证的备份。
                        if (current.enabled) {
                            runNow()
                        }
                    }
                    AutoBackupDestinationResult.PermissionDenied -> show(folderDeniedText)
                    AutoBackupDestinationResult.NotWritable -> show(folderUnwritableText)
                }
            }
        }

    val permissionLost = destination?.hasPermission == false
    val folderTitle =
        destination?.displayName
            ?: if (config.treeUri == null) {
                stringResource(R.string.auto_backup_folder_none)
            } else {
                stringResource(R.string.auto_backup_folder_selected)
            }
    val folderSubtitle =
        when {
            // 还没选过：明确说「没有」。
            config.treeUri == null -> stringResource(R.string.auto_backup_folder_none)
            // 刚进页面、授权检查还没回来：不猜，先不显示状态。
            destination == null -> ""
            permissionLost -> stringResource(R.string.auto_backup_folder_lost)
            else -> stringResource(R.string.auto_backup_folder_granted)
        }

    val failureStatus = lastStatus?.takeIf { it.isFailure }
    val lastSuccessText =
        if (lastSuccessAt == 0L) {
            stringResource(R.string.auto_backup_never)
        } else {
            formatAutoBackupDate(lastSuccessAt)
        }
    val nowMs = System.currentTimeMillis()
    val scheduledAt = AutoBackupPlan.nextRunAtMs(lastSuccessAt, config.intervalDays)
    // 上次是失败：下一次尝试是「尝试时间 + 6 小时重试」，不是按成功时间算的排期。
    // 只看排期会把一个已经过去的日期当成「下次」。
    val nextAttemptAt =
        if (failureStatus != null && lastAttemptAt > 0L) {
            lastAttemptAt + AutoBackupPlan.RETRY_DELAY_MS
        } else {
            scheduledAt
        }
    val nextRunText =
        when {
            nextAttemptAt <= 0L -> stringResource(R.string.auto_backup_next_run_soon)
            nextAttemptAt <= nowMs -> stringResource(R.string.auto_backup_next_run_overdue)
            else -> formatAutoBackupDate(nextAttemptAt)
        }
    val keepEstimate =
        if (lastSize > 0L) {
            String.format(
                locale,
                stringResource(R.string.auto_backup_keep_estimate),
                formatAutoBackupSize(lastSize * config.keepCount),
                config.keepCount,
                formatAutoBackupSize(lastSize),
            )
        } else {
            stringResource(R.string.auto_backup_keep_estimate_unknown)
        }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.auto_backup_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = TrailSpacing.contentMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = TrailSpacing.lg,
                            end = TrailSpacing.lg,
                            bottom = TrailSpacing.xxl,
                        ),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
            ) {
                CalloutBanner(text = introText, tone = CalloutTone.INFO)

                SettingsSection(title = stringResource(R.string.auto_backup_title)) {
                    SettingsSwitchRow(
                        icon = Icons.Outlined.Autorenew,
                        title = stringResource(R.string.auto_backup_enable),
                        subtitle =
                            if (config.treeUri.isNullOrBlank()) {
                                stringResource(R.string.auto_backup_need_folder)
                            } else {
                                stringResource(R.string.auto_backup_enable_desc)
                            },
                        checked = config.enabled,
                        onCheckedChange = ::setEnabled,
                    )
                }

                SettingsSection(title = stringResource(R.string.auto_backup_section_frequency)) {
                    AutoBackupFrequencySelector(
                        selectedDays = config.intervalDays,
                        onSelect = ::setInterval,
                    )
                    KeepCountSelector(
                        keepCount = config.keepCount,
                        estimate = keepEstimate,
                        onSelect = ::setKeepCount,
                    )
                }

                SettingsSection(title = stringResource(R.string.auto_backup_section_destination)) {
                    SettingsNavRow(
                        icon = Icons.Outlined.FolderOpen,
                        title = folderTitle,
                        subtitle = folderSubtitle,
                        onClick = { folderLauncher.launch(null) },
                        subtitleWarning = permissionLost,
                    )
                }
                Text(
                    text = stringResource(R.string.auto_backup_folder_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TrailSpacing.xs),
                )

                SettingsSection(title = stringResource(R.string.auto_backup_section_status)) {
                    SettingsInfoRow(
                        icon = Icons.Outlined.Autorenew,
                        title = stringResource(R.string.auto_backup_last_success),
                        subtitle = lastSuccessText,
                    )
                    if (failureStatus != null) {
                        SettingsInfoRow(
                            icon = Icons.Outlined.Autorenew,
                            title = stringResource(R.string.auto_backup_last_failure),
                            subtitle = statusLabel(failureStatus),
                        )
                    }
                    SettingsInfoRow(
                        icon = Icons.Outlined.Autorenew,
                        title = stringResource(R.string.auto_backup_next_run),
                        subtitle = nextRunText,
                    )
                    Column(
                        modifier =
                            Modifier.padding(
                                start = TrailSpacing.lg,
                                end = TrailSpacing.lg,
                                bottom = TrailSpacing.lg,
                            ),
                        verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.auto_backup_next_run_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SoftPrimaryButton(
                            onClick = ::runNow,
                            enabled = !running && config.treeUri != null,
                            modifier = Modifier.heightIn(min = TrailSpacing.minTouchTarget),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                            )
                            Text(
                                text =
                                    if (running) {
                                        stringResource(R.string.auto_backup_running)
                                    } else {
                                        stringResource(R.string.auto_backup_run_now)
                                    },
                                modifier = Modifier.padding(start = TrailSpacing.sm),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 频率：四个档位，用单选行而不是分段按钮——四个按钮在 360dp 上会挤成一排小字。 */
@Composable
private fun AutoBackupFrequencySelector(
    selectedDays: Int,
    onSelect: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = TrailSpacing.xs)) {
        AutoBackupPlan.INTERVAL_OPTIONS.forEach { days ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.RadioButton) { onSelect(days) }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = TrailSpacing.lg, vertical = TrailSpacing.sm),
            ) {
                RadioButton(
                    selected = days == selectedDays,
                    onClick = null,
                )
                Text(
                    text = autoBackupFrequencyLabel(days),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = TrailSpacing.md),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeepCountSelector(
    keepCount: Int,
    estimate: String,
    onSelect: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = TrailSpacing.lg, vertical = TrailSpacing.sm)) {
        Text(
            text = stringResource(R.string.auto_backup_keep),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().padding(top = TrailSpacing.sm),
        ) {
            AutoBackupPlan.KEEP_OPTIONS.forEachIndexed { index, value ->
                SegmentedButton(
                    selected = value == keepCount,
                    onClick = { onSelect(value) },
                    shape =
                        SegmentedButtonDefaults.itemShape(
                            index,
                            AutoBackupPlan.KEEP_OPTIONS.size,
                        ),
                    colors = trailSegmentedColors(),
                ) {
                    Text(
                        text =
                            stringResource(R.string.auto_backup_keep_value, value),
                    )
                }
            }
        }
        Text(
            text = estimate,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
    }
}
