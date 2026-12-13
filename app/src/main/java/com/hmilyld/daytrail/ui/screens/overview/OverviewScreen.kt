package com.hmilyld.daytrail.ui.screens.overview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amap.api.maps.AMap
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.core.formatDuration
import com.hmilyld.daytrail.data.export.WallpaperRenderer
import com.hmilyld.daytrail.data.export.WallpaperStyle
import com.hmilyld.daytrail.data.export.WallpaperWriter
import com.hmilyld.daytrail.domain.CountyCatalog
import com.hmilyld.daytrail.domain.HourBucket
import com.hmilyld.daytrail.domain.LifetimeRings
import com.hmilyld.daytrail.domain.OverviewRange
import com.hmilyld.daytrail.domain.OverviewRanges
import com.hmilyld.daytrail.domain.PlaceUsage
import com.hmilyld.daytrail.domain.RingYear
import com.hmilyld.daytrail.domain.StatsBucket
import com.hmilyld.daytrail.domain.StatsDay
import com.hmilyld.daytrail.domain.StatsRange
import com.hmilyld.daytrail.domain.StatsRanges
import com.hmilyld.daytrail.domain.StatsTrend
import com.hmilyld.daytrail.domain.TrendPoint
import com.hmilyld.daytrail.domain.TrendSummary
import com.hmilyld.daytrail.domain.WallpaperData
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.BarChart
import com.hmilyld.daytrail.ui.components.ChartBar
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.Metric
import com.hmilyld.daytrail.ui.components.MetricRow
import com.hmilyld.daytrail.ui.components.RingChart
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TrailingChevron
import com.hmilyld.daytrail.ui.components.map.AmapView
import com.hmilyld.daytrail.ui.components.map.DensityOverlay
import com.hmilyld.daytrail.ui.components.map.MapControlButton
import com.hmilyld.daytrail.ui.components.map.MapUnavailablePlaceholder
import com.hmilyld.daytrail.ui.components.map.rememberAmapAvailable
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs

/**
 * 总览：这些年走过哪里。
 *
 * 与今日页的分工：今日回答「现在」，总览回答「全部」。所以这里的范围选择器
 * 同时包含近 7/30/90 天、年、季度与全部——原来统计页的三个预设没有消失，
 * 只是并进了同一个控件，用户不需要在两个地方各选一次时间。
 *
 * 页面只读本地数据，不发任何网络请求。
 */
@Composable
fun OverviewScreen(
    container: AppContainer,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenCounties: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: OverviewViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OverviewContent(
        state = state,
        onSelectRange = viewModel::selectRange,
        onOpenPlace = onOpenPlace,
        onOpenPlaces = onOpenPlaces,
        onOpenCounties = onOpenCounties,
        onImmersiveChange = container.chrome::setImmersive,
        loadWallpaper = viewModel::wallpaperData,
        modifier = modifier,
    )
}

@Composable
private fun OverviewContent(
    state: OverviewUiState,
    onSelectRange: (OverviewRange) -> Unit,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenCounties: () -> Unit = {},
    onImmersiveChange: (Boolean) -> Unit = {},
    loadWallpaper: suspend () -> WallpaperData? = { null },
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var wallpaperOpen by rememberSaveable { mutableStateOf(false) }
    var wallpaperStyle by rememberSaveable { mutableStateOf(WallpaperStyle.DEEP) }
    var wallpaperStatus by remember { mutableStateOf<WallpaperStatus>(WallpaperStatus.Idle) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wallpaperFolder = stringResource(R.string.overview_wallpaper_folder)
    val failureText = stringResource(R.string.overview_wallpaper_failed_reason)
    val range = state.range
    val trend = state.trend
    val titleText =
        if (range == null) {
            ""
        } else {
            val start = LocalDate.parse(range.start.value)
            val end = LocalDate.parse(range.end.value)
            stringResource(
                R.string.overview_wallpaper_caption,
                start.year,
                start.monthValue,
                end.year,
                end.monthValue,
            )
        }
    val subtitleText =
        if (trend == null) {
            ""
        } else {
            stringResource(
                R.string.overview_map_summary,
                DistanceFormat.kilometers(trend.totalMeters),
                trend.activeDays,
            )
        }

    // 生成一次要读原始点、画整条轨迹、再写相册，全部在一个协程里做完；
    // 对话框保持打开并显示进度，失败也留在原地说明原因。
    fun generate(share: Boolean) {
        if (wallpaperStatus is WallpaperStatus.Working) return
        scope.launch {
            wallpaperStatus = WallpaperStatus.Working
            val data = loadWallpaper()
            val bitmap =
                if (data == null || titleText.isEmpty()) {
                    null
                } else {
                    val metrics = context.resources.displayMetrics
                    val longSide = maxOf(metrics.widthPixels, metrics.heightPixels)
                    val shortSide =
                        minOf(metrics.widthPixels, metrics.heightPixels)
                            .coerceAtLeast(MIN_WALLPAPER_SIDE_PX)
                    withContext(Dispatchers.Default) {
                        WallpaperRenderer.render(
                            data = data,
                            style = wallpaperStyle,
                            widthPx = shortSide,
                            heightPx = longSide,
                            title = titleText,
                            subtitle = subtitleText,
                        )
                    }
                }
            if (bitmap == null) {
                wallpaperStatus = WallpaperStatus.Failed(failureText)
                return@launch
            }
            WallpaperWriter
                .save(
                    context = context,
                    bitmap = bitmap,
                    folder = wallpaperFolder,
                    displayName = "daytrail-${System.currentTimeMillis()}.png",
                ).onSuccess { uri ->
                    wallpaperStatus = WallpaperStatus.Saved(uri)
                    if (share) shareWallpaper(context, uri)
                }.onFailure { failure ->
                    wallpaperStatus = WallpaperStatus.Failed(failure.message ?: failureText)
                }
        }
    }

    // 全屏时要先退出全屏，而不是直接退出页面。
    BackHandler(enabled = expanded) { expanded = false }

    // 外壳（底部导航 / 导航边栏）跟着一起收起来；离开时必须复位，
    // 否则回到别的页面导航栏会一直消失（AGENTS.md 6.8.1）。
    DisposableEffect(expanded) {
        onImmersiveChange(expanded)
        onDispose { onImmersiveChange(false) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val mapHeight = (maxHeight * MAP_HEIGHT_FRACTION).coerceIn(MAP_MIN_HEIGHT, MAP_MAX_HEIGHT)

        Column(modifier = Modifier.fillMaxSize()) {
            if (!expanded) {
                OverviewHeader(state = state, onSelectRange = onSelectRange)
            }

            OverviewMapCard(
                state = state,
                expanded = expanded,
                onToggleFullscreen = { expanded = !expanded },
                modifier =
                    if (expanded) {
                        Modifier.fillMaxWidth().weight(1f)
                    } else {
                        Modifier
                            .padding(horizontal = TrailSpacing.gutter)
                            .fillMaxWidth()
                            .height(mapHeight)
                            .clip(MaterialTheme.shapes.medium)
                    },
            )

            if (!expanded) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    when {
                        // 首帧要读原始点算时段分布，空等不如给个进度，与历史页一致。
                        state.loading ->
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        !state.hasAnyRecord ->
                            EmptyState(
                                icon = Icons.Outlined.Public,
                                title = stringResource(R.string.overview_empty_title),
                                body = stringResource(R.string.overview_empty_body),
                                modifier = Modifier.fillMaxSize(),
                            )
                        else ->
                            OverviewList(
                                state = state,
                                onOpenPlace = onOpenPlace,
                                onOpenPlaces = onOpenPlaces,
                                onOpenCounties = onOpenCounties,
                                onExportWallpaper = { wallpaperOpen = true },
                            )
                    }
                }
            }
        }
    }

    if (wallpaperOpen) {
        WallpaperSheet(
            style = wallpaperStyle,
            onStyleChange = { style ->
                wallpaperStyle = style
                wallpaperStatus = WallpaperStatus.Idle
            },
            status = wallpaperStatus,
            onSave = { generate(share = false) },
            onShare = {
                (wallpaperStatus as? WallpaperStatus.Saved)?.let { saved ->
                    shareWallpaper(context, saved.uri)
                }
            },
            onDismiss = {
                wallpaperOpen = false
                wallpaperStatus = WallpaperStatus.Idle
            },
        )
    }
}

/**
 * 地图卡：密度点云 + 范围数字。
 *
 * 左下角那颗胶囊是「图层自解释」：用户一眼能看到当前范围是多少公里、多少天，
 * 不用往上滚去读卡片。右上角是全屏——一生视图最常被放大的地方。
 */
@Composable
private fun OverviewMapCard(
    state: OverviewUiState,
    expanded: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mapAvailable = rememberAmapAvailable()
    var amap by remember { mutableStateOf<AMap?>(null) }
    val summary = state.trend

    Box(modifier = modifier) {
        if (mapAvailable) {
            AmapView(
                modifier = Modifier.fillMaxSize(),
                onMapCreated = { map -> amap = map },
            )
            DensityOverlay(amap = amap, view = state.density, fitKey = state.selection)
        } else {
            MapUnavailablePlaceholder(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .then(if (expanded) Modifier.statusBarsPadding() else Modifier)
                    .padding(TrailSpacing.sm),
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
        }

        // 全屏时标题与范围胶囊都被隐藏了，用户会不知道自己在看哪一段。
        // 范围必须留在图上（AGENTS.md 6.8.1 的同一道理）。
        if (expanded) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(TrailSpacing.sm),
            ) {
                Text(
                    text = rangeLabel(state.selection),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier.padding(
                            horizontal = TrailSpacing.md,
                            vertical = TrailSpacing.xs,
                        ),
                )
            }
        }

        if (summary != null && summary.activeDays > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .then(if (expanded) Modifier.navigationBarsPadding() else Modifier)
                        .padding(TrailSpacing.sm),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.overview_map_summary,
                            DistanceFormat.kilometers(summary.totalMeters),
                            summary.activeDays,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier.padding(
                            horizontal = TrailSpacing.sm,
                            vertical = TrailSpacing.xs,
                        ),
                )
            }
        }
    }
}

@Composable
private fun OverviewHeader(
    state: OverviewUiState,
    onSelectRange: (OverviewRange) -> Unit,
) {
    val selection = state.selection
    val selectedYear =
        when (selection) {
            is OverviewRange.Year -> selection.year
            is OverviewRange.Quarter -> selection.year
            else -> null
        }
    val selectedQuarter = (selection as? OverviewRange.Quarter)?.quarter

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = TrailSpacing.contentMaxWidth)
                    .fillMaxWidth()
                    .padding(top = TrailSpacing.md, bottom = TrailSpacing.sm),
        ) {
            Text(
                text = stringResource(R.string.overview_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = TrailSpacing.gutter),
            )
            Spacer(modifier = Modifier.height(TrailSpacing.sm))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
                contentPadding = PaddingValues(horizontal = TrailSpacing.gutter),
            ) {
                item(key = "recent") {
                    Row(horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm)) {
                        RECENT_PRESETS.forEach { days ->
                            RangeChip(
                                label = stringResource(R.string.overview_range_recent, days),
                                selected = selection == OverviewRange.Recent(days),
                                onClick = { onSelectRange(OverviewRange.Recent(days)) },
                            )
                        }
                    }
                }
                item(key = "all") {
                    RangeChip(
                        label = stringResource(R.string.overview_range_all),
                        selected = selection == OverviewRange.All,
                        onClick = { onSelectRange(OverviewRange.All) },
                    )
                }
                items(state.years, key = { "year-$it" }) { year ->
                    RangeChip(
                        label = stringResource(R.string.overview_range_year, year),
                        selected = selectedYear == year,
                        onClick = { onSelectRange(OverviewRange.Year(year)) },
                    )
                }
            }
            if (selectedYear != null) {
                Spacer(modifier = Modifier.height(TrailSpacing.sm))
                QuarterChips(
                    selected = selectedQuarter,
                    onSelect = { quarter ->
                        onSelectRange(
                            if (quarter == null) {
                                OverviewRange.Year(selectedYear)
                            } else {
                                OverviewRange.Quarter(selectedYear, quarter)
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun QuarterChips(
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    Box(contentAlignment = Alignment.TopCenter) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = TrailSpacing.contentMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = TrailSpacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
        ) {
            RangeChip(
                label = stringResource(R.string.overview_quarter_all),
                selected = selected == null,
                onClick = { onSelect(null) },
                modifier = Modifier.weight(1f),
            )
            (1..4).forEach { quarter ->
                RangeChip(
                    label = stringResource(R.string.overview_quarter_short, quarter),
                    selected = selected == quarter,
                    onClick = { onSelect(quarter) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 范围胶囊。
 *
 * 用自绘的 `Box` 而不是 M3 的 `FilterChip`：本应用把 `secondary` 留给
 * 「起点 / 记录中」，而 Chip 的选中态默认吃 `secondaryContainer`，
 * 在这里会变成绿色，看起来像「记录已开启」。
 */
@Composable
private fun RangeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val content =
        if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Box(
        modifier =
            modifier
                .heightIn(min = TrailSpacing.minTouchTarget)
                .clip(MaterialTheme.shapes.small)
                .background(container)
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.RadioButton
                    this.selected = selected
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            modifier = Modifier.padding(horizontal = TrailSpacing.roomy),
        )
    }
}

@Composable
private fun OverviewList(
    state: OverviewUiState,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenCounties: () -> Unit,
    onExportWallpaper: () -> Unit,
) {
    val range = state.range ?: return
    val summary = state.trend ?: return
    val totalKm = DistanceFormat.kilometers(summary.totalMeters)
    val averageKm = DistanceFormat.kilometers(summary.averageMeters)

    Column(
        modifier =
            Modifier
                .widthIn(max = TrailSpacing.contentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    PaddingValues(
                        start = TrailSpacing.gutter,
                        end = TrailSpacing.gutter,
                        top = TrailSpacing.sm,
                        bottom = TrailSpacing.xl,
                    ),
                ),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        MetricRow(
            metrics =
                listOf(
                    Metric(
                        value = totalKm,
                        label = stringResource(R.string.overview_metric_distance),
                        unit = stringResource(R.string.unit_km),
                    ),
                    Metric(
                        value = summary.activeDays.toString(),
                        label = stringResource(R.string.overview_metric_days),
                    ),
                    Metric(
                        value = averageKm,
                        label = stringResource(R.string.overview_metric_daily),
                        unit = stringResource(R.string.unit_km),
                    ),
                ),
        )
        RingCard(
            state = state,
            totalKm = totalKm,
            summary = summary,
            onExportWallpaper = onExportWallpaper,
        )
        TrendCard(state = state, range = range, summary = summary)
        PlacesCard(
            places = state.topPlaces,
            onOpenPlace = onOpenPlace,
            onOpenPlaces = onOpenPlaces,
        )
        CountiesCard(countyCount = state.countyCount, onOpenCounties = onOpenCounties)
        if (state.hoursAvailable) {
            HoursCard(hours = state.hours)
        }
    }
}

/** 年轮：一年一圈，一天一根柱。环心是这段时间的总里程。 */
@Composable
private fun RingCard(
    state: OverviewUiState,
    totalKm: String,
    summary: TrendSummary,
    onExportWallpaper: () -> Unit,
) {
    val rings = state.rings
    val description =
        if (rings.isEmpty()) {
            ""
        } else {
            stringResource(
                R.string.overview_rings_desc,
                rings.size,
                summary.activeDays,
                totalKm,
            )
        }

    SectionCard(
        title = stringResource(R.string.overview_rings_title),
        actionLabel = stringResource(R.string.overview_wallpaper_open),
        onAction = onExportWallpaper,
    ) {
        Text(
            text = stringResource(R.string.overview_rings_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (rings.isEmpty()) {
            Text(
                text = stringResource(R.string.overview_rings_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.xs),
            )
            return@SectionCard
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(232.dp),
            contentAlignment = Alignment.Center,
        ) {
            RingChart(
                years = rings,
                contentDescription = description,
                modifier = Modifier.size(228.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = totalKm,
                        style = TrailType.numericLg,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.overview_rings_center,
                                stringResource(R.string.unit_km),
                                summary.activeDays,
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            text = ringsCaption(rings),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = TrailSpacing.sm),
        )
    }
}

@Composable
private fun ringsCaption(rings: List<RingYear>): String =
    if (rings.size <= 1) {
        stringResource(R.string.overview_range_year, rings.first().year)
    } else {
        stringResource(R.string.overview_rings_caption, rings.first().year, rings.last().year)
    }

/** 里程趋势。数字是主角，柱状图是它的脚注。 */
@Composable
private fun TrendCard(
    state: OverviewUiState,
    range: StatsRange,
    summary: TrendSummary,
) {
    val totalKm = DistanceFormat.kilometers(summary.totalMeters)
    val averageKm = DistanceFormat.kilometers(summary.averageMeters)
    val bars =
        summary.points.mapIndexed { index, point ->
            ChartBar(
                value = point.distanceMeters.toFloat(),
                missing = !point.hasRecord,
                zeroStub = point.hasRecord && point.distanceMeters <= 0.0,
                label = trendLabel(summary.points, index, range.bucket),
            )
        }
    val peak = summary.peak
    val peakText =
        if (peak == null) {
            ""
        } else {
            stringResource(
                R.string.stats_peak_day,
                DistanceFormat.kilometers(peak.distanceMeters),
                bucketLabel(peak, range.bucket),
            )
        }
    val description =
        stringResource(
            R.string.overview_trend_desc,
            range.days,
            summary.activeDays,
            peakText.ifEmpty { "0" },
        )

    SectionCard {
        CardHeader(
            title = stringResource(R.string.overview_trend_title),
            note = trendNote(range.bucket),
        )
        Text(
            text = rangeLabel(state.selection),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.padding(top = TrailSpacing.xs),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = totalKm,
                style = TrailType.heroNumber,
                color =
                    if (summary.totalMeters > 0.0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
            Text(
                text = stringResource(R.string.unit_km),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = TrailSpacing.xs, bottom = TrailSpacing.sm),
            )
        }
        Text(
            text =
                stringResource(
                    R.string.stats_meta,
                    stringResource(R.string.stats_days_recorded, summary.activeDays),
                    stringResource(R.string.stats_daily_average, averageKm),
                ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
        if (state.selection is OverviewRange.Recent) {
            Text(
                text = comparisonText(summary, range),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.hairline),
            )
        }

        BarChart(
            bars = bars,
            contentDescription = description,
            modifier = Modifier.padding(top = TrailSpacing.sm),
            height = 132.dp,
        )

        Row(
            modifier = Modifier.padding(top = TrailSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.extraSmall,
                        ),
            )
            Spacer(modifier = Modifier.width(TrailSpacing.xs))
            Text(
                text = missingNote(range.bucket),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (peakText.isNotBlank()) {
            Text(
                text = peakText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.xs),
            )
        }
    }
}

@Composable
private fun comparisonText(
    summary: TrendSummary,
    range: StatsRange,
): String {
    val days = range.days
    val comparison = summary.comparisonPercent
    return when {
        comparison == null && summary.previousActiveDays == 0 ->
            stringResource(R.string.stats_compare_none, days)
        comparison == null -> stringResource(R.string.stats_compare_no_distance, days)
        abs(comparison) <= 3 -> stringResource(R.string.stats_compare_same, days)
        comparison > 0 -> stringResource(R.string.stats_compare_more, days, comparison)
        else -> stringResource(R.string.stats_compare_less, days, -comparison)
    }
}

@Composable
private fun rangeLabel(selection: OverviewRange): String =
    when (selection) {
        is OverviewRange.Recent -> stringResource(R.string.overview_range_recent, selection.days)
        is OverviewRange.Year -> stringResource(R.string.overview_range_year, selection.year)
        is OverviewRange.Quarter ->
            stringResource(R.string.overview_range_quarter, selection.year, selection.quarter)
        OverviewRange.All -> stringResource(R.string.overview_range_all)
    }

@Composable
private fun trendNote(bucket: StatsBucket): String =
    stringResource(
        when (bucket) {
            StatsBucket.DAY -> R.string.overview_trend_note_day
            StatsBucket.WEEK -> R.string.overview_trend_note_week
            StatsBucket.MONTH -> R.string.overview_trend_note_month
            StatsBucket.YEAR -> R.string.overview_trend_note_year
        },
    )

@Composable
private fun missingNote(bucket: StatsBucket): String =
    stringResource(
        when (bucket) {
            StatsBucket.DAY -> R.string.stats_trend_missing_day
            StatsBucket.WEEK -> R.string.stats_trend_missing_week
            StatsBucket.MONTH -> R.string.overview_trend_missing_month
            StatsBucket.YEAR -> R.string.overview_trend_missing_year
        },
    )

@Composable
private fun bucketLabel(
    point: TrendPoint,
    bucket: StatsBucket,
): String =
    when (bucket) {
        StatsBucket.DAY, StatsBucket.WEEK -> DateLabels.short(LocalDate.parse(point.start.value))
        StatsBucket.MONTH ->
            stringResource(
                R.string.overview_axis_month,
                LocalDate.parse(point.start.value).monthValue,
            )
        StatsBucket.YEAR ->
            stringResource(
                R.string.overview_axis_year,
                LocalDate.parse(point.start.value).year,
            )
    }

/**
 * 横轴标签。
 *
 * 密排时全标会互相压住，反而一个都看不清：按柱子的数量决定每隔几根标一次。
 */
@Composable
private fun trendLabel(
    points: List<TrendPoint>,
    index: Int,
    bucket: StatsBucket,
): String? {
    val last = points.lastIndex
    val step =
        when (bucket) {
            StatsBucket.DAY -> if (points.size <= 7) 1 else 5
            StatsBucket.WEEK -> 3
            StatsBucket.MONTH, StatsBucket.YEAR -> 1
        }
    val show = index % step == 0 || (index == last && last % step >= step - 2)
    if (!show) return null
    val date = LocalDate.parse(points[index].start.value)
    return when (bucket) {
        StatsBucket.DAY, StatsBucket.WEEK -> DateLabels.axis(date)
        StatsBucket.MONTH -> stringResource(R.string.overview_axis_month, date.monthValue)
        StatsBucket.YEAR -> stringResource(R.string.overview_axis_year, date.year)
    }
}

/** 常去地点。按累计停留时长排序，不是按次数。 */
@Composable
private fun PlacesCard(
    places: List<PlaceUsage>,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
) {
    SectionCard {
        CardHeader(
            title = stringResource(R.string.stats_places_title),
            note = stringResource(R.string.stats_places_note),
        )
        if (places.isEmpty()) {
            Text(
                text = stringResource(R.string.stats_places_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            places.forEachIndexed { index, place ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                PlaceUsageRow(place = place, onOpenPlace = onOpenPlace)
            }
        }
        // 地点不再是一级入口，这里必须留一条可发现的通道：
        // 只给排行前几个的话，用户再也找不到改名 / 合并的入口。
        TextButton(onClick = onOpenPlaces) {
            Text(
                text = stringResource(R.string.overview_places_all),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PlaceUsageRow(
    place: PlaceUsage,
    onOpenPlace: (Long) -> Unit,
) {
    val name =
        place.label?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.places_unnamed)
    val detail =
        stringResource(
            R.string.stats_places_row,
            place.visitDays,
            formatDuration(place.totalMillis / 1000),
        )
    val spoken = stringResource(R.string.stats_places_row_desc, name, detail)
    val openLabel = stringResource(R.string.stats_places_open)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onOpenPlace(place.placeId) }
                .heightIn(min = 56.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    onClick(label = openLabel) {
                        onOpenPlace(place.placeId)
                        true
                    }
                }.padding(vertical = TrailSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        TrailingChevron()
    }
}

/** 去过的县。数字是主角，口径说明紧跟其后——这个数字最容易被误解。 */
@Composable
private fun CountiesCard(
    countyCount: Int,
    onOpenCounties: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.counties_title),
        actionLabel = stringResource(R.string.counties_open),
        onAction = onOpenCounties,
    ) {
        Text(
            text =
                stringResource(
                    R.string.counties_summary,
                    countyCount,
                    CountyCatalog.TOTAL_COUNTIES,
                ),
            style = TrailType.numericLg,
            color =
                if (countyCount > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Text(
            text = stringResource(R.string.counties_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
    }
}

/** 24 小时分布。只算移动时间，停留不占高度。 */
@Composable
private fun HoursCard(hours: List<HourBucket>) {
    val total = hours.sumOf { it.movingMillis }
    val peak = hours.maxByOrNull { it.movingMillis }?.takeIf { it.movingMillis > 0L }
    val peakDuration = peak?.let { formatDuration(it.movingMillis / 1000) }.orEmpty()
    val bars =
        hours.map { bucket ->
            ChartBar(
                value = bucket.movingMillis.toFloat(),
                label =
                    when (bucket.hour) {
                        0, 6, 12, 18, 23 -> bucket.hour.toString()
                        else -> null
                    },
            )
        }

    SectionCard {
        CardHeader(
            title = stringResource(R.string.stats_hours_title),
            note = stringResource(R.string.stats_hours_note),
        )
        if (peak == null || total <= 0L) {
            Text(
                text = stringResource(R.string.stats_hours_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            BarChart(
                bars = bars,
                contentDescription =
                    stringResource(
                        R.string.stats_hours_desc,
                        peak.hour,
                        peakDuration,
                    ),
                modifier = Modifier.padding(top = TrailSpacing.xs),
                height = 96.dp,
            )
            Text(
                text = stringResource(R.string.stats_hours_peak, peak.hour, peakDuration),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.xs),
            )
        }
    }
}

/** 卡片的标题行：标题在左，口径说明在右。 */
@Composable
private fun CardHeader(
    title: String,
    note: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(modifier = Modifier.height(TrailSpacing.xs))
}

/**
 * 范围选择器里的三个相对区间。
 *
 * 选择器传出去的是 `OverviewRange`，页面不直接摆弄区间天数；
 * 具体折算交给 `OverviewRanges.resolve`，它还会补上年、季度与全部。
 */
private val RECENT_PRESETS = listOf(7, 30, 90)

/** 地图卡占可视高度的比例，与今日页同一档（AGENTS.md 6.8）。 */
private const val MAP_HEIGHT_FRACTION = 0.42f

private val MAP_MIN_HEIGHT = 200.dp
private val MAP_MAX_HEIGHT = 360.dp

@Preview(showBackground = true, name = "总览 - 有数据")
@Composable
private fun OverviewPreview() {
    DayTrailTheme {
        val today = DayKey("2026-12-14")
        val selection = OverviewRange.Year(2026)
        val range = OverviewRanges.resolve(selection, today, DayKey("2023-03-01"))
        val days =
            StatsRanges.days(range).mapIndexed { index, key ->
                val hasRecord = index % 5 != 0
                StatsDay(
                    dateKey = key,
                    distanceMeters = if (hasRecord) (index % 9 + 1) * 700.0 else 0.0,
                    pointCount = if (hasRecord) 24 else 0,
                )
            }
        val state =
            OverviewUiState(
                selection = selection,
                loading = false,
                range = range,
                trend = StatsTrend.build(range, days, emptyList()),
                rings = LifetimeRings.build(days),
                hours =
                    List(24) { hour ->
                        HourBucket(
                            hour = hour,
                            movingMillis =
                                when (hour) {
                                    in 7..9 -> 18 * 60_000L
                                    in 17..19 -> 32 * 60_000L
                                    else -> 0L
                                },
                        )
                    },
                topPlaces =
                    listOf(
                        PlaceUsage(1, "家", 24, 210 * 3_600_000L),
                        PlaceUsage(2, "公司", 18, 162 * 3_600_000L),
                        PlaceUsage(3, "健身房", 7, 9 * 3_600_000L + 10 * 60_000L),
                    ),
                hasAnyRecord = true,
                years = OverviewRanges.years(today, DayKey("2023-03-01")),
            )
        OverviewContent(
            state = state,
            onSelectRange = {},
            onOpenPlace = {},
            onOpenPlaces = {},
        )
    }
}

@Preview(showBackground = true, name = "总览 - 空")
@Composable
private fun OverviewEmptyPreview() {
    DayTrailTheme {
        OverviewContent(
            state = OverviewUiState(loading = false, hasAnyRecord = false),
            onSelectRange = {},
            onOpenPlace = {},
            onOpenPlaces = {},
        )
    }
}
