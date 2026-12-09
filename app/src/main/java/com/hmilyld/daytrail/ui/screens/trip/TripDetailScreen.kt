package com.hmilyld.daytrail.ui.screens.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amap.api.maps.AMap
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.domain.TripSummary
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.Metric
import com.hmilyld.daytrail.ui.components.MetricRow
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TrailingChevron
import com.hmilyld.daytrail.ui.components.TripFormat
import com.hmilyld.daytrail.ui.components.map.AmapView
import com.hmilyld.daytrail.ui.components.map.MapUnavailablePlaceholder
import com.hmilyld.daytrail.ui.components.map.TripMapDay
import com.hmilyld.daytrail.ui.components.map.TripMapOverlay
import com.hmilyld.daytrail.ui.components.map.rememberAmapAvailable
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import java.time.LocalDate
import android.graphics.Color as AndroidColor

/**
 * 行程详情：整段旅程的多日地图 + 每日摘要。
 *
 * 行程本身是派生的；页面只读，入口在历史页的「行程」卡片或全部行程列表。
 * 多日地图只画折线，不画停留标记；停留与时间轴在单日详情里。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    startDay: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: TripDetailViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val key = remember(startDay) { DayKeys.parse(startDay) }

    LaunchedEffect(key) {
        if (key == null) {
            viewModel.markNotFound()
        } else {
            viewModel.load(key)
        }
    }

    TripDetailContent(
        state = state,
        onBack = onBack,
        onOpenDay = onOpenDay,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDetailContent(
    state: TripDetailUiState,
    onBack: () -> Unit,
    onOpenDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.trip_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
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
        val summary = state.summary
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                summary == null -> {
                    EmptyState(
                        icon = Icons.Outlined.Map,
                        title = stringResource(R.string.trip_not_found),
                        body = stringResource(R.string.trip_not_found_body),
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    TripBody(
                        state = state,
                        summary = summary,
                        onOpenDay = onOpenDay,
                    )
                }
            }
        }
    }
}

@Composable
private fun TripBody(
    state: TripDetailUiState,
    summary: TripSummary,
    onOpenDay: (String) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth >= TrailSpacing.wideBreakpoint) {
            Row(modifier = Modifier.fillMaxSize()) {
                TripMapPane(
                    tracks = state.tracks,
                    modifier = Modifier.weight(0.6f).fillMaxHeight(),
                )
                VerticalDivider()
                TripPanel(
                    summary = summary,
                    days = state.days,
                    onOpenDay = onOpenDay,
                    modifier = Modifier.weight(0.4f).fillMaxHeight(),
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                TripMapPane(
                    tracks = state.tracks,
                    modifier = Modifier.fillMaxWidth().weight(0.55f),
                )
                TripPanel(
                    summary = summary,
                    days = state.days,
                    onOpenDay = onOpenDay,
                    modifier = Modifier.fillMaxWidth().weight(0.45f),
                )
            }
        }
    }
}

/**
 * 多日折线的配色：从主题主色按色相错开。
 *
 * 不借用 `secondary`（起点/记录中）和 `tertiary`（数据缺失）——这两色在地图上有
 * 明确语义，当成「第 N 天」会让人把绿色线读成正在记录、把琥珀线读成数据有问题。
 * 四个色相都落在蓝紫区间，深浅与主色一致。
 */
@Composable
private fun tripDayColors(): List<Color> {
    val primary = MaterialTheme.colorScheme.primary
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(primary.toArgb(), hsv)
    return TRIP_DAY_HUE_SHIFTS.map { shift ->
        Color.hsv(
            hue = (hsv[0] + shift + 360f) % 360f,
            saturation = hsv[1],
            value = hsv[2],
        )
    }
}

/** 第 1–4 天相对主色的色相偏移（度）。 */
private val TRIP_DAY_HUE_SHIFTS = listOf(0f, 34f, -34f, 68f)

@Composable
private fun TripMapPane(
    tracks: List<TripDayTrack>,
    modifier: Modifier = Modifier,
) {
    val mapAvailable = rememberAmapAvailable()
    var amap by remember { mutableStateOf<AMap?>(null) }
    val colors = tripDayColors().map { it.toArgb() }
    val mapDays =
        tracks.mapIndexed { index, track ->
            TripMapDay(
                dateKey = track.dateKey,
                segments = track.segments,
                colorArgb = colors[index % colors.size],
            )
        }

    Box(modifier = modifier) {
        if (mapAvailable) {
            AmapView(
                modifier = Modifier.fillMaxSize(),
                onMapReady = { map -> amap = map },
            )
            TripMapOverlay(amap = amap, days = mapDays)
        } else {
            MapUnavailablePlaceholder(modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TripPanel(
    summary: TripSummary,
    days: List<TripDayDetail>,
    onOpenDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = TrailSpacing.lg,
                    vertical = TrailSpacing.md,
                ),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        TripSummaryCard(summary = summary)

        if (days.isNotEmpty()) {
            val dayColors = tripDayColors()
            SectionCard(title = stringResource(R.string.history_days_title)) {
                days.forEachIndexed { index, day ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    TripDayRow(
                        day = day,
                        color = dayColors[index % dayColors.size],
                        onOpenDay = onOpenDay,
                    )
                }
            }
        }
    }
}

@Composable
private fun TripSummaryCard(summary: TripSummary) {
    val untitled = stringResource(R.string.trip_untitled, summary.dayCount)
    val title = TripFormat.title(summary, untitled, stringResource(R.string.trip_route_separator))
    val range = TripFormat.dateRange(summary, stringResource(R.string.trip_date_separator))

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(TrailSpacing.lg)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = range,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.xs),
            )
            MetricRow(
                metrics =
                    listOf(
                        Metric(
                            value = summary.dayCount.toString(),
                            label = stringResource(R.string.trip_metric_days),
                        ),
                        Metric(
                            value = DistanceFormat.kilometers(summary.distanceMeters),
                            label = stringResource(R.string.trip_metric_distance),
                            unit = stringResource(R.string.unit_km),
                        ),
                        Metric(
                            value = summary.stayCount.toString(),
                            label = stringResource(R.string.trip_metric_stays),
                        ),
                    ),
                modifier = Modifier.padding(top = TrailSpacing.md),
            )
        }
    }
}

@Composable
private fun TripDayRow(
    day: TripDayDetail,
    color: Color,
    onOpenDay: (String) -> Unit,
) {
    val date = runCatching { LocalDate.parse(day.dateKey) }.getOrNull()
    val dateLabel = date?.let(DateLabels::full) ?: day.dateKey
    val detail =
        if (day.timeRange.isBlank()) {
            stringResource(R.string.trip_day_stays, day.stayCount)
        } else {
            stringResource(R.string.trip_day_meta, day.timeRange, day.stayCount)
        }
    val distance = stringResource(R.string.trip_day_distance, day.distanceKm)
    val spoken = stringResource(R.string.trip_day_desc, dateLabel, detail, distance)
    val openLabel = stringResource(R.string.trip_day_open)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onOpenDay(day.dateKey) }
                .heightIn(min = 56.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    onClick(label = openLabel) {
                        onOpenDay(day.dateKey)
                        true
                    }
                }.padding(vertical = TrailSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 地图上的颜色只有配上这里的圆点才能反查到具体哪一天。
        // 地图不可用（x86_64）时，这也是唯一能区分「这是第几天」的线索。
        Box(
            modifier =
                Modifier
                    .padding(end = TrailSpacing.sm)
                    .size(10.dp)
                    .background(color = color, shape = CircleShape),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateLabel,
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
        Text(
            text = distance,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(TrailSpacing.xs))
        TrailingChevron()
    }
}

@Preview(showBackground = true, name = "行程详情")
@Composable
private fun TripDetailPreview() {
    DayTrailTheme {
        TripDetailContent(
            state =
                TripDetailUiState(
                    loading = false,
                    summary =
                        TripSummary(
                            startDay = DayKey("2026-11-12"),
                            endDay = DayKey("2026-11-15"),
                            route = listOf("上海", "杭州", "宁波"),
                            dayCount = 4,
                            stayCount = 9,
                            distanceMeters = 386_000.0,
                        ),
                    days =
                        listOf(
                            TripDayDetail("2026-11-12", "86.2", 3, "08:12 – 19:40"),
                            TripDayDetail("2026-11-13", "41.7", 2, "09:03 – 18:22"),
                            TripDayDetail("2026-11-14", "12.4", 1, "10:00 – 17:15"),
                        ),
                    tracks = emptyList(),
                ),
            onBack = {},
            onOpenDay = {},
        )
    }
}
