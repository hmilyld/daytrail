package com.hmilyld.daytrail.ui.screens.trip

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.hmilyld.daytrail.domain.TripSummary
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TripListRow
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/** 全部行程列表。入口在历史页的「行程」卡片。 */
@Composable
fun TripsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenTrip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: TripsViewModel = viewModel(factory = appViewModelFactory(container))
    val trips by viewModel.trips.collectAsStateWithLifecycle()

    TripsContent(
        trips = trips,
        onBack = onBack,
        onOpenTrip = onOpenTrip,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripsContent(
    trips: List<TripSummary>,
    onBack: () -> Unit,
    onOpenTrip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.trip_title)) },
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
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (trips.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.Map,
                    title = stringResource(R.string.trips_empty_title),
                    body = stringResource(R.string.trips_empty_body),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier =
                        Modifier
                            .widthIn(max = TrailSpacing.contentMaxWidth)
                            .fillMaxWidth(),
                    contentPadding =
                        PaddingValues(
                            start = TrailSpacing.gutter,
                            end = TrailSpacing.gutter,
                            top = TrailSpacing.sm,
                            bottom = TrailSpacing.xl,
                        ),
                ) {
                    item {
                        SectionCard(title = stringResource(R.string.trip_title)) {
                            trips.forEachIndexed { index, trip ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                                TripListRow(
                                    trip = trip,
                                    onClick = { onOpenTrip(trip.startDay.value) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, name = "行程 - 列表")
@Composable
private fun TripsPreview() {
    DayTrailTheme {
        TripsContent(
            trips =
                listOf(
                    TripSummary(
                        startDay = DayKey("2026-11-12"),
                        endDay = DayKey("2026-11-15"),
                        route = listOf("上海", "杭州", "宁波"),
                        dayCount = 4,
                        stayCount = 9,
                        distanceMeters = 386_000.0,
                    ),
                    TripSummary(
                        startDay = DayKey("2026-10-01"),
                        endDay = DayKey("2026-10-03"),
                        route = listOf("上海", "苏州"),
                        dayCount = 3,
                        stayCount = 5,
                        distanceMeters = 120_000.0,
                    ),
                ),
            onBack = {},
            onOpenTrip = {},
        )
    }
}

@Preview(showBackground = true, name = "行程 - 空")
@Composable
private fun TripsEmptyPreview() {
    DayTrailTheme {
        TripsContent(
            trips = emptyList(),
            onBack = {},
            onOpenTrip = {},
        )
    }
}
