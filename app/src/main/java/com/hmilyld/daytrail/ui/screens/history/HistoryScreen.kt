package com.hmilyld.daytrail.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.domain.TripSummary
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.DayListRow
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.HeatCalendar
import com.hmilyld.daytrail.ui.components.HeatLegend
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TripListRow
import com.hmilyld.daytrail.ui.screens.trip.TripsUiState
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType

/**
 * 历史页：行程 + 月份切换 + 本月合计（热力日历）+ 每天的列表。
 *
 * 行程是全时段的，不跟月份翻页；放在最上面，回答「最近去了哪」。
 * 月历和日列表仍然只读选中的月份，两者互不干扰。
 */
@Composable
fun HistoryScreen(
    container: AppContainer,
    onOpenDay: (String) -> Unit,
    onOpenTrip: (String) -> Unit,
    onOpenTrips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HistoryViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recentTrips by viewModel.recentTrips.collectAsStateWithLifecycle()

    HistoryContent(
        state = state,
        recentTrips = recentTrips,
        onOpenDay = onOpenDay,
        onOpenTrip = onOpenTrip,
        onOpenTrips = onOpenTrips,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        modifier = modifier,
    )
}

@Composable
private fun HistoryContent(
    state: HistoryUiState,
    recentTrips: TripsUiState,
    onOpenDay: (String) -> Unit,
    onOpenTrip: (String) -> Unit,
    onOpenTrips: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = TrailSpacing.gutter,
                        end = TrailSpacing.sm,
                        top = TrailSpacing.md,
                        bottom = TrailSpacing.sm,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onPreviousMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.history_previous_month),
                )
            }
            Text(
                text = stringResource(R.string.history_month_label, state.year, state.month),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(onClick = onNextMonth, enabled = state.canGoNext) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.history_next_month),
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (state.loading || recentTrips.loading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (state.days.isEmpty() && recentTrips.trips.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.CalendarMonth,
                    title = stringResource(R.string.history_empty_title),
                    body = stringResource(R.string.history_empty_body),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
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
                    // 有记录就展示入口：没有行程时卡片里给出说明，
                    // 否则「把常去地点标成家」的提示藏在只有形成行程才能进入的页面里。
                    if (recentTrips.trips.isNotEmpty() || state.days.isNotEmpty()) {
                        TripsCard(
                            trips = recentTrips.trips,
                            onOpenTrip = onOpenTrip,
                            onOpenTrips = onOpenTrips,
                        )
                    }

                    if (state.days.isEmpty()) {
                        MonthEmptyCard()
                    } else {
                        MonthSummaryCard(state = state)

                        SectionCard(title = stringResource(R.string.history_days_title)) {
                            state.days.forEachIndexed { index, day ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                                DayListRow(
                                    dayOfMonth = day.dayOfMonth,
                                    weekday = day.weekday,
                                    distanceKm = day.distanceKm,
                                    onClick = { onOpenDay(day.dateKey) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 最近的几次行程。全时段，不随月份变化。 */
@Composable
private fun TripsCard(
    trips: List<TripSummary>,
    onOpenTrip: (String) -> Unit,
    onOpenTrips: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.trip_title),
        actionLabel = stringResource(R.string.action_all),
        onAction = onOpenTrips,
    ) {
        if (trips.isEmpty()) {
            Text(
                text = stringResource(R.string.trips_card_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            trips.forEachIndexed { index, trip ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                TripListRow(
                    trip = trip,
                    onClick = { onOpenTrip(trip.startDay.value) },
                )
            }
        }
    }
}

/** 选中的月份没有记录，但还有行程可看：不要把整页换成空状态。 */
@Composable
private fun MonthEmptyCard() {
    SectionCard {
        Text(
            text = stringResource(R.string.history_empty_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.history_empty_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
    }
}

/** 本月合计。数字是主角，热力日历是它的脚注。 */
@Composable
private fun MonthSummaryCard(state: HistoryUiState) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(TrailSpacing.lg)) {
            Text(
                text = stringResource(R.string.history_month_total_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = TrailSpacing.xs),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = DistanceFormat.kilometers(state.monthTotalKm * 1000.0),
                    style = TrailType.heroNumber,
                    color =
                        if (state.monthTotalKm > 0.0) {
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
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.history_active_days, state.activeDays),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = TrailSpacing.sm),
                )
            }

            HeatCalendar(
                year = state.year,
                month = state.month,
                monthKm = state.monthlyKm,
                modifier = Modifier.padding(top = TrailSpacing.lg),
            )

            Row(
                modifier = Modifier.padding(top = TrailSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeatLegend()
                Spacer(modifier = Modifier.weight(1f))
                if (state.averageKm.isNotBlank()) {
                    Text(
                        text =
                            stringResource(
                                R.string.history_daily_average,
                                state.averageKm,
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun previewTrip(): TripSummary =
    TripSummary(
        startDay = DayKey("2026-11-12"),
        endDay = DayKey("2026-11-15"),
        route = listOf("上海", "杭州", "宁波"),
        dayCount = 4,
        stayCount = 9,
        distanceMeters = 386_000.0,
    )

@Preview(showBackground = true, name = "历史 - 有数据")
@Composable
private fun HistoryListPreview() {
    DayTrailTheme {
        HistoryContent(
            state =
                HistoryUiState(
                    year = 2026,
                    month = 11,
                    monthlyKm = List(30) { if (it % 3 == 0) 40.0 else 0.0 },
                    days =
                        listOf(
                            DayCard("2026-11-18", 18, "周二", 86.2),
                            DayCard("2026-11-17", 17, "周一", 41.7),
                            DayCard("2026-11-16", 16, "周日", 12.4),
                        ),
                    canGoNext = true,
                    monthTotalKm = 486.2,
                    activeDays = 19,
                    averageKm = "25.6",
                ),
            recentTrips = TripsUiState(trips = listOf(previewTrip()), loading = false),
            onOpenDay = {},
            onOpenTrip = {},
            onOpenTrips = {},
            onPreviousMonth = {},
            onNextMonth = {},
        )
    }
}

@Preview(showBackground = true, name = "历史 - 空")
@Composable
private fun HistoryEmptyPreview() {
    DayTrailTheme {
        HistoryContent(
            state = HistoryUiState(year = 2026, month = 11),
            recentTrips = TripsUiState(loading = false),
            onOpenDay = {},
            onOpenTrip = {},
            onOpenTrips = {},
            onPreviousMonth = {},
            onNextMonth = {},
        )
    }
}
