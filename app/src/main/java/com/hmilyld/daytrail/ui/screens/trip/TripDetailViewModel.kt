package com.hmilyld.daytrail.ui.screens.trip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.data.repo.toStaySegment
import com.hmilyld.daytrail.domain.TrackDisplay
import com.hmilyld.daytrail.domain.TrackPointSample
import com.hmilyld.daytrail.domain.TripSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 行程详情里的某一天。 */
data class TripDayDetail(
    val dateKey: String,
    val distanceKm: String,
    val stayCount: Int,
    val timeRange: String,
)

/** 行程详情地图上的一天。颜色由界面按天分配，不在数据层决定。 */
data class TripDayTrack(
    val dateKey: String,
    val segments: List<List<GeoPoint>>,
)

data class TripDetailUiState(
    val loading: Boolean = true,
    val summary: TripSummary? = null,
    val days: List<TripDayDetail> = emptyList(),
    val tracks: List<TripDayTrack> = emptyList(),
)

/**
 * 行程详情 ViewModel。
 *
 * 行程本身是派生的：先按起始日找到当前的 [TripSummary]，再加载区间内的日汇总、
 * 采样点与停留。行程详情只读，不修改任何原始数据。
 */
class TripDetailViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TripDetailUiState())
    val uiState: StateFlow<TripDetailUiState> = _uiState.asStateFlow()

    private var loadedStart: DayKey? = null

    fun load(startDay: DayKey) {
        if (loadedStart == startDay) return
        loadedStart = startDay
        viewModelScope.launch {
            _uiState.value = TripDetailUiState(loading = true)
            val summary =
                repository
                    .observeTrips()
                    .first()
                    .firstOrNull { it.startDay == startDay }
            if (summary == null) {
                _uiState.value = TripDetailUiState(loading = false)
                return@launch
            }

            val rows = repository.observeRange(summary.startDay, summary.endDay).first()
            val (days, tracks) =
                withContext(Dispatchers.Default) {
                    val dayDetails = mutableListOf<TripDayDetail>()
                    val dayTracks = mutableListOf<TripDayTrack>()
                    rows.filter { it.pointCount > 0 }.forEach { row ->
                        val key = DayKeys.parse(row.dateKey) ?: return@forEach
                        val points = repository.pointsOfDay(key)
                        val stays = repository.staysOfDay(key)
                        val samples =
                            points.map { point ->
                                TrackPointSample(
                                    timestampMs = point.timestampMs,
                                    point = GeoPoint(point.latitude, point.longitude),
                                    accuracyMeters = point.accuracyMeters,
                                )
                            }
                        val segments =
                            TrackDisplay.segments(
                                points = samples,
                                stays = stays.map { it.toStaySegment() },
                            )
                        dayTracks += TripDayTrack(dateKey = row.dateKey, segments = segments)
                        val startedAt = row.startedAt
                        val endedAt = row.endedAt
                        dayDetails +=
                            TripDayDetail(
                                dateKey = row.dateKey,
                                distanceKm = DistanceFormat.kilometers(row.distanceMeters),
                                stayCount = stays.size,
                                timeRange =
                                    if (startedAt != null && endedAt != null) {
                                        "${DateLabels.time(
                                            startedAt,
                                        )} – ${DateLabels.time(endedAt)}"
                                    } else {
                                        ""
                                    },
                            )
                    }
                    dayDetails to dayTracks
                }

            _uiState.value =
                TripDetailUiState(
                    loading = false,
                    summary = summary,
                    days = days,
                    tracks = tracks,
                )
        }
    }

    /** 起始日无法解析时的空状态。 */
    fun markNotFound() {
        loadedStart = null
        _uiState.value = TripDetailUiState(loading = false)
    }
}
