package com.hmilyld.daytrail.ui.screens.city

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amap.api.maps.AMap
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.domain.CityUnit
import com.hmilyld.daytrail.domain.CityVisitDay
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.MapBadge
import com.hmilyld.daytrail.ui.components.PaperCard
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.map.AmapView
import com.hmilyld.daytrail.ui.components.map.CityPlacesOverlay
import com.hmilyld.daytrail.ui.components.map.MapUnavailablePlaceholder
import com.hmilyld.daytrail.ui.components.map.rememberAmapAvailable
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 城市详情。
 *
 * 单位是**地级市全域**：标题写「苏州市」，数字与区县卡把昆山、常熟都算进来。
 * 列表里的市行只算市区，这里算全域，两处口径不同，页面上用副标题「全域」标明。
 * 省直辖县级市没有所属地级市，标题改为「省直辖」，副标题只写省名。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityDetailScreen(
    container: AppContainer,
    cityCode: String,
    cityName: String,
    onBack: () -> Unit,
    onOpenDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: CityDetailViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // 参数变化时重新加载；ViewModel 本身是共享的（见 4.9.1 的说明）。
    LaunchedEffect(cityCode) { viewModel.load(cityCode, cityName) }

    CityDetailContent(
        state = state,
        cityCode = cityCode,
        onBack = onBack,
        onOpenDay = onOpenDay,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CityDetailContent(
    state: CityDetailUiState,
    cityCode: String,
    onBack: () -> Unit,
    onOpenDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mapAvailable = rememberAmapAvailable()
    var amap by remember { mutableStateOf<AMap?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text =
                                if (state.directAdministrative) {
                                    stringResource(R.string.cities_direct)
                                } else {
                                    state.cityName
                                },
                        )
                        val scope =
                            when {
                                state.directAdministrative -> state.provinceName
                                state.provinceName.isNotBlank() ->
                                    stringResource(
                                        R.string.city_detail_scope,
                                        state.provinceName,
                                    )

                                else -> ""
                            }
                        if (scope.isNotBlank()) {
                            Text(
                                text = scope,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.loading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding =
                PaddingValues(
                    start = TrailSpacing.gutter,
                    end = TrailSpacing.gutter,
                    top = TrailSpacing.sm,
                    bottom = TrailSpacing.xl,
                ),
            verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
        ) {
            item(key = "metrics") {
                MetricsCard(state = state)
            }
            item(key = "map") {
                PaperCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                    ) {
                        if (mapAvailable) {
                            AmapView(
                                modifier = Modifier.fillMaxSize(),
                                onMapCreated = { map -> amap = map },
                            )
                            CityPlacesOverlay(
                                amap = amap,
                                places = state.places,
                                fitKey = cityCode,
                            )
                            MapBadge(
                                text =
                                    stringResource(
                                        R.string.city_detail_places,
                                        state.places.size,
                                        state.units.size,
                                    ),
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(TrailSpacing.sm),
                            )
                        } else {
                            MapUnavailablePlaceholder(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
            item(key = "units") {
                UnitsCard(units = state.units)
            }
            item(key = "visits") {
                VisitsCard(visits = state.visits, onOpenDay = onOpenDay)
            }
        }
    }
}

@Composable
private fun MetricsCard(state: CityDetailUiState) {
    val lastDay =
        state.totals.lastMs?.let { ms ->
            Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
        }

    SectionCard {
        Row {
            MetricCell(
                value = state.totals.visitDays.toString(),
                unit = stringResource(R.string.city_detail_unit_days),
                label = stringResource(R.string.city_detail_metric_days),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = state.totals.stayCount.toString(),
                unit = stringResource(R.string.city_detail_unit_stays),
                label = stringResource(R.string.city_detail_metric_stays),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = lastDay?.let { DateLabels.short(it) }.orEmpty(),
                unit = "",
                label = stringResource(R.string.city_detail_metric_last),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricCell(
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

@Composable
private fun UnitsCard(units: List<CityUnit>) {
    SectionCard(title = stringResource(R.string.city_detail_counties)) {
        if (units.isEmpty()) {
            Text(
                text = stringResource(R.string.city_detail_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        units.forEachIndexed { index, unit ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = unit.unitName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text =
                        stringResource(
                            R.string.city_detail_unit_days_stays,
                            unit.visitDays,
                            unit.stayCount,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun VisitsCard(
    visits: List<CityVisitDay>,
    onOpenDay: (String) -> Unit,
) {
    SectionCard(title = stringResource(R.string.city_detail_recent)) {
        if (visits.isEmpty()) {
            Text(
                text = stringResource(R.string.city_detail_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        visits.forEachIndexed { index, visit ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            val date = LocalDate.parse(visit.dayKey.value)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onOpenDay(visit.dayKey.value) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = DateLabels.short(date),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = visit.units.joinToString("、"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (visit.stayCount > 1) {
                        Text(
                            text =
                                stringResource(
                                    R.string.city_detail_stay_count,
                                    visit.stayCount,
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text =
                        stringResource(
                            R.string.city_detail_visit_time,
                            DateLabels.time(visit.startMs),
                            DateLabels.time(visit.endMs),
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
