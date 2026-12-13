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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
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
import com.hmilyld.daytrail.domain.HourBucket
import com.hmilyld.daytrail.domain.PlaceUsage
import com.hmilyld.daytrail.domain.StatsBucket
import com.hmilyld.daytrail.domain.StatsDay
import com.hmilyld.daytrail.domain.StatsPeriod
import com.hmilyld.daytrail.domain.StatsRange
import com.hmilyld.daytrail.domain.StatsRanges
import com.hmilyld.daytrail.domain.StatsTrend
import com.hmilyld.daytrail.domain.TrendPoint
import com.hmilyld.daytrail.domain.TrendSummary
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.BarChart
import com.hmilyld.daytrail.ui.components.ChartBar
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TrailingChevron
import com.hmilyld.daytrail.ui.components.trailSegmentedColors
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType
import java.time.LocalDate
import kotlin.math.abs

/**
 * 统计页：趋势、时段、常去地点。
 *
 * 三块回答三个不同的问题：这段时间走了多少、什么时候在路上、时间花在了哪。
 * 页面只读本地数据，不发任何网络请求。
 */
@Composable
fun OverviewScreen(
    container: AppContainer,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: OverviewViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OverviewContent(
        state = state,
        onSelectPeriod = viewModel::selectPeriod,
        onOpenPlace = onOpenPlace,
        onOpenPlaces = onOpenPlaces,
        modifier = modifier,
    )
}

@Composable
private fun OverviewContent(
    state: OverviewUiState,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        StatsHeader(selected = state.period, onSelect = onSelectPeriod)
        Box(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                // 首帧要读原始点算时段分布（90 天可能几万点），空等不如给个进度。
                // 与历史页、行程页保持同一种加载态。
                state.loading ->
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                    )
                !state.hasAnyRecord ->
                    EmptyState(
                        icon = Icons.Outlined.BarChart,
                        title = stringResource(R.string.stats_empty_title),
                        body = stringResource(R.string.stats_empty_body),
                        modifier = Modifier.fillMaxSize(),
                    )
                else ->
                    StatsList(
                        state = state,
                        onOpenPlace = onOpenPlace,
                        onOpenPlaces = onOpenPlaces,
                    )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsHeader(
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit,
) {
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
            Text(
                text = stringResource(R.string.overview_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(TrailSpacing.sm))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val periods = StatsPeriod.entries
                periods.forEachIndexed { index, period ->
                    SegmentedButton(
                        selected = selected == period,
                        onClick = { onSelect(period) },
                        shape = SegmentedButtonDefaults.itemShape(index, periods.size),
                        colors = trailSegmentedColors(),
                    ) {
                        Text(text = stringResource(period.labelRes()))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsList(
    state: OverviewUiState,
    onOpenPlace: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
) {
    val range = state.range ?: return
    val summary = state.trend ?: return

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
        OverviewCard(range = range, summary = summary)
        HoursCard(hours = state.hours)
        PlacesCard(
            places = state.topPlaces,
            onOpenPlace = onOpenPlace,
            onOpenPlaces = onOpenPlaces,
        )
    }
}

/** 总里程 + 趋势。数字是主角，柱状图是它的脚注。 */
@Composable
private fun OverviewCard(
    range: StatsRange,
    summary: TrendSummary,
) {
    val period = range.period
    val endDate = LocalDate.parse(range.end.value)
    val totalKm = DistanceFormat.kilometers(summary.totalMeters)
    val averageKm = DistanceFormat.kilometers(summary.averageMeters)
    val peak = summary.peak
    val peakKm = peak?.let { DistanceFormat.kilometers(it.distanceMeters) }.orEmpty()
    val peakText =
        if (peak == null) {
            ""
        } else {
            val start = DateLabels.short(LocalDate.parse(peak.start.value))
            if (period.bucket == StatsBucket.WEEK) {
                stringResource(R.string.stats_peak_week, peakKm, start)
            } else {
                stringResource(R.string.stats_peak_day, peakKm, start)
            }
        }
    val comparison = summary.comparisonPercent
    val comparisonText =
        if (comparison == null) {
            if (summary.previousActiveDays == 0) {
                stringResource(R.string.stats_compare_none, period.days)
            } else {
                stringResource(R.string.stats_compare_no_distance, period.days)
            }
        } else if (abs(comparison) <= 3) {
            stringResource(R.string.stats_compare_same, period.days)
        } else if (comparison > 0) {
            stringResource(R.string.stats_compare_more, period.days, comparison)
        } else {
            stringResource(R.string.stats_compare_less, period.days, -comparison)
        }
    val bars =
        summary.points.mapIndexed { index, point ->
            ChartBar(
                value = point.distanceMeters.toFloat(),
                missing = !point.hasRecord,
                zeroStub = point.hasRecord && point.distanceMeters <= 0.0,
                label = trendLabel(summary.points, index, period.bucket),
            )
        }
    val description =
        stringResource(
            R.string.stats_trend_desc,
            period.days,
            summary.activeDays,
            peakKm.ifEmpty { "0" },
        )
    val meta =
        stringResource(
            R.string.stats_meta,
            stringResource(R.string.stats_days_recorded, summary.activeDays),
            stringResource(R.string.stats_daily_average, averageKm),
        )

    SectionCard {
        Text(
            text =
                stringResource(
                    R.string.stats_range_label,
                    period.days,
                    DateLabels.short(endDate),
                ),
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
            text = meta,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
        Text(
            text = comparisonText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.hairline),
        )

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
                text =
                    stringResource(
                        if (period.bucket == StatsBucket.WEEK) {
                            R.string.stats_trend_missing_week
                        } else {
                            R.string.stats_trend_missing_day
                        },
                    ),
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
        // 只有排行前几个地点的话，用户就再也找不到改名/合并的入口了。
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
 * 横轴标签。7 天每根都标；30 天每 5 根；90 天按周每 3 根。
 * 密排时全标会互相压住，反而一个都看不清。
 */
private fun trendLabel(
    points: List<TrendPoint>,
    index: Int,
    bucket: StatsBucket,
): String? {
    val last = points.lastIndex
    val show =
        when {
            points.size <= 7 -> true
            bucket == StatsBucket.WEEK -> index % 3 == 0 || (index == last && last % 3 >= 2)
            else -> index % 5 == 0 || (index == last && last % 5 >= 3)
        }
    if (!show) return null
    return DateLabels.axis(LocalDate.parse(points[index].start.value))
}

private fun StatsPeriod.labelRes(): Int =
    when (this) {
        StatsPeriod.LAST_7 -> R.string.stats_period_7
        StatsPeriod.LAST_30 -> R.string.stats_period_30
        StatsPeriod.LAST_90 -> R.string.stats_period_90
    }

@Preview(showBackground = true, name = "统计 - 有数据")
@Composable
private fun OverviewPreview() {
    DayTrailTheme {
        val range = StatsRanges.endingOn(DayKey("2026-12-09"), StatsPeriod.LAST_30)
        val days =
            StatsRanges.days(range).mapIndexed { index, key ->
                val hasRecord = index % 4 != 0
                StatsDay(
                    dateKey = key,
                    distanceMeters = if (hasRecord) (index % 7 + 1) * 800.0 else 0.0,
                    pointCount = if (hasRecord) 20 else 0,
                )
            }
        val trend = StatsTrend.build(range, days, emptyList())
        val state =
            OverviewUiState(
                period = range.period,
                loading = false,
                range = range,
                trend = trend,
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
            )
        OverviewContent(
            state = state,
            onSelectPeriod = {},
            onOpenPlace = {},
            onOpenPlaces = {},
        )
    }
}

@Preview(showBackground = true, name = "统计 - 空")
@Composable
private fun OverviewEmptyPreview() {
    DayTrailTheme {
        OverviewContent(
            state = OverviewUiState(loading = false, hasAnyRecord = false),
            onSelectPeriod = {},
            onOpenPlace = {},
            onOpenPlaces = {},
        )
    }
}
