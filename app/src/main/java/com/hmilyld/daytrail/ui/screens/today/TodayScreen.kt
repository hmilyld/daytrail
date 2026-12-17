package com.hmilyld.daytrail.ui.screens.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
import com.hmilyld.daytrail.ui.LocalBottomBarClearance
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.CalloutBanner
import com.hmilyld.daytrail.ui.components.CalloutTone
import com.hmilyld.daytrail.ui.components.MapAccessibilityOverlay
import com.hmilyld.daytrail.ui.components.Metric
import com.hmilyld.daytrail.ui.components.MetricRowContent
import com.hmilyld.daytrail.ui.components.RecordingStatusChip
import com.hmilyld.daytrail.ui.components.SoftPrimaryButton
import com.hmilyld.daytrail.ui.components.TabPageHeader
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
import com.hmilyld.daytrail.ui.components.mapHeightFor
import com.hmilyld.daytrail.ui.resolveJoined
import com.hmilyld.daytrail.ui.screens.settings.autoBackupLocale
import com.hmilyld.daytrail.ui.screens.settings.autoBackupStatusLabel
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.glassRimBorder
import com.hmilyld.daytrail.ui.theme.paperCardBorder
import com.hmilyld.daytrail.ui.theme.softShadow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 今日页。
 *
 * 结构（自上而下）：标题与状态 → 提示条 → 「地图 + 三指标」Hero 卡
 * → 可滚动区的今日行程 / 快捷通知；记录控制是右下角悬浮胶囊。
 *
 * 地图固定在上方而不跟随滚动：这是地图类应用，用户滚动查看统计时
 * 不该把「我在哪、今天走了哪」滚出屏幕；但它只占约 26%，不再挤掉中间内容。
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
    var samplingSheetVisible by rememberSaveable { mutableStateOf(false) }
    val recording = state.recordingState == RecordingState.RECORDING
    val locating = pushState is PushCoordinator.State.Locating
    val bottomBarClearance = LocalBottomBarClearance.current
    // 有悬浮底部导航时，记录控制要抬到导航胶囊上方；宽屏没有底部栏时保持卡内 28dp。
    val floatingControlBottom =
        if (bottomBarClearance > FLOATING_CONTROL_BOTTOM) {
            bottomBarClearance
        } else {
            FLOATING_CONTROL_BOTTOM
        }
    val floatingControlClearance =
        floatingControlBottom + FLOATING_CONTROL_HEIGHT + FLOATING_CONTROL_GAP

    // 全屏期间让外壳把导航栏收起来；离开页面必须复位，
    // 否则返回列表页后底部导航会一直消失。
    LaunchedEffect(expanded) { onImmersiveChange(expanded) }
    DisposableEffect(Unit) { onDispose { onImmersiveChange(false) } }
    BackHandler(enabled = expanded) { expanded = false }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val mapHeight: Dp =
            mapHeightFor(
                availableHeight = maxHeight,
                fraction = MAP_HEIGHT_FRACTION,
                minHeight = MAP_MIN_HEIGHT,
                maxHeight = MAP_MAX_HEIGHT,
            )

        Column(modifier = Modifier.fillMaxSize()) {
            if (!expanded) {
                TodayHeader(state = state)
                RecordingNotices(state = state, onRetry = onRetry)
            }

            if (expanded) {
                TodayMapPane(
                    state = state,
                    amap = amap,
                    onAmapCreated = { amap = it },
                    mapAvailable = mapAvailable,
                    recording = recording,
                    expanded = true,
                    onToggleFullscreen = { expanded = false },
                    onOpenSampling = {},
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                // 地图与三指标合成一张柔光纸卡 Hero：地图仍是第一眼看到的信息，
                // 但不再单独占掉 42% 的高度，中间留给行程。
                val heroShape = MaterialTheme.shapes.large
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = heroShape,
                    border = paperCardBorder(),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TrailSpacing.gutter)
                            .softShadow(heroShape, elevation = 6.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TodayMapPane(
                            state = state,
                            amap = amap,
                            onAmapCreated = { amap = it },
                            mapAvailable = mapAvailable,
                            recording = recording,
                            expanded = false,
                            onToggleFullscreen = { expanded = true },
                            onOpenSampling = { samplingSheetVisible = true },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(mapHeight),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        MetricRowContent(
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
                            modifier = Modifier.padding(vertical = TrailSpacing.snug),
                        )
                    }
                }
            }

            if (!expanded) {
                // 地图固定高度之后，剩余高度全部交给今日行程卡：卡片撑到底，
                // 行数放不下时在卡片内部滚动，悬浮控制压在卡片右下角上。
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
                                .fillMaxHeight()
                                .padding(
                                    PaddingValues(
                                        start = TrailSpacing.gutter,
                                        end = TrailSpacing.gutter,
                                        top = TrailSpacing.md,
                                        bottom = CONTENT_BOTTOM_MARGIN,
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

                        if (state.pushEnabled) {
                            QuickNotifyCard(
                                templates = state.pushTemplates,
                                locating = locating,
                                onPick = onPickTemplate,
                                onManage = onManagePush,
                            )
                        }

                        TodayTimelineCard(
                            state = state,
                            onOpenDay = onOpenDay,
                            // 卡片底部延伸到玻璃导航下方；滚动净空同时避开导航与记录控制
                            bottomContentInset =
                                floatingControlBottom + FLOATING_CONTROL_HEIGHT,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (!expanded) {
            // 悬浮在今日行程卡右下角之上，不再单独占用一条常驻底栏。
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = TrailSpacing.contentMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = TrailSpacing.gutter + FLOATING_CONTROL_INSET)
                        .padding(bottom = floatingControlBottom),
                contentAlignment = Alignment.BottomEnd,
            ) {
                FloatingRecordingControls(
                    state = state.recordingState,
                    onStart = onStart,
                    onPause = onPause,
                    onStop = onStop,
                )
            }
        }

        // 结果反馈浮在悬浮控制上方：既不遮底部玻璃导航，也不压住记录按钮
        if (!expanded) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = TrailSpacing.gutter)
                        .padding(bottom = floatingControlClearance),
            )
        }
    }

    // 面板互斥：同一时刻只挂一个 ModalBottomSheet
    if (samplingSheetVisible) {
        SamplingSheet(
            tier = state.samplingTier,
            onSelect = onSamplingTier,
            onDismiss = { samplingSheetVisible = false },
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

/**
 * 今日页地图本体与它的浮层。
 *
 * 普通模式嵌在「地图 + 指标」Hero 卡的上半部分；全屏时铺满整屏（`expanded`），
 * 右上角只留全屏与回到当前位置两个按钮，采样档位收起成左上角角标。
 */
@Composable
private fun TodayMapPane(
    state: TodayUiState,
    amap: AMap?,
    onAmapCreated: (AMap) -> Unit,
    mapAvailable: Boolean,
    recording: Boolean,
    expanded: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenSampling: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val polylineColor = MaterialTheme.colorScheme.primary.toArgb()

    Box(modifier = modifier) {
        if (mapAvailable) {
            AmapView(
                modifier = Modifier.fillMaxSize(),
                onMapCreated = onAmapCreated,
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

        // 右上角：全屏 / 回到当前位置，横排两个 48dp 触达目标。
        Row(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .immersiveSafePadding(expanded)
                    .padding(TrailSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
        ) {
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
                onClick = onToggleFullscreen,
            )
            if (mapAvailable) {
                LocateButton(amap = amap)
            }
        }

        if (expanded) {
            // 全屏时状态与提示必须留在图上：标题栏和提示条都被隐藏了。
            // 这一列限宽：提示条是 fillMaxWidth 的，不限宽会横跨整屏、
            // 把右上角的按钮盖住。
            Column(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .immersiveSafePadding(true)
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
        } else {
            // 左上角：采样档位角标；未开始且没有点时，下面再给一句空状态。
            // 不放在左下角：高德 logo 与版权固定在那里，遮挡会违反 SDK 条款。
            Column(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(TrailSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
            ) {
                SamplingChip(
                    tier = state.samplingTier,
                    onClick = onOpenSampling,
                )
                if (mapAvailable &&
                    state.pointCount == 0 &&
                    state.recordingState == RecordingState.IDLE
                ) {
                    EmptyMapHint(title = stringResource(R.string.today_map_empty_title))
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
    }
}

@Composable
private fun TodayHeader(state: TodayUiState) {
    TabPageHeader(title = stringResource(R.string.nav_today)) {
        Text(
            text = state.dateLabel,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(horizontal = TrailSpacing.sm),
        )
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

/** 今日行程卡。占满 Hero 卡下方的剩余高度，行数放不下时在卡片内部滚动。 */
@Composable
private fun TodayTimelineCard(
    state: TodayUiState,
    onOpenDay: () -> Unit,
    bottomContentInset: Dp,
    modifier: Modifier = Modifier,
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

    val timelineShape = MaterialTheme.shapes.large
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = timelineShape,
        border = paperCardBorder(),
        modifier = modifier.fillMaxWidth().softShadow(timelineShape, elevation = 5.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .padding(
                        horizontal = TrailSpacing.lg,
                        vertical = TrailSpacing.roomy,
                    ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.today_timeline_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                // 空状态下不给「全部」：点进去看到的是同一个空页面
                if (rows.isNotEmpty()) {
                    TextButton(onClick = onOpenDay) {
                        Text(
                            text = stringResource(R.string.action_all),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(TrailSpacing.xs))
            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.timeline_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                ) {
                    rows.forEachIndexed { index, row ->
                        TimelineRow(
                            time = row.time,
                            title = row.title,
                            detail = row.detail,
                            tone = row.tone,
                            showConnector = index != rows.lastIndex,
                        )
                    }
                    // 采样点数跟随列表滚动：卡片底部延伸到玻璃导航下方后，
                    // 固定在底部的文字会被胶囊压住；一起滚动也让最后一项能越过导航与控制胶囊。
                    if (state.pointCount > 0) {
                        Text(
                            text = stringResource(R.string.today_samples, state.pointCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = TrailSpacing.sm),
                        )
                    }
                    Spacer(modifier = Modifier.height(bottomContentInset))
                }
            }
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
 * 地图左上角的采样档位角标。
 *
 * 视觉是小药丸，触达高度仍是 48dp（外层透明区域补齐）。
 * 点开才弹出三档与各自说明，见 [SamplingSheet]。
 */
@Composable
private fun SamplingChip(
    tier: SamplingTier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.today_sampling_chip, stringResource(tier.nameRes()))
    Box(
        modifier =
            modifier
                .heightIn(min = TrailSpacing.minTouchTarget)
                .clip(MaterialTheme.shapes.extraLarge)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {}
                .padding(vertical = TrailSpacing.tight),
        contentAlignment = Alignment.Center,
    ) {
        val chipShape = MaterialTheme.shapes.extraLarge
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = chipShape,
            border = glassRimBorder(),
            modifier = Modifier.softShadow(chipShape, elevation = 3.dp),
        ) {
            Row(
                modifier =
                    Modifier.padding(
                        horizontal = TrailSpacing.snug,
                        vertical = TrailSpacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TrailSpacing.hairline),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                )
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 悬浮记录控制胶囊。
 *
 * 浮在可滚动内容的右下角，不再单独占用一条常驻底栏的高度。
 * 未开始是一个主色「开始记录」胶囊；记录中 / 暂停时是两个操作按钮。
 */
@Composable
private fun FloatingRecordingControls(
    state: RecordingState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        RecordingState.IDLE ->
            SoftPrimaryButton(
                onClick = onStart,
                contentPadding =
                    PaddingValues(
                        horizontal = TrailSpacing.xl,
                        vertical = TrailSpacing.xs,
                    ),
                modifier = modifier.heightIn(min = FLOATING_CONTROL_HEIGHT),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                Text(text = stringResource(R.string.today_action_start))
            }

        RecordingState.RECORDING ->
            FloatingControlPill(modifier = modifier) {
                Button(
                    onClick = onPause,
                    shape = MaterialTheme.shapes.extraLarge,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    contentPadding = PaddingValues(horizontal = TrailSpacing.lg),
                    modifier = Modifier.heightIn(min = FLOATING_ACTION_HEIGHT),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.today_action_pause))
                }
                Button(
                    onClick = onStop,
                    shape = MaterialTheme.shapes.extraLarge,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    contentPadding = PaddingValues(horizontal = TrailSpacing.lg),
                    modifier = Modifier.heightIn(min = FLOATING_ACTION_HEIGHT),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.today_action_stop))
                }
            }

        RecordingState.PAUSED ->
            FloatingControlPill(modifier = modifier) {
                SoftPrimaryButton(
                    onClick = onStart,
                    contentPadding = PaddingValues(horizontal = TrailSpacing.lg),
                    modifier = Modifier.heightIn(min = FLOATING_ACTION_HEIGHT),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.today_action_resume))
                }
                Button(
                    onClick = onStop,
                    shape = MaterialTheme.shapes.extraLarge,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    contentPadding = PaddingValues(horizontal = TrailSpacing.lg),
                    modifier = Modifier.heightIn(min = FLOATING_ACTION_HEIGHT),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.today_action_stop))
                }
            }
    }
}

/** 两个操作按钮共用的悬浮胶囊底座。 */
@Composable
private fun FloatingControlPill(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        border = glassRimBorder(),
        modifier = modifier.softShadow(shape, elevation = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(TrailSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** 地图左上角的轻量空状态提示，不遮挡地图中心与左下角的高德 logo。 */
@Composable
private fun EmptyMapHint(
    title: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        border = glassRimBorder(),
        modifier = modifier,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            modifier =
                Modifier.padding(
                    horizontal = TrailSpacing.snug,
                    vertical = TrailSpacing.tight,
                ),
        )
    }
}

/** 地图角标与选择面板里的档位名字，两个汉字。 */
private fun SamplingTier.nameRes(): Int =
    when (this) {
        SamplingTier.POWER_SAVER -> R.string.tier_power
        SamplingTier.BALANCED -> R.string.tier_balanced
        SamplingTier.HIGH_ACCURACY -> R.string.tier_high
    }

/** 地图在 Hero 卡里占可视高度的比例，以及上下限。 */
private const val MAP_HEIGHT_FRACTION = 0.26f
private val MAP_MIN_HEIGHT = 132.dp
private val MAP_MAX_HEIGHT = 184.dp

/** 悬浮控制的高度。56dp 是主胶囊，两个操作按钮至少 48dp。 */
private val FLOATING_CONTROL_HEIGHT = 56.dp
private val FLOATING_ACTION_HEIGHT = 48.dp

/** 今日行程卡与底部导航之间的留白。 */
private val CONTENT_BOTTOM_MARGIN = TrailSpacing.md

/** 悬浮控制离今日行程卡边缘的内缩。 */
private val FLOATING_CONTROL_INSET = TrailSpacing.lg

/** 悬浮控制距内容底边的距离：卡片底边距 + 卡内缩进，按钮因此压在卡片右下角上。 */
private val FLOATING_CONTROL_BOTTOM = CONTENT_BOTTOM_MARGIN + FLOATING_CONTROL_INSET

/** 悬浮控制高度（56dp）与距底边位置（底部留白 + 卡内缩进）之间的呼吸位。 */
private val FLOATING_CONTROL_GAP = 12.dp

/** 进入全屏时换一个 fitKey，让轨迹重新缩放一次。 */
private const val FULLSCREEN_FIT_KEY = "today-fullscreen"

/**
 * 全屏浮层里提示条的最大宽度。
 *
 * 右侧是横排两个 48dp 按钮 + 边距，约占 108dp；提示条必须在这之前收住，
 * 否则会压在按钮上。360dp 与 320dp 窄屏都要留出间隙，所以取 200dp。
 */
private val OVERLAY_NOTICE_MAX_WIDTH = 200.dp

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
