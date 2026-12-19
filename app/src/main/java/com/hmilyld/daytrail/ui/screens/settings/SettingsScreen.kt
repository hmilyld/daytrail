package com.hmilyld.daytrail.ui.screens.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.BuildConfig
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.backup.BackupRestore
import com.hmilyld.daytrail.data.export.ExportFormat
import com.hmilyld.daytrail.data.export.ExportRange
import com.hmilyld.daytrail.data.export.ExportResult
import com.hmilyld.daytrail.data.import.ConflictStrategy
import com.hmilyld.daytrail.data.import.ImportFailure
import com.hmilyld.daytrail.data.import.ImportPreview
import com.hmilyld.daytrail.data.import.PreviewResult
import com.hmilyld.daytrail.data.prefs.AutoBackupConfig
import com.hmilyld.daytrail.data.prefs.NavStyle
import com.hmilyld.daytrail.data.prefs.RecordingState
import com.hmilyld.daytrail.data.prefs.ThemeAccent
import com.hmilyld.daytrail.data.prefs.ThemeMode
import com.hmilyld.daytrail.location.RecordingService
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.permission.Permissions
import com.hmilyld.daytrail.ui.LocalBottomBarClearance
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.DayTrailDialog
import com.hmilyld.daytrail.ui.components.TabPageHeader
import com.hmilyld.daytrail.ui.screens.permission.PermissionHealthSummary
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 设置页。
 *
 * 按 Material 3 规范组织：
 * - `TabPageHeader` 作为页面标题，与今日 / 历史 / 总览共用同一套顶部版式
 * - 分组用「小节标题 + 卡片」而不是满屏分割线
 * - 每行用 `ListItem`：前置图标 + 主标题 + 副标题 + 尾部控件
 * - 主题用 `SingleChoiceSegmentedButtonRow`，三项平铺比下拉少一次点击
 * - 危险操作用红色文字 + 二次确认对话框
 * - 正文最宽 840dp 居中，平板上不会拉成一行
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenPush: () -> Unit,
    onOpenAutoBackup: () -> Unit,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupRecordingBlocked = stringResource(R.string.backup_recording_blocked)
    val restoreApplyFailed = stringResource(R.string.backup_restore_apply_failed)

    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showRevokeDialog by rememberSaveable { mutableStateOf(false) }
    // 选好的导出范围。launcher 回调只给 URI，所以先存在这里。
    var pendingRange by remember { mutableStateOf(ExportRange()) }
    val snackbarHostState = remember { SnackbarHostState() }

    var importPreview by remember { mutableStateOf<ImportPreview?>(null) }
    var importStrategy by remember { mutableStateOf(ConflictStrategy.SKIP) }
    var importing by remember { mutableStateOf(false) }

    var showBackupNotice by rememberSaveable { mutableStateOf(false) }
    var showRestoreConfirm by rememberSaveable { mutableStateOf(false) }
    var showAppIdConfirm by rememberSaveable { mutableStateOf(false) }

    // 备份/恢复状态放在应用级协调器里：旋转屏幕不会取消正在进行的备份。
    val backupState by container.backupCoordinator.state.collectAsStateWithLifecycle()

    val lastBackupAt by
        container.settingsStore.lastBackupAt.collectAsStateWithLifecycle(initialValue = 0L)
    val backupOld =
        lastBackupAt != 0L &&
            System.currentTimeMillis() - lastBackupAt > 30L * 24 * 60 * 60 * 1000
    val backupSubtitle =
        if (lastBackupAt == 0L) {
            stringResource(R.string.settings_backup_never)
        } else {
            val date =
                Instant.ofEpochMilli(lastBackupAt).atZone(ZoneId.systemDefault()).toLocalDate()
            var text = stringResource(R.string.settings_backup_desc, date.toString())
            if (backupOld) {
                text += " · " + stringResource(R.string.settings_backup_old)
            }
            text
        }

    // 一次性结果提示
    LaunchedEffect(backupState.message) {
        backupState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            container.backupCoordinator.consumeMessage()
        }
    }

    // 校验完成后按是否需要「包名不同」确认，分别打开对应对话框
    LaunchedEffect(backupState.inspection) {
        val inspection = backupState.inspection
        if (inspection != null) {
            showAppIdConfirm = inspection.check.needsAppIdConfirmation
            showRestoreConfirm = !inspection.check.needsAppIdConfirmation
        }
    }

    // 启动期替换数据库失败时提示一次
    LaunchedEffect(Unit) {
        val outcome = container.restoreOutcome
        if (outcome is BackupRestore.ApplyResult.Failed) {
            snackbarHostState.showSnackbar(
                String.format(restoreApplyFailed, outcome.message),
            )
        }
        container.restoreOutcome = null
    }

    val backupLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            uri?.let { container.backupCoordinator.backup(it) }
        }

    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { container.backupCoordinator.inspect(it) }
        }

    val autoUpdateCheck by
        container.settingsStore.autoUpdateCheck.collectAsStateWithLifecycle(initialValue = true)

    // 自动备份：副标题在设置页就要能看出「授权失效 / 上次失败」，
    // 否则用户永远要再点一层才知道备份没在跑。
    val autoBackupConfig by
        container.settingsStore.autoBackupConfig.collectAsStateWithLifecycle(
            initialValue = AutoBackupConfig(),
        )
    val lastAutoBackupAt by
        container.settingsStore.lastAutoBackupAt.collectAsStateWithLifecycle(initialValue = 0L)
    val lastAutoBackupStatus by
        container.settingsStore.lastAutoBackupStatus.collectAsStateWithLifecycle(
            initialValue = null,
        )
    var autoBackupHasPermission by remember { mutableStateOf(true) }
    LaunchedEffect(autoBackupConfig.treeUri) {
        autoBackupHasPermission =
            container.autoBackupRunner.destination(autoBackupConfig.treeUri)?.hasPermission ?: true
    }
    val autoBackup =
        autoBackupSummary(
            config = autoBackupConfig,
            lastSuccessAtMs = lastAutoBackupAt,
            status = lastAutoBackupStatus,
            hasPermission = autoBackupHasPermission,
        )

    // 在组合期解析文案：LocalContext.getString 不是配置感知的，
    // 语言或字体缩放变化时可能返回过期值（lint 会报错）。
    val exportSuccessTemplate = stringResource(R.string.export_success)
    val exportEmptyText = stringResource(R.string.export_empty)
    val exportFailedTemplate = stringResource(R.string.export_failed)

    /** 导出结果反馈。用 Snackbar：跟随主题、可被 TalkBack 播报，也不需要长驻屏幕。 */
    fun report(result: ExportResult) {
        val message =
            when (result) {
                is ExportResult.Success ->
                    String.format(
                        exportSuccessTemplate,
                        result.dayCount,
                        result.pointCount,
                    )
                ExportResult.Empty -> exportEmptyText
                is ExportResult.Failure -> String.format(exportFailedTemplate, result.message)
            }
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun runExport(
        uri: android.net.Uri,
        format: ExportFormat,
    ) {
        scope.launch {
            report(container.exportManager.export(uri, format, pendingRange))
        }
    }

    // 两种格式各一个 launcher：CreateDocument 的 MIME 类型在创建时固定
    val geojsonLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/geo+json"),
        ) { uri -> uri?.let { runExport(it, ExportFormat.GEOJSON) } }

    val gpxLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/gpx+xml"),
        ) { uri -> uri?.let { runExport(it, ExportFormat.GPX) } }

    // 导入：SAF 只返回一个 URI，不申请任何存储权限。
    // 用 */* 而不是按 MIME 过滤：GPX 在不同 provider 上可能是
    // application/gpx+xml、text/xml 或 application/octet-stream，
    // 按扩展名过滤会把大量正常文件挡在外面。真正的格式判断靠内容嗅探。
    val importFailedTemplate = stringResource(R.string.import_failed)
    val importSuccessTemplate = stringResource(R.string.import_success)
    val importNothingText = stringResource(R.string.import_nothing)

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            scope.launch {
                when (val result = container.importManager.preview(uri)) {
                    is PreviewResult.Ready -> importPreview = result.preview
                    is PreviewResult.Failure ->
                        snackbarHostState.showSnackbar(
                            String.format(importFailedTemplate, result.failure.localized(context)),
                        )
                }
            }
        }

    fun runImport(preview: ImportPreview) {
        importing = true
        scope.launch {
            val message =
                try {
                    val outcome = container.importManager.commit(preview, importStrategy)
                    if (outcome.importedPoints == 0) {
                        importNothingText
                    } else {
                        String.format(
                            importSuccessTemplate,
                            outcome.importedDays,
                            outcome.importedPoints,
                            outcome.skippedDays,
                        )
                    }
                } catch (error: Exception) {
                    // 写库失败：给用户一句固定的话，原始异常只进日志。
                    String.format(
                        importFailedTemplate,
                        ImportFailure.CommitFailed.localized(context),
                    )
                }
            importing = false
            snackbarHostState.showSnackbar(message)
        }
    }

    val samplingActions =
        remember(viewModel) {
            SamplingProfileActions(
                select = viewModel::selectSamplingProfile,
                saveBuiltin = viewModel::saveBuiltinSamplingProfile,
                resetBuiltin = viewModel::resetBuiltinSamplingProfile,
                addCustom = viewModel::addCustomSamplingProfile,
                updateCustom = viewModel::updateCustomSamplingProfile,
                deleteCustom = viewModel::deleteCustomSamplingProfile,
            )
        }

    SettingsContent(
        state = state,
        samplingActions = samplingActions,
        onAutoSleepChange = viewModel::setAutoSleep,
        onParkOnWifiChange = viewModel::setParkOnWifi,
        onThemeChange = viewModel::setThemeMode,
        onThemeAccentChange = viewModel::setThemeAccent,
        onNavStyleChange = viewModel::setNavStyle,
        onNavHapticsChange = viewModel::setNavHaptics,
        onClearAll = viewModel::clearAllData,
        onOpenPermissions = onOpenPermissions,
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenPush = onOpenPush,
        onOpenPlaces = onOpenPlaces,
        onOpenLocationSettings = { Permissions.openAppSettings(context) },
        onOpenNotificationSettings = { Permissions.openNotificationSettings(context) },
        onOpenBatterySettings = { Permissions.openBatteryOptimizationSettings(context) },
        onOpenPrivacy = { showPrivacyDialog = true },
        onImportClick = { importLauncher.launch(arrayOf("*/*")) },
        onExportClick = { showExportDialog = true },
        backupSubtitle = backupSubtitle,
        backupOld = backupOld,
        onBackupClick = { showBackupNotice = true },
        autoBackupSubtitle = autoBackup.text,
        autoBackupWarning = autoBackup.warning,
        onOpenAutoBackup = onOpenAutoBackup,
        onRestoreClick = {
            if (container.recordingState.state.value != RecordingState.IDLE) {
                scope.launch {
                    snackbarHostState.showSnackbar(backupRecordingBlocked)
                }
            } else {
                restoreLauncher.launch(arrayOf("*/*"))
            }
        },
        autoUpdateCheck = autoUpdateCheck,
        onAutoUpdateCheckChange = { enabled ->
            scope.launch { container.settingsStore.setAutoUpdateCheck(enabled) }
        },
        onCheckUpdate = { container.updateCoordinator.check(force = true) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )

    if (showExportDialog) {
        ExportDialog(
            onDismiss = { showExportDialog = false },
            onPick = { format, range ->
                showExportDialog = false
                pendingRange = range
                scope.launch {
                    val name = container.exportManager.suggestedName(format, range)
                    when (format) {
                        ExportFormat.GEOJSON -> geojsonLauncher.launch(name)
                        ExportFormat.GPX -> gpxLauncher.launch(name)
                    }
                }
            },
        )
    }

    if (showPrivacyDialog) {
        PrivacyDialog(
            onDismiss = { showPrivacyDialog = false },
            onRevoke = {
                showPrivacyDialog = false
                showRevokeDialog = true
            },
        )
    }

    importPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            strategy = importStrategy,
            onStrategyChange = { importStrategy = it },
            onDismiss = { importPreview = null },
            onConfirm = {
                importPreview = null
                runImport(preview)
            },
        )
    }

    if (importing) {
        // 导入期间不可取消：事务已经提交，中断只会留下「以为失败了但其实成功」的困惑。
        DayTrailDialog(
            onDismissRequest = {},
            title = { Text(text = stringResource(R.string.import_progress)) },
            text = { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) },
            confirmButton = {},
        )
    }

    if (showRevokeDialog) {
        DayTrailDialog(
            onDismissRequest = { showRevokeDialog = false },
            title = { Text(text = stringResource(R.string.privacy_revoke_title)) },
            text = { Text(text = stringResource(R.string.privacy_revoke_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevokeDialog = false
                        // 先停服务，再落库：顺序反了会有一小段时间
                        // 「已撤回但仍在采集」。
                        RecordingService.stop(context)
                        scope.launch {
                            // 自动备份写的是行踪数据，撤回同意后连周期任务也不该留：
                            // runner 会跳过，但作业仍会每 N 天把应用叫醒一次空转。
                            // 重新同意后打开应用时 heal() 会把它排回去。
                            container.autoBackupScheduler.cancel()
                            container.settingsStore.setPrivacyAccepted(false)
                            container.settingsStore.setOnboardingCompleted(false)
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.privacy_revoke),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showBackupNotice) {
        DayTrailDialog(
            onDismissRequest = { showBackupNotice = false },
            title = { Text(stringResource(R.string.settings_backup)) },
            text = { Text(stringResource(R.string.backup_notice)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBackupNotice = false
                        scope.launch {
                            backupLauncher.launch(container.backupCoordinator.suggestedName())
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupNotice = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (backupState.backupRunning) {
        DayTrailDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.backup_running)) },
            text = {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {},
        )
    }

    if (showAppIdConfirm && backupState.inspection != null) {
        DayTrailDialog(
            onDismissRequest = {
                showAppIdConfirm = false
                container.backupCoordinator.dismissInspection()
            },
            title = { Text(stringResource(R.string.backup_restore_app_id_title)) },
            text = { Text(stringResource(R.string.backup_restore_app_id_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAppIdConfirm = false
                        showRestoreConfirm = true
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAppIdConfirm = false
                        container.backupCoordinator.dismissInspection()
                    },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val inspection = backupState.inspection
    if (showRestoreConfirm && inspection != null) {
        val backupAt =
            runCatching {
                Instant
                    .parse(inspection.manifest.createdAt)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            }.getOrDefault(inspection.manifest.createdAt)
        DayTrailDialog(
            onDismissRequest = {
                showRestoreConfirm = false
                container.backupCoordinator.dismissInspection()
            },
            title = { Text(stringResource(R.string.backup_restore_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm)) {
                    Text(stringResource(R.string.backup_restore_body))
                    Text(
                        text = stringResource(R.string.backup_restore_summary, backupAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // 设置读不出来不影响数据恢复，但必须在按下「确认」之前说清楚，
                    // 否则用户恢复完才发现档位和外观没回来，会以为恢复失败。
                    // 颜色用 onSurfaceVariant：提醒色赭石留给状态图形与容器，不拿来做正文。
                    if (!inspection.settingsReadable) {
                        Text(
                            text = stringResource(R.string.backup_restore_settings_missing),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirm = false
                        container.backupCoordinator.restore(
                            allowDifferentApplicationId =
                                inspection.check.needsAppIdConfirmation,
                        )
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirm = false
                        container.backupCoordinator.dismissInspection()
                    },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (backupState.restoreRunning) {
        DayTrailDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.backup_restore_running)) },
            text = {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {},
        )
    }

    if (backupState.restorePrepared) {
        DayTrailDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.backup_restore_done)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm)) {
                    Text(stringResource(R.string.backup_restore_done_body))
                    if (!backupState.settingsRestored) {
                        Text(
                            text = stringResource(R.string.backup_restore_settings_skipped),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { (context as? Activity)?.finishAffinity() }) {
                    Text(stringResource(R.string.backup_restore_close))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    state: SettingsUiState,
    samplingActions: SamplingProfileActions = SamplingProfileActions(),
    onAutoSleepChange: (Boolean) -> Unit,
    onParkOnWifiChange: (Boolean) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onThemeAccentChange: (ThemeAccent) -> Unit = {},
    onNavStyleChange: (NavStyle) -> Unit = {},
    onNavHapticsChange: (Boolean) -> Unit = {},
    onClearAll: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenPush: () -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    backupSubtitle: String = "",
    backupOld: Boolean = false,
    onBackupClick: () -> Unit = {},
    autoBackupSubtitle: String = "",
    autoBackupWarning: Boolean = false,
    onOpenAutoBackup: () -> Unit = {},
    onRestoreClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    autoUpdateCheck: Boolean = true,
    onAutoUpdateCheckChange: (Boolean) -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showVersionNotes by rememberSaveable { mutableStateOf(false) }
    var editorProfileId by rememberSaveable { mutableStateOf("") }
    var pendingDeleteProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME.name) }
    // 用安全解析兜底：旧版本保存的状态里如果留着已删除 / 改名的枚举值，
    // valueOf 会直接抛 IllegalArgumentException，整个设置页打不开。
    val currentPage =
        SettingsPage.entries.firstOrNull { it.name == page } ?: SettingsPage.HOME
    val listState = rememberLazyListState()
    LaunchedEffect(currentPage) { listState.scrollToItem(0) }
    // 二级页返回上一级：编辑 → 模式管理 → 记录与省电 → 设置首页。
    val goBack: () -> Unit = {
        page =
            when (currentPage) {
                SettingsPage.SAMPLING_EDITOR -> SettingsPage.SAMPLING_MODES.name
                SettingsPage.SAMPLING_MODES -> SettingsPage.RECORDING.name
                else -> SettingsPage.HOME.name
            }
    }
    BackHandler(enabled = currentPage != SettingsPage.HOME, onBack = goBack)
    val separator = stringResource(R.string.list_separator)
    val themeSummary =
        listOf(
            stringResource(state.themeMode.labelRes()),
            stringResource(state.themeAccent.labelRes()),
            stringResource(state.navStyle.labelRes()),
        ).joinToString(separator)
    val sampling = state.sampling
    val selectedProfile = sampling.selected
    val selectedName = samplingProfileName(selectedProfile)
    val recordingSummary =
        stringResource(
            R.string.sampling_home_summary,
            selectedName,
            samplingIntervalLabel(selectedProfile.stillMs),
        )
    val samplingEntrySubtitle =
        listOf(selectedName, samplingProfileSummary(selectedProfile)).joinToString(separator)
    val customSamplingProfiles =
        sampling.profiles.filterNot { SamplingProfiles.isBuiltin(it.id) }
    val pendingDeleteProfile =
        pendingDeleteProfileId?.let { id -> sampling.profiles.firstOrNull { it.id == id } }
    val reservedBuiltinNames =
        setOf(
            stringResource(R.string.tier_power),
            stringResource(R.string.tier_balanced),
            stringResource(R.string.tier_high),
        )
    val aboutSummary =
        stringResource(R.string.settings_about_entry_desc, BuildConfig.VERSION_NAME)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = TrailSpacing.contentMaxWidth)
                        .fillMaxSize(),
            ) {
                if (currentPage == SettingsPage.HOME) {
                    TabPageHeader(title = stringResource(R.string.nav_me))
                } else {
                    val pageTitle =
                        if (currentPage == SettingsPage.SAMPLING_EDITOR) {
                            stringResource(
                                if (editorProfileId.isEmpty()) {
                                    R.string.sampling_editor_title_new
                                } else {
                                    R.string.sampling_editor_title_edit
                                },
                            )
                        } else {
                            stringResource(currentPage.titleRes())
                        }
                    SettingsSubHeader(
                        title = pageTitle,
                        onBack = goBack,
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding =
                        PaddingValues(
                            start = TrailSpacing.lg,
                            end = TrailSpacing.lg,
                            bottom =
                                TrailSpacing.xxl + LocalBottomBarClearance.current,
                        ),
                ) {
                    when (currentPage) {
                        SettingsPage.HOME -> {
                            item {
                                SettingsSection(title = stringResource(R.string.mine_overview)) {
                                    PermissionHealthSummary(
                                        onOpen = onOpenPermissions,
                                        modifier = Modifier.padding(TrailSpacing.sm),
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Place,
                                        title = stringResource(R.string.places_title),
                                        subtitle = stringResource(R.string.mine_places_desc),
                                        onClick = onOpenPlaces,
                                    )
                                }
                            }
                            item {
                                SettingsSection(
                                    title =
                                        stringResource(R.string.settings_section_preferences),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Palette,
                                        title = stringResource(R.string.settings_theme_title),
                                        subtitle = themeSummary,
                                        onClick = { page = SettingsPage.THEME.name },
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Bedtime,
                                        title =
                                            stringResource(R.string.settings_recording_title),
                                        subtitle = recordingSummary,
                                        onClick = { page = SettingsPage.RECORDING.name },
                                    )
                                    SettingsNavRow(
                                        icon = Icons.AutoMirrored.Outlined.Send,
                                        title = stringResource(R.string.push_entry_title),
                                        subtitle =
                                            if (state.pushChannelCount == 0) {
                                                stringResource(R.string.push_entry_unconfigured)
                                            } else {
                                                stringResource(
                                                    R.string.push_entry_configured,
                                                    state.pushChannelCount,
                                                )
                                            },
                                        onClick = onOpenPush,
                                    )
                                }
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.settings_section_data),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Lock,
                                        title =
                                            stringResource(
                                                R.string.settings_data_privacy_title,
                                            ),
                                        subtitle =
                                            stringResource(R.string.settings_data_privacy_desc),
                                        onClick = { page = SettingsPage.DATA_PRIVACY.name },
                                    )
                                }
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.settings_section_about),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Info,
                                        title = stringResource(R.string.settings_about_title),
                                        subtitle = aboutSummary,
                                        onClick = { page = SettingsPage.ABOUT.name },
                                    )
                                }
                            }
                        }

                        SettingsPage.THEME -> {
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.settings_section_appearance),
                                ) {
                                    ThemeSelector(
                                        selected = state.themeMode,
                                        onSelect = onThemeChange,
                                    )
                                }
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.theme_section_accent),
                                ) {
                                    ThemeAccentSelector(
                                        selected = state.themeAccent,
                                        onSelect = onThemeAccentChange,
                                    )
                                    Text(
                                        text =
                                            stringResource(R.string.theme_section_accent_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier =
                                            Modifier.padding(
                                                start = TrailSpacing.lg,
                                                end = TrailSpacing.lg,
                                                bottom = TrailSpacing.lg,
                                            ),
                                    )
                                }
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.theme_section_nav),
                                ) {
                                    NavStyleSelector(
                                        selected = state.navStyle,
                                        onSelect = onNavStyleChange,
                                    )
                                    Text(
                                        text = stringResource(R.string.theme_section_nav_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier =
                                            Modifier.padding(
                                                start = TrailSpacing.lg,
                                                end = TrailSpacing.lg,
                                                bottom = TrailSpacing.lg,
                                            ),
                                    )
                                    SettingsSwitchRow(
                                        icon = Icons.Outlined.Vibration,
                                        title = stringResource(R.string.settings_nav_haptics_title),
                                        subtitle =
                                            stringResource(R.string.settings_nav_haptics_desc),
                                        checked = state.navHaptics,
                                        onCheckedChange = onNavHapticsChange,
                                    )
                                }
                            }
                        }

                        SettingsPage.RECORDING -> {
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.settings_section_recording),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Schedule,
                                        title = stringResource(R.string.sampling_modes_title),
                                        subtitle = samplingEntrySubtitle,
                                        onClick = { page = SettingsPage.SAMPLING_MODES.name },
                                    )
                                    SettingsSwitchRow(
                                        icon = Icons.Outlined.Bedtime,
                                        title = stringResource(R.string.settings_auto_sleep),
                                        subtitle =
                                            stringResource(R.string.settings_auto_sleep_desc),
                                        checked = state.autoSleep,
                                        onCheckedChange = onAutoSleepChange,
                                    )
                                    SettingsSwitchRow(
                                        icon = Icons.Outlined.Wifi,
                                        title = stringResource(R.string.settings_park_on_wifi),
                                        subtitle =
                                            stringResource(R.string.settings_park_on_wifi_desc),
                                        checked = state.parkOnWifi,
                                        onCheckedChange = onParkOnWifiChange,
                                    )
                                }
                            }
                        }

                        SettingsPage.SAMPLING_MODES -> {
                            item {
                                Text(
                                    text = stringResource(R.string.sampling_modes_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier =
                                        Modifier.padding(
                                            start = TrailSpacing.xs,
                                            end = TrailSpacing.xs,
                                            top = TrailSpacing.sm,
                                            bottom = TrailSpacing.xs,
                                        ),
                                )
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.sampling_builtin_section),
                                ) {
                                    Column(modifier = Modifier.selectableGroup()) {
                                        sampling.profiles
                                            .filter { SamplingProfiles.isBuiltin(it.id) }
                                            .forEach { profile ->
                                                SamplingProfileRow(
                                                    profile = profile,
                                                    selected = profile.id == sampling.selectedId,
                                                    onSelect = {
                                                        samplingActions.select(profile.id)
                                                    },
                                                    showBuiltinBadge = true,
                                                    trailing = {
                                                        SamplingProfileEditButton(profile) {
                                                            editorProfileId = profile.id
                                                            page =
                                                                SettingsPage.SAMPLING_EDITOR
                                                                    .name
                                                        }
                                                    },
                                                )
                                            }
                                    }
                                }
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.sampling_custom_section),
                                ) {
                                    if (customSamplingProfiles.isNotEmpty()) {
                                        Column(modifier = Modifier.selectableGroup()) {
                                            customSamplingProfiles.forEach { profile ->
                                                SamplingProfileRow(
                                                    profile = profile,
                                                    selected = profile.id == sampling.selectedId,
                                                    onSelect = {
                                                        samplingActions.select(profile.id)
                                                    },
                                                    trailing = {
                                                        SamplingProfileEditButton(profile) {
                                                            editorProfileId = profile.id
                                                            page =
                                                                SettingsPage.SAMPLING_EDITOR
                                                                    .name
                                                        }
                                                        SamplingProfileDeleteButton(profile) {
                                                            pendingDeleteProfileId = profile.id
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Add,
                                        title = stringResource(R.string.sampling_new_mode),
                                        subtitle =
                                            stringResource(R.string.sampling_new_mode_desc),
                                        onClick = {
                                            editorProfileId = ""
                                            page = SettingsPage.SAMPLING_EDITOR.name
                                        },
                                    )
                                }
                            }
                        }

                        SettingsPage.SAMPLING_EDITOR -> {
                            val editing =
                                if (editorProfileId.isEmpty()) {
                                    null
                                } else {
                                    sampling.profiles.firstOrNull { it.id == editorProfileId }
                                }
                            if (editorProfileId.isNotEmpty() && editing == null) {
                                item {
                                    LaunchedEffect(editorProfileId) {
                                        editorProfileId = ""
                                        page = SettingsPage.SAMPLING_MODES.name
                                    }
                                }
                            } else {
                                item {
                                    SamplingProfileEditor(
                                        editing = editing,
                                        profiles = sampling.profiles,
                                        reservedNames = reservedBuiltinNames,
                                        actions = samplingActions,
                                        onDone = {
                                            editorProfileId = ""
                                            page = SettingsPage.SAMPLING_MODES.name
                                        },
                                    )
                                }
                            }
                        }

                        SettingsPage.DATA_PRIVACY -> {
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.settings_section_data),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.IosShare,
                                        title = stringResource(R.string.settings_export),
                                        subtitle = stringResource(R.string.settings_export_desc),
                                        onClick = onExportClick,
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.FileDownload,
                                        title = stringResource(R.string.settings_import),
                                        subtitle = stringResource(R.string.settings_import_desc),
                                        onClick = onImportClick,
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Storage,
                                        title = stringResource(R.string.settings_backup),
                                        subtitle = backupSubtitle,
                                        onClick = onBackupClick,
                                        subtitleWarning = backupOld,
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Autorenew,
                                        title = stringResource(R.string.settings_auto_backup),
                                        subtitle = autoBackupSubtitle,
                                        onClick = onOpenAutoBackup,
                                        subtitleWarning = autoBackupWarning,
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Restore,
                                        title = stringResource(R.string.settings_restore),
                                        subtitle = stringResource(R.string.settings_restore_desc),
                                        onClick = onRestoreClick,
                                    )
                                    SettingsNavRow(
                                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        title = stringResource(R.string.settings_diagnostics),
                                        subtitle =
                                            stringResource(R.string.settings_diagnostics_desc),
                                        onClick = onOpenDiagnostics,
                                    )
                                    SettingsInfoRow(
                                        icon = Icons.Outlined.Storage,
                                        title = stringResource(R.string.settings_storage),
                                        subtitle =
                                            stringResource(
                                                R.string.settings_storage_points,
                                                state.pointCount,
                                            ),
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.DeleteOutline,
                                        title = stringResource(R.string.settings_clear_all),
                                        subtitle =
                                            stringResource(R.string.settings_clear_confirm_body),
                                        onClick = { showClearDialog = true },
                                        destructive = true,
                                    )
                                }
                            }
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.privacy_section_title),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Lock,
                                        title = stringResource(R.string.privacy_row_title),
                                        subtitle = stringResource(R.string.privacy_row_desc),
                                        onClick = onOpenPrivacy,
                                    )
                                }
                            }
                        }

                        SettingsPage.ABOUT -> {
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.settings_section_about),
                                ) {
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Info,
                                        title = stringResource(R.string.settings_version),
                                        subtitle =
                                            stringResource(
                                                R.string.settings_version_notes_hint,
                                                BuildConfig.VERSION_NAME,
                                                BuildConfig.VERSION_CODE,
                                            ),
                                        onClick = { showVersionNotes = true },
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Code,
                                        title = stringResource(R.string.settings_github),
                                        subtitle =
                                            stringResource(
                                                R.string.settings_github_desc,
                                                repositoryPath(),
                                            ),
                                        onClick = { openUrl(context, repositoryUrl()) },
                                    )
                                    SettingsSwitchRow(
                                        icon = Icons.Outlined.Refresh,
                                        title = stringResource(R.string.settings_auto_update),
                                        subtitle =
                                            stringResource(R.string.settings_auto_update_desc),
                                        checked = autoUpdateCheck,
                                        onCheckedChange = onAutoUpdateCheckChange,
                                    )
                                    SettingsNavRow(
                                        icon = Icons.Outlined.Refresh,
                                        title = stringResource(R.string.settings_check_update),
                                        subtitle =
                                            stringResource(
                                                R.string.settings_check_update_desc,
                                                BuildConfig.VERSION_NAME,
                                            ),
                                        onClick = onCheckUpdate,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        DayTrailDialog(
            onDismissRequest = { showClearDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(text = stringResource(R.string.settings_clear_confirm_title)) },
            text = { Text(text = stringResource(R.string.settings_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (pendingDeleteProfile != null) {
        DayTrailDialog(
            onDismissRequest = { pendingDeleteProfileId = null },
            title = {
                Text(
                    text =
                        stringResource(
                            R.string.sampling_delete_confirm_title,
                            samplingProfileName(pendingDeleteProfile),
                        ),
                )
            },
            text = {
                Text(text = stringResource(R.string.sampling_delete_confirm_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteProfileId = null
                        samplingActions.deleteCustom(pendingDeleteProfile.id)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.sampling_delete_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProfileId = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showVersionNotes) {
        VersionNotesDialog(
            versionName = BuildConfig.VERSION_NAME,
            onDismiss = { showVersionNotes = false },
        )
    }
}

/** 设置页内部的二级页面；用同一个 Compose 状态切换，返回键与标题箭头逐级返回。 */
private enum class SettingsPage {
    HOME,
    THEME,
    RECORDING,
    SAMPLING_MODES,
    SAMPLING_EDITOR,
    DATA_PRIVACY,
    ABOUT,
}

private fun SettingsPage.titleRes(): Int =
    when (this) {
        SettingsPage.HOME -> R.string.nav_me
        SettingsPage.THEME -> R.string.settings_theme_title
        SettingsPage.RECORDING -> R.string.settings_recording_title
        SettingsPage.SAMPLING_MODES -> R.string.sampling_modes_title
        SettingsPage.SAMPLING_EDITOR -> R.string.sampling_editor_title_edit
        SettingsPage.DATA_PRIVACY -> R.string.settings_data_privacy_title
        SettingsPage.ABOUT -> R.string.settings_about_title
    }

@Composable
private fun SettingsSubHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = TrailSpacing.xs,
                    end = TrailSpacing.gutter,
                    top = TrailSpacing.md,
                    bottom = TrailSpacing.sm,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(start = TrailSpacing.xs),
        )
    }
}

/**
 * 仓库的 `OWNER/REPO`。
 *
 * 优先跟随 `app.updateRepo`：fork 用户把它改成自己的仓库之后，
 * 「检查更新」和「GitHub 仓库」两个入口会一起指向自己的地址。
 */
private fun repositoryPath(): String = BuildConfig.UPDATE_REPO.ifBlank { FALLBACK_REPOSITORY }

/** 没有配置更新源时的兜底仓库（本项目官方仓库）。 */
private const val FALLBACK_REPOSITORY = "hmilyld/daytrail"

private fun repositoryUrl(): String = "https://github.com/${repositoryPath()}"

/** 用浏览器打开外部链接。没有浏览器时静默失败，不打断设置页。 */
private fun openUrl(
    context: Context,
    url: String,
) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Preview(showBackground = true, name = "设置 - 浅色")
@Composable
private fun SettingsLightPreview() {
    DayTrailTheme(darkTheme = false) {
        SettingsContent(
            state = SettingsUiState(pointCount = 1234),
            onAutoSleepChange = {},
            onParkOnWifiChange = {},
            onThemeChange = {},
            onClearAll = {},
            onOpenPermissions = {},
            onOpenDiagnostics = {},
            onOpenPush = {},
            onOpenPlaces = {},
            onOpenLocationSettings = {},
            onOpenNotificationSettings = {},
            onOpenBatterySettings = {},
            onOpenPrivacy = {},
            onImportClick = {},
            onExportClick = {},
        )
    }
}

@Preview(showBackground = true, name = "设置 - 深色")
@Composable
private fun SettingsDarkPreview() {
    DayTrailTheme(darkTheme = true) {
        SettingsContent(
            state =
                SettingsUiState(
                    pointCount = 1234,
                    themeMode = ThemeMode.DARK,
                ),
            onAutoSleepChange = {},
            onParkOnWifiChange = {},
            onThemeChange = {},
            onClearAll = {},
            onOpenPermissions = {},
            onOpenDiagnostics = {},
            onOpenPush = {},
            onOpenPlaces = {},
            onOpenLocationSettings = {},
            onOpenNotificationSettings = {},
            onOpenBatterySettings = {},
            onOpenPrivacy = {},
            onImportClick = {},
            onExportClick = {},
        )
    }
}
