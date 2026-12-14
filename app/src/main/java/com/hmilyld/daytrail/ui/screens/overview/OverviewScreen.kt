package com.hmilyld.daytrail.ui.screens.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.core.formatDuration
import com.hmilyld.daytrail.data.export.WallpaperRenderer
import com.hmilyld.daytrail.data.export.WallpaperStyle
import com.hmilyld.daytrail.data.export.WallpaperWriter
import com.hmilyld.daytrail.domain.HourBucket
import com.hmilyld.daytrail.domain.LifetimeRings
import com.hmilyld.daytrail.domain.OverviewRange
import com.hmilyld.daytrail.domain.OverviewRanges
import com.hmilyld.daytrail.domain.PlaceUsage
import com.hmilyld.daytrail.domain.RingShape
import com.hmilyld.daytrail.domain.RingYear
import com.hmilyld.daytrail.domain.StatsBucket
import com.hmilyld.daytrail.domain.StatsDay
import com.hmilyld.daytrail.domain.StatsRange
import com.hmilyld.daytrail.domain.StatsRanges
import com.hmilyld.daytrail.domain.StatsTrend
import com.hmilyld.daytrail.domain.TrendPoint
import com.hmilyld.daytrail.domain.TrendSummary
import com.hmilyld.daytrail.domain.WallpaperData
import com.hmilyld.daytrail.domain.YearTotal
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.BarChart
import com.hmilyld.daytrail.ui.components.ChartBar
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.MonthArcChart
import com.hmilyld.daytrail.ui.components.RingChart
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TrailChip
import com.hmilyld.daytrail.ui.components.TrailChipSpacing
import com.hmilyld.daytrail.ui.components.TrailingChevron
import com.hmilyld.daytrail.ui.components.map.DensityPreview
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
 * 页面顺序是「先答案、再证据、最后明细」：总述数字与年轮在最上面，
 * 趋势与地图是证据，地点与城市是明细。地图不占首屏——总览的答案是
 * 「我走了多少、去过哪」，不是「我现在在哪」。
 */
@Composable
fun OverviewScreen(
    container: AppContainer,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenCities: () -> Unit,
    onOpenMap: (OverviewRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: OverviewViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OverviewContent(
        state = state,
        onSelectRange = viewModel::selectRange,
        onOpenPlace = onOpenPlace,
        onOpenPlaces = onOpenPlaces,
        onOpenCities = onOpenCities,
        onOpenMap = onOpenMap,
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
    onOpenCities: () -> Unit,
    onOpenMap: (OverviewRange) -> Unit,
    loadWallpaper: suspend () -> WallpaperData? = { null },
    modifier: Modifier = Modifier,
) {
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

    Column(modifier = modifier.fillMaxSize()) {
        OverviewHeader(
            state = state,
            onSelectRange = onSelectRange,
            showRangePicker = state.hasAnyRecordInDb,
        )

        when {
            state.loading ->
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

            // 全库没有轨迹：整页空态，范围选择器也收起来——没有数据可选。
            !state.hasAnyRecordInDb ->
                EmptyState(
                    icon = Icons.Outlined.Public,
                    title = stringResource(R.string.overview_empty_title),
                    body = stringResource(R.string.overview_empty_body),
                    modifier = Modifier.fillMaxSize().weight(1f),
                )

            // 当前范围没有轨迹：保留范围控件，用户能换一个范围出去。
            !state.hasAnyRecord ->
                EmptyState(
                    icon = Icons.Outlined.Public,
                    title = stringResource(R.string.overview_range_empty_title),
                    body = stringResource(R.string.overview_range_empty_body),
                    modifier = Modifier.fillMaxSize().weight(1f),
                )

            else ->
                OverviewList(
                    state = state,
                    onSelectRange = onSelectRange,
                    onOpenPlace = onOpenPlace,
                    onOpenPlaces = onOpenPlaces,
                    onOpenCities = onOpenCities,
                    onOpenMap = onOpenMap,
                    onExportWallpaper = { wallpaperOpen = true },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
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

@Composable
private fun OverviewHeader(
    state: OverviewUiState,
    onSelectRange: (OverviewRange) -> Unit,
    showRangePicker: Boolean,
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
                    .padding(
                        start = TrailSpacing.gutter,
                        end = TrailSpacing.gutter,
                        top = TrailSpacing.md,
                        bottom = TrailSpacing.sm,
                    ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.overview_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (showRangePicker) {
                    RangePicker(
                        selection = selection,
                        years = state.years,
                        onSelect = onSelectRange,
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

/**
 * 范围选择器。
 *
 * 从「一排胶囊」改成下拉是有意的：七个以上的选项横排会挤掉地图与数字的位置，
 * 而范围是一个低频操作，多一次点击换来首屏的完整。
 */
@Composable
private fun RangePicker(
    selection: OverviewRange,
    years: List<Int>,
    onSelect: (OverviewRange) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Box {
        Row(
            modifier =
                Modifier
                    .heightIn(min = TrailSpacing.minTouchTarget)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { expanded = true }
                    .padding(start = TrailSpacing.roomy, end = TrailSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = overviewRangeLabel(selection),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = Icons.Outlined.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RECENT_PRESETS.forEach { days ->
                RangeMenuItem(
                    label = stringResource(R.string.overview_range_recent, days),
                    selected = selection == OverviewRange.Recent(days),
                    onClick = {
                        onSelect(OverviewRange.Recent(days))
                        expanded = false
                    },
                )
            }
            RangeMenuItem(
                label = stringResource(R.string.overview_range_all),
                selected = selection == OverviewRange.All,
                onClick = {
                    onSelect(OverviewRange.All)
                    expanded = false
                },
            )
            years.forEach { year ->
                RangeMenuItem(
                    label = stringResource(R.string.overview_range_year, year),
                    selected =
                        selection == OverviewRange.Year(year) ||
                            (selection as? OverviewRange.Quarter)?.year == year,
                    onClick = {
                        onSelect(OverviewRange.Year(year))
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RangeMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun QuarterChips(
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TrailChipSpacing)) {
        TrailChip(
            label = stringResource(R.string.overview_quarter_all),
            selected = selected == null,
            onClick = { onSelect(null) },
            modifier = Modifier.weight(1f),
        )
        (1..4).forEach { quarter ->
            TrailChip(
                label = stringResource(R.string.overview_quarter_short, quarter),
                selected = selected == quarter,
                onClick = { onSelect(quarter) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun OverviewList(
    state: OverviewUiState,
    onSelectRange: (OverviewRange) -> Unit,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenCities: () -> Unit,
    onOpenMap: (OverviewRange) -> Unit,
    onExportWallpaper: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val range = state.range ?: return
    val summary = state.trend ?: return

    Column(
        modifier =
            modifier
                .widthIn(max = TrailSpacing.contentMaxWidth)
                .verticalScroll(rememberScrollState())
                .padding(
                    PaddingValues(
                        start = TrailSpacing.gutter,
                        end = TrailSpacing.gutter,
                        top = TrailSpacing.xs,
                        bottom = TrailSpacing.xl,
                    ),
                ),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        SummaryCard(state = state)
        RingCard(
            state = state,
            summary = summary,
            onExportWallpaper = onExportWallpaper,
        )
        YearsCard(state = state, onSelect = onSelectRange)
        TrendCard(state = state, range = range, summary = summary)
        MapThumbnailCard(
            state = state,
            onOpenMap = { onOpenMap(state.selection) },
        )
        PlacesCard(
            places = state.topPlaces,
            onOpenPlace = onOpenPlace,
            onOpenPlaces = onOpenPlaces,
        )
        CitiesCard(
            count = state.cityCount,
            onOpenCities = onOpenCities,
            onOpenPlaces = onOpenPlaces,
        )
        if (state.hoursAvailable) {
            HoursCard(hours = state.hours)
        }
    }
}

@Composable
private fun SummaryCard(state: OverviewUiState) {
    val summary = state.trend ?: return

    SectionCard {
        Text(
            text = overviewRangeLabel(state.selection),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.padding(top = TrailSpacing.xs),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = DistanceFormat.kilometers(summary.totalMeters),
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
        Row(modifier = Modifier.padding(top = TrailSpacing.md)) {
            SummaryCell(
                value = summary.activeDays.toString(),
                unit = "",
                label = stringResource(R.string.overview_metric_days),
                modifier = Modifier.weight(1f),
            )
            SummaryCell(
                value = DistanceFormat.kilometers(summary.averageMeters),
                unit = stringResource(R.string.unit_km),
                label = stringResource(R.string.overview_metric_daily),
                modifier = Modifier.weight(1f),
            )
            SummaryCell(
                value = state.cityCount.toString(),
                unit = stringResource(R.string.overview_metric_cities_unit),
                label = stringResource(R.string.overview_metric_cities),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryCell(
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = TrailType.numericMd,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 1.dp, bottom = 2.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 年轮：按数据量决定形态，数据太少时它只会是一个空环。 */
@Composable
private fun RingCard(
    state: OverviewUiState,
    summary: TrendSummary,
    onExportWallpaper: () -> Unit,
) {
    val totalKm = DistanceFormat.kilometers(summary.totalMeters)

    SectionCard(
        title = stringResource(R.string.overview_rings_title),
        note = stringResource(R.string.overview_rings_note),
        actionLabel = stringResource(R.string.overview_wallpaper_open),
        onAction = onExportWallpaper,
    ) {
        when (state.shape) {
            RingShape.STARTER ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = TrailSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.overview_rings_starter, summary.activeDays),
                        style = TrailType.numericLg,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.overview_rings_starter_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = TrailSpacing.xs),
                    )
                }

            RingShape.MONTH_ARC -> {
                ChartBox {
                    MonthArcChart(
                        months = state.months,
                        contentDescription =
                            stringResource(
                                R.string.overview_month_arc_desc,
                                summary.activeDays,
                                totalKm,
                            ),
                        modifier = Modifier.size(228.dp),
                    ) {
                        RingCenter(totalKm = totalKm, days = summary.activeDays)
                    }
                }
                Caption(text = stringResource(R.string.overview_month_arc_caption))
            }

            RingShape.RINGS -> {
                ChartBox {
                    RingChart(
                        years = state.rings,
                        contentDescription =
                            stringResource(
                                R.string.overview_rings_desc,
                                state.rings.size,
                                summary.activeDays,
                                totalKm,
                            ),
                        modifier = Modifier.size(228.dp),
                    ) {
                        RingCenter(totalKm = totalKm, days = summary.activeDays)
                    }
                }
                Caption(text = ringsCaption(state.rings))
            }
        }
    }
}

@Composable
private fun ChartBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().height(232.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun RingCenter(
    totalKm: String,
    days: Int,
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
                    days,
                ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = TrailSpacing.sm),
    )
}

@Composable
private fun ringsCaption(rings: List<RingYear>): String =
    if (rings.size <= 1) {
        stringResource(R.string.overview_range_year, rings.first().year)
    } else {
        stringResource(R.string.overview_rings_caption, rings.first().year, rings.last().year)
    }

/** 年份条：把「选年份」从菜单变成图形，点一下就切。 */
@Composable
private fun YearsCard(
    state: OverviewUiState,
    onSelect: (OverviewRange) -> Unit,
) {
    val years = state.allYears
    if (years.size <= 1) return

    val selectedYear =
        when (val selection = state.selection) {
            is OverviewRange.Year -> selection.year
            is OverviewRange.Quarter -> selection.year
            else -> null
        }
    val maxMeters = years.maxOf { it.distanceMeters }.coerceAtLeast(1.0)

    SectionCard(
        title = stringResource(R.string.overview_years_title),
        note = stringResource(R.string.overview_years_note),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(92.dp),
            horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
            verticalAlignment = Alignment.Bottom,
        ) {
            years.forEach { year ->
                YearBar(
                    year = year,
                    selected = year.year == selectedYear,
                    fraction = (year.distanceMeters / maxMeters).toFloat(),
                    onClick = { onSelect(OverviewRange.Year(year.year)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun YearBar(
    year: YearTotal,
    selected: Boolean,
    fraction: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val barColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(onClick = onClick)
                .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height((6 + 56 * fraction.coerceIn(0f, 1f)).dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(barColor),
        )
        Text(
            text = (year.year % 100).toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelSmall,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
    }
}

@Composable
private fun TrendCard(
    state: OverviewUiState,
    range: StatsRange,
    summary: TrendSummary,
) {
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

    SectionCard(
        title = stringResource(R.string.overview_trend_title),
        note = trendNote(range.bucket),
    ) {
        Text(
            text =
                stringResource(
                    R.string.stats_meta,
                    stringResource(R.string.stats_days_recorded, summary.activeDays),
                    stringResource(R.string.stats_daily_average, averageKm),
                ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BarChart(
            bars = bars,
            contentDescription =
                stringResource(
                    R.string.overview_trend_desc,
                    range.days,
                    summary.activeDays,
                    peakText.ifEmpty { "0" },
                ),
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
            Spacer(modifier = Modifier.size(TrailSpacing.xs))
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
        if (state.selection is OverviewRange.Recent) {
            Text(
                text = comparisonText(summary, range),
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
            stringResource(R.string.overview_axis_year, LocalDate.parse(point.start.value).year)
    }

/** 横轴标签：按柱子的数量决定每隔几根标一次，密排会互相压住。 */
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

@Composable
private fun MapThumbnailCard(
    state: OverviewUiState,
    onOpenMap: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.overview_map_title),
        note = overviewRangeLabel(state.selection),
    ) {
        DensityPreview(
            view = state.density,
            onClick = onOpenMap,
            label = stringResource(R.string.overview_map_open),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(MaterialTheme.shapes.small),
        )
    }
}

@Composable
private fun PlacesCard(
    places: List<PlaceUsage>,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.stats_places_title),
        note = stringResource(R.string.stats_places_note),
    ) {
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

/** 去过的城市：只显示数量与前几个，完整列表在城市页。 */
@Composable
private fun CitiesCard(
    count: Int,
    onOpenCities: () -> Unit,
    onOpenPlaces: () -> Unit,
) {
    val empty = count == 0

    SectionCard(
        title = stringResource(R.string.cities_title),
        actionLabel =
            stringResource(if (empty) R.string.cities_go_backfill else R.string.cities_open),
        onAction = if (empty) onOpenPlaces else onOpenCities,
    ) {
        Text(
            text = stringResource(R.string.cities_card_value, count),
            style = TrailType.numericLg,
            color =
                if (count > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Text(
            text = stringResource(if (empty) R.string.cities_note_empty else R.string.cities_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
    }
}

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

    SectionCard(
        title = stringResource(R.string.stats_hours_title),
        note = stringResource(R.string.stats_hours_note),
    ) {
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

/**
 * 范围选择器里的三个相对区间。
 *
 * 选择器传出去的是 `OverviewRange`，具体折算交给 `OverviewRanges.resolve`，
 * 它还会补上年、季度与全部。
 */
private val RECENT_PRESETS = listOf(7, 30, 90)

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
                months = LifetimeRings.months(days),
                shape = RingShape.MONTH_ARC,
                allYears = LifetimeRings.yearly(days),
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
                    ),
                hasAnyRecord = true,
                hasAnyRecordInDb = true,
                years = OverviewRanges.years(today, DayKey("2023-03-01")),
                cityCount = 23,
            )
        OverviewContent(
            state = state,
            onSelectRange = {},
            onOpenPlace = {},
            onOpenPlaces = {},
            onOpenCities = {},
            onOpenMap = {},
        )
    }
}
