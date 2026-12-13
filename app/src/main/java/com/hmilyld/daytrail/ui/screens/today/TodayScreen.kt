package com.hmilyld.daytrail.ui.screens.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amap.api.maps.AMap
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.data.backup.AutoBackupStatus
import com.hmilyld.daytrail.data.prefs.RecordingState
import com.hmilyld.daytrail.data.prefs.SamplingTier
import com.hmilyld.daytrail.data.push.PushCoordinator
import com.hmilyld.daytrail.location.LocationFailureReason
import com.hmilyld.daytrail.location.RecordingService
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.CalloutBanner
import com.hmilyld.daytrail.ui.components.CalloutTone
import com.hmilyld.daytrail.ui.components.MapAccessibilityOverlay
import com.hmilyld.daytrail.ui.components.Metric
import com.hmilyld.daytrail.ui.components.MetricRow
import com.hmilyld.daytrail.ui.components.RecordingStatusChip
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TimelineRow
import com.hmilyld.daytrail.ui.components.TimelineTone
import com.hmilyld.daytrail.ui.components.immersiveSafePadding
import com.hmilyld.daytrail.ui.components.map.AmapView
import com.hmilyld.daytrail.ui.components.map.CurrentLocationMarker
import com.hmilyld.daytrail.ui.components.map.LocateButton
import com.hmilyld.daytrail.ui.components.map.MapControlButton
import com.hmilyld.daytrail.ui.components.map.MapUnavailablePlaceholder
import com.hmilyld.daytrail.ui.components.map.TrackOverlay
import com.hmilyld.daytrail.ui.components.map.rememberAmapAvailable
import com.hmilyld.daytrail.ui.components.trailSegmentedColors
import com.hmilyld.daytrail.ui.resolveJoined
import com.hmilyld.daytrail.ui.screens.settings.autoBackupLocale
import com.hmilyld.daytrail.ui.screens.settings.autoBackupStatusLabel
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 今日页。
 *
 * 结构（自上而下）：标题与状态 → 提示条 → 地图卡 → 可滚动的统计 / 行程 / 采样
 * → 底部控制条。
 *
 * 地图固定在上方而不跟随滚动：这是地图类应用，用户滚动查看统计时
 * 不该把「我在哪、今天走了哪」滚出屏幕。
 *
 * 全屏查看时整块地图铺满可视区域，并把底部导航栏一起让开
 * （`ChromeState`），否则「全屏」只是把地图拉高一点。
 */
@Composable
fun TodayScreen(
    container: AppContainer,
    onOpenDay: (String) -> Unit,
    onOpenPushSettings: () -> Unit,
    onOpenAutoBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: TodayViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pushState by container.pushCoordinator.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // 连续失败 ≥ 2 次才提示：一次失败可能只是偶发的空间/挂载问题，
    // 静默失败比发不出去更伤人（同 AGENTS 4.58 的推送教训）。
    val autoBackupFailureStreak by
        container.settingsStore.autoBackupFailureStreak.collectAsStateWithLifecycle(
            initialValue = 0,
        )
    val autoBackupDismissed by
        container.settingsStore.autoBackupDismissedFailures.collectAsStateWithLifecycle(
            initialValue = 0,
        )
    val autoBackupStatus by
        container.settingsStore.lastAutoBackupStatus.collectAsStateWithLifecycle(
            initialValue = null,
        )
    val showAutoBackupBanner =
        autoBackupFailureStreak >= 2 && autoBackupFailureStreak > autoBackupDismissed
    val autoBackupBannerTitle = stringResource(R.string.today_auto_backup_failed_title)
    val autoBackupBannerBody = stringResource(R.string.today_auto_backup_failed_body)
    val autoBackupBannerAction = stringResource(R.string.today_auto_backup_open)
    val autoBackupBannerReason =
        autoBackupStatusLabel(autoBackupStatus ?: AutoBackupStatus.FAILED)
    val closeLabel = stringResource(R.string.action_close)

    // 文案在组合期解析：LaunchedEffect 里读不到 Locale 的变化，lint 会直接判 error
    val separator = stringResource(R.string.list_separator)
    val sentTemplate = stringResource(R.string.push_sent)
    val partialTemplate = stringResource(R.string.push_sent_partial)
    val noneTemplate = stringResource(R.string.push_sent_none)
    val retryLabel = stringResource(R.string.action_retry)

    LaunchedEffect(Unit) {
        container.pushCoordinator.events.collect { summary ->
            val failures =
                summary.failures.joinToString(separator) { failure ->
                    // 「没有可用接收方」这类整体失败没有通道名，别渲染成「 · 原因」
                    if (failure.channel.isBlank()) {
                        failure.reason
                    } else {
                        "${failure.channel} · ${failure.reason}"
                    }
                }
            val message =
                when {
                    summary.failures.isEmpty() ->
                        String.format(
                            Locale.getDefault(),
                            sentTemplate,
                            summary.sent.joinToString(separator),
                        )
                    summary.sent.isEmpty() ->
                        String.format(Locale.getDefault(), noneTemplate, failures)
                    else ->
                        String.format(
                            Locale.getDefault(),
                            partialTemplate,
                            summary.sent.size,
                            failures,
                        )
                }
            // 失败必须当场可见，并且给一条自己会走的重试路径
            val result =
                snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = if (summary.failures.isEmpty()) null else retryLabel,
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) container.pushCoordinator.retry()
        }
    }

    TodayContent(
        state = state,
        pushState = pushState,
        onStart = { RecordingService.start(context) },
        onPause = { RecordingService.pause(context) },
        onStop = { RecordingService.stop(context) },
        onRetry = { RecordingService.retry(context) },
        onOpenDay = { onOpenDay(state.dayKey.value) },
        onSamplingTier = viewModel::setSamplingTier,
        onPickTemplate = { templateId ->
            container.pushCoordinator.start(templateId, review = state.pushConfirm)
        },
        onSendPush = container.pushCoordinator::send,
        onPushBodyChange = container.pushCoordinator::updateBody,
        onDismissPush = container.pushCoordinator::dismiss,
        onManagePush = onOpenPushSettings,
        snackbarHostState = snackbarHostState,
        onImmersiveChange = container.chrome::setImmersive,
        autoBackupBanner =
            if (showAutoBackupBanner) {
                AutoBackupBannerInfo(
                    text =
                        autoBackupBannerTitle +
                            "\n" +
                            String.format(
                                autoBackupLocale(),
                                autoBackupBannerBody,
                                autoBackupBannerReason,
                            ),
                    actionLabel = autoBackupBannerAction,
                    closeLabel = closeLabel,
                    onOpen = onOpenAutoBackup,
                    onDismiss = {
                        scope.launch {
                            container.settingsStore.dismissAutoBackupBanner(
                                autoBackupFailureStreak,
                            )
                        }
                    },
                )
            } else {
                null
            },
        modifier = modifier,
    )
}

/** 今日页顶部的自动备份失败提示。文案与回调都由调用方算好，渲染层保持无状态。 */
private data class AutoBackupBannerInfo(
    val text: String,
    val actionLabel: String,
    val closeLabel: String,
    val onOpen: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
private fun TodayContent(
    state: TodayUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onOpenDay: () -> Unit,
    onSamplingTier: (SamplingTier) -> Unit,
    modifier: Modifier = Modifier,
    onImmersiveChange: (Boolean) -> Unit = {},
    pushState: PushCoordinator.State = PushCoordinator.State.Idle,
    onPickTemplate: (String) -> Unit = {},
    onSendPush: () -> Unit = {},
    onPushBodyChange: (String) -> Unit = {},
    onDismissPush: () -> Unit = {},
    onManagePush: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    autoBackupBanner: AutoBackupBannerInfo? = null,
) {
    val mapAvailable = rememberAmapAvailable()
    var amap by remember { mutableStateOf<AMap?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var tierExpanded by rememberSaveable { mutableStateOf(false) }
    var pickerVisible by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val polylineColor = MaterialTheme.colorScheme.primary.toArgb()
    val recording = state.recordingState == RecordingState.RECORDING
    val locating = pushState is PushCoordinator.State.Locating

    // 档位卡在指标下面，展开不会把自己顶出视野，所以不需要额外滚动。

    // 全屏期间让外壳把导航栏收起来；离开页面必须复位，
    // 否则返回列表页后底部导航会一直消失。
    LaunchedEffect(expanded) { onImmersiveChange(expanded) }
    DisposableEffect(Unit) { onDispose { onImmersiveChange(false) } }
    BackHandler(enabled = expanded) { expanded = false }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val mapHeight: Dp =
            (maxHeight * MAP_HEIGHT_FRACTION)
                .coerceIn(MAP_MIN_HEIGHT, MAP_MAX_HEIGHT)

        Column(modifier = Modifier.fillMaxSize()) {
            if (!expanded) {
                TodayHeader(state = state)
                RecordingNotices(state = state, onRetry = onRetry)
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (expanded) {
                                Modifier.weight(1f)
                            } else {
                                Modifier
                                    .padding(horizontal = TrailSpacing.gutter)
                                    .height(mapHeight)
                                    .clip(MaterialTheme.shapes.medium)
                            },
                        ),
            ) {
                if (mapAvailable) {
                    AmapView(
                        modifier = Modifier.fillMaxSize(),
                        onMapCreated = { map -> amap = map },
                    )
                    CurrentLocationMarker(
                        amap = amap,
                        recording = recording,
                        lastKnownFix = state.lastFix,
                    )
                    TrackOverlay(
                        amap = amap,
                        segments = state.trackSegments,
                        stays = state.stayMarkers,
                        stayCentroids = state.stayCentroids,
                        polylineColor = polylineColor,
                        // 录制中不自动缩放（轨迹每分钟更新，会把用户拖动的地图反复拽回）；
                        // 进入全屏时缩一次，让整条轨迹落进更大的画布。
                        autoFit = !recording || expanded,
                        fitKey = if (expanded) FULLSCREEN_FIT_KEY else state.pointCount,
                        // 手动微调过的线不能再抽稀，否则刚加的顶点会被删掉
                        simplify = !state.hasManualEdit,
                    )
                } else {
                    MapUnavailablePlaceholder(modifier = Modifier.fillMaxSize())
                }

                // 右上角：发送位置通知 / 全屏 / 回到当前位置。都是 48dp 触达目标。
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .immersiveSafePadding(expanded)
                            .padding(TrailSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
                ) {
                    // 没有配好接收方时整条入口都不出现
                    if (state.pushEnabled && !expanded) {
                        MapControlButton(
                            icon = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = stringResource(R.string.push_map_button),
                            onClick = { pickerVisible = true },
                        )
                    }
                    MapControlButton(
                        icon =
                            if (expanded) {
                                Icons.Outlined.FullscreenExit
                            } else {
                                Icons.Outlined.Fullscreen
                            },
                        contentDescription =
                            stringResource(
                                if (expanded) {
                                    R.string.map_exit_fullscreen
                                } else {
                                    R.string.map_fullscreen
                                },
                            ),
                        onClick = { expanded = !expanded },
                    )
                    if (mapAvailable) {
                        LocateButton(amap = amap)
                    }
                }

                // 全屏时状态与提示必须留在图上：标题栏和提示条都被隐藏了。
                // 这一列限宽：提示条是 fillMaxWidth 的，不限宽会横跨整屏、
                // 把右上角的全屏和定位按钮盖住。
                if (expanded) {
                    Column(
                        modifier =
                            Modifier
                                .align(Alignment.TopStart)
                                .immersiveSafePadding(expanded)
                                .padding(TrailSpacing.md)
                                .widthIn(max = OVERLAY_NOTICE_MAX_WIDTH),
                        verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
                    ) {
                        RecordingStatusChip(
                            state = state.recordingState,
                            duration =
                                if (state.recordingState == RecordingState.IDLE || state.parked) {
                                    null
                                } else {
                                    state.duration
                                },
                            parked = state.parked,
                        )
                        if (state.parked && recording) {
                            CalloutBanner(
                                text = stringResource(R.string.today_parked_hint),
                                tone = CalloutTone.INFO,
                                icon = Icons.Outlined.Wifi,
                            )
                        } else if (state.sleeping && recording) {
                            CalloutBanner(
                                text = stringResource(R.string.today_sleeping_hint),
                                tone = CalloutTone.INFO,
                                icon = Icons.Outlined.Bedtime,
                            )
                        } else if (state.fixStale && recording) {
                            CalloutBanner(
                                text = stringResource(R.string.today_fix_stale),
                                tone = CalloutTone.WARNING,
                                icon = Icons.Outlined.LocationOff,
                            )
                        }
                    }
                }

                // 地图对读屏不可用，必须给等价文字
                MapAccessibilityOverlay(
                    text = state.accessibilitySummary.resolveJoined(R.string.list_separator),
                    modifier =
                        Modifier
                            // 高德 logo 与版权固定在左下角，浮层压上去会违反
                            // SDK 条款（不得遮挡 logo）。右下角在本项目未启用
                            // 比例尺/缩放控件，不会与 SDK 元素重叠。
                            .align(Alignment.BottomEnd)
                            .immersiveSafePadding(expanded)
                            .padding(TrailSpacing.md),
                )

                // 空状态：未开始且没有任何点时给一句话，避免一片空地。
                // 地图不可用时不再叠加：占位说明本身已经写清了原因。
                if (mapAvailable &&
                    !expanded &&
                    state.pointCount == 0 &&
                    state.recordingState == RecordingState.IDLE
                ) {
                    EmptyMapHint(
                        title = stringResource(R.string.today_map_empty_title),
                        body = stringResource(R.string.today_map_empty_body),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }

            if (!expanded) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier =
                            Modifier
                                .widthIn(max = TrailSpacing.contentMaxWidth)
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(
                                    PaddingValues(
                                        start = TrailSpacing.gutter,
                                        end = TrailSpacing.gutter,
                                        top = TrailSpacing.md,
                                        bottom = TrailSpacing.lg,
                                    ),
                                ),
                        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
                    ) {
                        // 自动备份连续失败：不点进设置的用户否则永远不知道备份已经停下
                        // （静默失败最伤人，同 AGENTS 4.58 的推送教训）。
                        autoBackupBanner?.let { banner ->
                            CalloutBanner(
                                text = banner.text,
                                tone = CalloutTone.WARNING,
                                icon = Icons.Outlined.Autorenew,
                                actionLabel = banner.actionLabel,
                                onAction = banner.onOpen,
                                onDismiss = banner.onDismiss,
                                dismissLabel = banner.closeLabel,
                            )
                        }

                        // 快捷通知放在可滚动区第一位：它在折叠线上方，
                        // 打开应用就能点到，不用先滚一下。
                        if (state.pushEnabled) {
                            QuickNotifyCard(
                                templates = state.pushTemplates,
                                locating = locating,
                                onPick = onPickTemplate,
                                onManage = onManagePush,
                            )
                        }

                        MetricRow(
                            metrics =
                                listOf(
                                    Metric(
                                        value = state.distanceKm,
                                        label = stringResource(R.string.today_stat_distance),
                                        unit = stringResource(R.string.unit_km),
                                    ),
                                    Metric(
                                        value = state.duration,
                                        label = stringResource(R.string.today_stat_duration),
                                    ),
                                    Metric(
                                        value = state.stopCount.toString(),
                                        label = stringResource(R.string.today_stat_stops),
                                    ),
                                ),
                        )

                        // 档位放在行程上方：用户抱怨「今天点怎么这么少」时，
                        // 紧挨着就能看到当前间隔，直接改，不用跳去设置。
                        SamplingCard(
                            tier = state.samplingTier,
                            expanded = tierExpanded,
                            onToggle = { tierExpanded = !tierExpanded },
                            onSelect = onSamplingTier,
                        )

                        TodayTimelineCard(state = state, onOpenDay = onOpenDay)
                    }
                }

                RecordingControlBar(
                    state = state.recordingState,
                    onStart = onStart,
                    onPause = onPause,
                    onStop = onStop,
                )
            }
        }

        // 结果反馈浮在控制条上方：既不遮地图上的按钮，也不会被底部导航盖住
        if (!expanded) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = TrailSpacing.gutter)
                        // 控制条实际高度是 52dp + 上下各 12dp，再留一档间距才不会压住按钮
                        .padding(bottom = CONTROL_HEIGHT + TrailSpacing.xxl),
            )
        }
    }

    // 两个面板互斥：同一时刻只挂一个 ModalBottomSheet
    if (pickerVisible) {
        TemplatePickerSheet(
            templates = state.pushTemplates,
            onPick = { templateId ->
                pickerVisible = false
                onPickTemplate(templateId)
            },
            onDismiss = { pickerVisible = false },
        )
    } else if (state.pushConfirm && pushState !is PushCoordinator.State.Idle) {
        NotifySheet(
            state = pushState,
            onBodyChange = onPushBodyChange,
            onSend = onSendPush,
            onDismiss = onDismissPush,
        )
    }
}

@Composable
private fun TodayHeader(state: TodayUiState) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TrailSpacing.gutter, vertical = TrailSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (state.dateLabel.isNotBlank()) {
                Text(
                    text = state.dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        RecordingStatusChip(
            state = state.recordingState,
            duration =
                if (state.recordingState == RecordingState.IDLE || state.parked) {
                    null
                } else {
                    state.duration
                },
            parked = state.parked,
        )
    }
}

/**
 * 提示条。
 *
 * 三种状态互斥，按严重程度只显示一条：定位异常 > 休眠 > 暂无新定位。
 * 同时出现时只把最需要处理的那条摆出来，避免一屏三条警告。
 */
@Composable
private fun RecordingNotices(
    state: TodayUiState,
    onRetry: () -> Unit,
) {
    val recording = state.recordingState == RecordingState.RECORDING
    val issue = state.locationIssue
    val showParked = state.parked && recording
    val showSleeping = state.sleeping && recording
    val showStale = state.fixStale && recording

    // 没有任何提示时不要留一个空盒子：那会在地图和标题之间塞进一段
    // 看不见的间距，看起来像标题和地图没对齐。
    if (issue == null && !showParked && !showSleeping && !showStale) return

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = TrailSpacing.gutter,
                    end = TrailSpacing.gutter,
                    bottom = TrailSpacing.md,
                ),
    ) {
        when {
            issue != null ->
                CalloutBanner(
                    text =
                        stringResource(
                            when (issue) {
                                LocationFailureReason.PERMISSION_DENIED ->
                                    R.string.location_issue_permission
                                LocationFailureReason.LOCATION_DISABLED ->
                                    R.string.location_issue_disabled
                            },
                        ),
                    tone = CalloutTone.ERROR,
                    icon = Icons.Outlined.LocationOff,
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRetry,
                )

            showParked ->
                CalloutBanner(
                    text = stringResource(R.string.today_parked_hint),
                    tone = CalloutTone.INFO,
                    icon = Icons.Outlined.Wifi,
                )

            showSleeping ->
                CalloutBanner(
                    text = stringResource(R.string.today_sleeping_hint),
                    tone = CalloutTone.INFO,
                    icon = Icons.Outlined.Bedtime,
                )

            else ->
                CalloutBanner(
                    text = stringResource(R.string.today_fix_stale),
                    tone = CalloutTone.WARNING,
                    icon = Icons.Outlined.LocationOff,
                )
        }
    }
}

/** 今日行程卡。只展示最近三条，完整时间轴在单日详情里。 */
@Composable
private fun TodayTimelineCard(
    state: TodayUiState,
    onOpenDay: () -> Unit,
) {
    val stayWord = stringResource(R.string.timeline_stay)
    val startWord = stringResource(R.string.timeline_start)

    // 用 stringResource 的格式化重载，而不是 String.format(Locale.getDefault(), ...)：
    // 后者在 composable 里读不到 Locale 的变化，lint 会直接判 error。
    val rows = mutableListOf<TodayRow>()
    state.startedAtLabel?.let { time ->
        rows += TodayRow(time, startWord, "", TimelineTone.START)
    }
    state.stays.forEach { stay ->
        rows +=
            TodayRow(
                time = stay.startTimeLabel,
                title = stay.label ?: stayWord,
                detail = stringResource(R.string.timeline_stay_minutes, stay.minutes),
                tone = TimelineTone.STAY,
            )
    }
    val visibleRows = rows.takeLast(TIMELINE_PREVIEW_COUNT)

    SectionCard(
        title = stringResource(R.string.today_timeline_title),
        // 空状态下不给「全部」：点进去看到的是同一个空页面
        actionLabel = if (visibleRows.isEmpty()) null else stringResource(R.string.action_all),
        onAction = if (visibleRows.isEmpty()) null else onOpenDay,
    ) {
        if (visibleRows.isEmpty()) {
            Text(
                text = stringResource(R.string.timeline_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            visibleRows.forEachIndexed { index, row ->
                TimelineRow(
                    time = row.time,
                    title = row.title,
                    detail = row.detail,
                    tone = row.tone,
                    showConnector = index != visibleRows.lastIndex,
                )
            }
        }
        if (state.pointCount > 0) {
            Text(
                text = stringResource(R.string.today_samples, state.pointCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.sm),
            )
        }
    }
}

private data class TodayRow(
    val time: String,
    val title: String,
    val detail: String,
    val tone: TimelineTone,
)

/**
 * 采样档位卡。
 *
 * 默认收起成一行，点开才露出三档：档位不是高频操作，
 * 但「今天怎么这么少点」时用户要能当场调，而不是跳去设置里翻。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SamplingCard(
    tier: SamplingTier,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: (SamplingTier) -> Unit,
) {
    val toggleLabel =
        stringResource(if (expanded) R.string.action_collapse else R.string.action_expand)
    val stateLabel =
        stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)

    SectionCard {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // 折叠行要读出「可展开/已收起」，否则 TalkBack 只会念一遍当前档位
                    .clickable(onClickLabel = toggleLabel, onClick = onToggle)
                    .semantics { stateDescription = stateLabel }
                    .heightIn(min = TrailSpacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.today_sampling_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(tier.shortLabelRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            Icon(
                imageVector =
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (expanded) {
            Column {
                SingleChoiceSegmentedButtonRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = TrailSpacing.md),
                ) {
                    val options = SamplingTier.entries
                    options.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = option == tier,
                            onClick = { onSelect(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                            colors = trailSegmentedColors(),
                        ) {
                            Text(text = stringResource(option.nameRes()))
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.today_sampling_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = TrailSpacing.sm),
                )
            }
        }
    }
}

/** 底部记录控制条。常驻，不随内容滚动。 */
@Composable
private fun RecordingControlBar(
    state: RecordingState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier =
                    Modifier
                        .widthIn(max = TrailSpacing.contentMaxWidth)
                        .fillMaxWidth()
                        .padding(
                            horizontal = TrailSpacing.gutter,
                            vertical = TrailSpacing.md,
                        ),
                horizontalArrangement = Arrangement.spacedBy(TrailSpacing.md),
            ) {
                when (state) {
                    RecordingState.IDLE ->
                        Button(
                            onClick = onStart,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CONTROL_HEIGHT),
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                            Text(text = stringResource(R.string.today_action_start))
                        }

                    RecordingState.RECORDING -> {
                        FilledTonalButton(
                            onClick = onPause,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = CONTROL_HEIGHT),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                            Text(text = stringResource(R.string.today_action_pause))
                        }
                        Button(
                            onClick = onStop,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = CONTROL_HEIGHT),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                            Text(text = stringResource(R.string.today_action_stop))
                        }
                    }

                    RecordingState.PAUSED -> {
                        Button(
                            onClick = onStart,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = CONTROL_HEIGHT),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                            Text(text = stringResource(R.string.today_action_start))
                        }
                        FilledTonalButton(
                            onClick = onStop,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = CONTROL_HEIGHT),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                            Text(text = stringResource(R.string.today_action_stop))
                        }
                    }
                }
            }
        }
    }
}

/** 地图中央的空状态提示。 */
@Composable
private fun EmptyMapHint(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 2.dp,
        modifier = modifier.padding(horizontal = TrailSpacing.xl),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = TrailSpacing.lg, vertical = TrailSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** 采样档位的短标签。收起状态显示的就是这一句。 */
private fun SamplingTier.shortLabelRes(): Int =
    when (this) {
        SamplingTier.POWER_SAVER -> R.string.tier_power_short
        SamplingTier.BALANCED -> R.string.tier_balanced_short
        SamplingTier.HIGH_ACCURACY -> R.string.tier_high_short
    }

/** 分段按钮上的名字，两个汉字，三档能在一行里放下。 */
private fun SamplingTier.nameRes(): Int =
    when (this) {
        SamplingTier.POWER_SAVER -> R.string.tier_power
        SamplingTier.BALANCED -> R.string.tier_balanced
        SamplingTier.HIGH_ACCURACY -> R.string.tier_high
    }

/** 地图占可视高度的比例，以及上下限。 */
private const val MAP_HEIGHT_FRACTION = 0.42f
private val MAP_MIN_HEIGHT = 200.dp
private val MAP_MAX_HEIGHT = 360.dp

/** 控制按钮高度。52dp 高于 Material 默认的 40dp，户外单手更好按。 */
private val CONTROL_HEIGHT = 52.dp

/** 今日行程卡最多显示几条。 */
private const val TIMELINE_PREVIEW_COUNT = 3

/** 进入全屏时换一个 fitKey，让轨迹重新缩放一次。 */
private const val FULLSCREEN_FIT_KEY = "today-fullscreen"

/**
 * 全屏浮层里提示条的最大宽度。
 *
 * 右侧是两个 48dp 按钮 + 12dp 边距，占掉 72dp；提示条必须在这之前收住，
 * 否则会压在按钮上。
 */
private val OVERLAY_NOTICE_MAX_WIDTH = 260.dp

@Preview(showBackground = true, name = "今日 - 未开始")
@Composable
private fun TodayIdlePreview() {
    DayTrailTheme {
        TodayContent(
            state = TodayUiState(dayKey = DayKey("2026-11-19"), dateLabel = "11月19日 星期四"),
            onStart = {},
            onPause = {},
            onStop = {},
            onRetry = {},
            onOpenDay = {},
            onSamplingTier = {},
        )
    }
}

@Preview(showBackground = true, name = "今日 - 记录中")
@Composable
private fun TodayRecordingPreview() {
    DayTrailTheme {
        TodayContent(
            state =
                TodayUiState(
                    dayKey = DayKey("2026-11-19"),
                    dateLabel = "11月19日 星期四",
                    recordingState = RecordingState.RECORDING,
                    distanceKm = "12.4",
                    duration = "2:14",
                    stopCount = 8,
                    pointCount = 412,
                    startedAtLabel = "08:12",
                    stays =
                        listOf(
                            TodayStay("09:41", "公司", 18),
                            TodayStay("12:30", null, 32),
                        ),
                ),
            onStart = {},
            onPause = {},
            onStop = {},
            onRetry = {},
            onOpenDay = {},
            onSamplingTier = {},
        )
    }
}
