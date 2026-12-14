package com.hmilyld.daytrail.ui.screens.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.amap.api.maps.AMap
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.ui.components.MapBadge
import com.hmilyld.daytrail.ui.components.map.AmapView
import com.hmilyld.daytrail.ui.components.map.DensityOverlay
import com.hmilyld.daytrail.ui.components.map.MapUnavailablePlaceholder
import com.hmilyld.daytrail.ui.components.map.rememberAmapAvailable
import com.hmilyld.daytrail.ui.screens.overview.overviewRangeLabel
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 全屏地图：按某个时间范围看密度点云。
 *
 * 独立成一页而不是在总览里就地展开：总览的缩略卡是位图自绘（不挂 AmapView，
 * 见 4.16），展开如果要换成真地图，状态与手势都会混在一起。独立页只有一个
 * `AmapView`，进出都走 `MapViewCache`，和今日页互不干扰。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMapScreen(
    container: AppContainer,
    rangeText: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: TrackMapViewModel =
        viewModel(
            // 同 CityDetail：不带 key 会一直复用第一次打开时那个范围的实例。
            key = "track-map-$rangeText",
            factory =
                viewModelFactory {
                    initializer {
                        TrackMapViewModel(container.trackRepository, rangeText)
                    }
                },
        )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TrackMapContent(state = state, onBack = onBack, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackMapContent(
    state: TrackMapUiState,
    onBack: () -> Unit,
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
                        Text(text = overviewRangeLabel(state.selection))
                        if (!state.loading && state.activeDays > 0) {
                            Text(
                                text =
                                    stringResource(
                                        R.string.overview_map_summary,
                                        DistanceFormat.kilometers(state.totalMeters),
                                        state.activeDays,
                                    ),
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
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                return@Box
            }
            if (!mapAvailable) {
                MapUnavailablePlaceholder(modifier = Modifier.fillMaxSize())
                return@Box
            }

            AmapView(
                modifier = Modifier.fillMaxSize(),
                onMapCreated = { map -> amap = map },
            )
            DensityOverlay(
                amap = amap,
                view = state.density,
                fitKey = state.selection,
            )
            MapBadge(
                text =
                    stringResource(
                        R.string.overview_map_summary,
                        DistanceFormat.kilometers(state.totalMeters),
                        state.activeDays,
                    ),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(TrailSpacing.gutter),
            )
        }
    }
}
