package com.hmilyld.daytrail.ui.screens.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TripsContent(
        state = state,
        onBack = onBack,
        onOpenTrip = onOpenTrip,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripsContent(
    state: TripsUiState,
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
            when {
                state.loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                state.trips.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Outlined.Map,
                        title = stringResource(R.string.trips_empty_title),
                        body = stringResource(R.string.trips_empty_body),
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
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
                        verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
                    ) {
                        // 行程是全时段、无上限的列表：交给 LazyColumn 逐行组合，
                        // 不能在单个 item 里 forEach 全表。
                        itemsIndexed(state.trips, key = {
                            _,
                            trip,
                            ->
                            trip.startDay.value
                        }) { _, trip ->
                            SectionCard {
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
            state =
                TripsUiState(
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
                    loading = false,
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
            state = TripsUiState(loading = false),
            onBack = {},
            onOpenTrip = {},
        )
    }
}
