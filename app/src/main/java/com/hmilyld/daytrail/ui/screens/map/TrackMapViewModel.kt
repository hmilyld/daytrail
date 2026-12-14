package com.hmilyld.daytrail.ui.screens.map

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.DensityView
import com.hmilyld.daytrail.domain.OverviewRange
import com.hmilyld.daytrail.domain.OverviewRangeCodec
import com.hmilyld.daytrail.domain.OverviewRanges
import com.hmilyld.daytrail.domain.StatsRange
import com.hmilyld.daytrail.domain.StatsTrend
import com.hmilyld.daytrail.ui.screens.overview.densityOf
import com.hmilyld.daytrail.ui.screens.overview.earliestDay
import com.hmilyld.daytrail.ui.screens.overview.inRange
import com.hmilyld.daytrail.ui.screens.overview.toStatsDay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** 全屏地图页状态。 */
@Immutable
data class TrackMapUiState(
    val loading: Boolean = true,
    val selection: OverviewRange = OverviewRange.All,
    val range: StatsRange? = null,
    val density: DensityView? = null,
    val totalMeters: Double = 0.0,
    val activeDays: Int = 0,
)

/**
 * 全屏地图的 ViewModel。
 *
 * 只取一次快照：这一页是「看」，不是「监控」。录制中进入也不会跟着刷新——
 * 跟着刷新会让镜头在用户拖动时被拽回去（同样的道理见 DensityOverlay 的 fitKey）。
 *
 * 代价是进入时再聚合一次点云（几千行格子，毫秒级）。先接受，量起来再说。
 */
class TrackMapViewModel(
    private val repository: TrackRepository,
    rangeText: String,
) : ViewModel() {
    val uiState: StateFlow<TrackMapUiState> =
        flow {
            val selection = OverviewRangeCodec.decode(rangeText)
            val today = DayKeys.of(System.currentTimeMillis())
            val days = repository.observeDaysWithData().first()
            val range = OverviewRanges.resolve(selection, today, days.earliestDay())
            val statsDays = days.inRange(range).mapNotNull { it.toStatsDay() }
            val trend = StatsTrend.build(range, statsDays, emptyList())
            emit(
                TrackMapUiState(
                    loading = false,
                    selection = selection,
                    range = range,
                    density = repository.densityOf(range),
                    totalMeters = trend.totalMeters,
                    activeDays = trend.activeDays,
                ),
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TrackMapUiState(),
        )
}
