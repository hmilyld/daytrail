package com.hmilyld.daytrail.ui.screens.stats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.StaySegmentEntity
import com.hmilyld.daytrail.data.db.entity.TrackDayEntity
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.ActivityHours
import com.hmilyld.daytrail.domain.DatedTrackPointSample
import com.hmilyld.daytrail.domain.HourBucket
import com.hmilyld.daytrail.domain.PlaceRanking
import com.hmilyld.daytrail.domain.PlaceRef
import com.hmilyld.daytrail.domain.PlaceStay
import com.hmilyld.daytrail.domain.PlaceUsage
import com.hmilyld.daytrail.domain.StatsDay
import com.hmilyld.daytrail.domain.StatsPeriod
import com.hmilyld.daytrail.domain.StatsRange
import com.hmilyld.daytrail.domain.StatsRanges
import com.hmilyld.daytrail.domain.StatsTrend
import com.hmilyld.daytrail.domain.TrendSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** 统计页状态。 */
@Immutable
data class StatsUiState(
    val period: StatsPeriod = StatsPeriod.LAST_30,
    val loading: Boolean = true,
    val range: StatsRange? = null,
    val trend: TrendSummary? = null,
    val hours: List<HourBucket> = emptyList(),
    val topPlaces: List<PlaceUsage> = emptyList(),
    val hasAnyRecord: Boolean = false,
)

/**
 * 统计页 ViewModel。
 *
 * 数据分两类：
 * - 指标与趋势读 `track_day`，数据量很小；
 * - 时段分布要读原始点，90 天可能有几万个，只取四列并在 Default 调度器上算。
 *
 * 录制中 `track_day` 每分钟重算一次，页面会跟着刷新；
 * 页面离开后 `WhileSubscribed` 停掉订阅，不在后台扫库。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    private val period = MutableStateFlow(StatsPeriod.LAST_30)

    val uiState: StateFlow<StatsUiState> =
        combine(period, DayKeys.todayChanges()) { selected, today -> selected to today }
            .distinctUntilChanged()
            .flatMapLatest { (selected, today) ->
                val range = StatsRanges.endingOn(today, selected)
                val previous = StatsRanges.previous(range)
                combine(
                    repository.observeRange(range.start, range.end),
                    repository.observeRange(previous.start, previous.end),
                    repository.observeStaysRange(range.start, range.end),
                    repository.observePlaces(),
                ) { days, previousDays, stays, places ->
                    StatsInputs(
                        range = range,
                        days = days,
                        previousDays = previousDays,
                        stays = stays,
                        places = places,
                    )
                }.mapLatest { inputs ->
                    val samples = repository.pointSamples(inputs.range.start, inputs.range.end)
                    withContext(Dispatchers.Default) { buildState(inputs, samples) }
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatsUiState(),
            )

    fun selectPeriod(value: StatsPeriod) {
        period.value = value
    }

    private fun buildState(
        inputs: StatsInputs,
        samples: List<DatedTrackPointSample>,
    ): StatsUiState {
        val days = inputs.days.mapNotNull { it.toStatsDay() }
        val previousDays = inputs.previousDays.mapNotNull { it.toStatsDay() }
        val trend = StatsTrend.build(inputs.range, days, previousDays)
        val stays = inputs.stays.mapNotNull { it.toPlaceStay() }
        val places = inputs.places.map { it.toPlaceRef() }
        val ranking = PlaceRanking.rank(stays, places, limit = TOP_PLACES)

        return StatsUiState(
            period = inputs.range.period,
            loading = false,
            range = inputs.range,
            trend = trend,
            hours = ActivityHours.buckets(samples),
            topPlaces = ranking,
            hasAnyRecord = trend.activeDays > 0,
        )
    }

    private data class StatsInputs(
        val range: StatsRange,
        val days: List<TrackDayEntity>,
        val previousDays: List<TrackDayEntity>,
        val stays: List<StaySegmentEntity>,
        val places: List<PlaceSummary>,
    )

    private fun TrackDayEntity.toStatsDay(): StatsDay? {
        val key = DayKeys.parse(dateKey) ?: return null
        return StatsDay(
            dateKey = key,
            distanceMeters = distanceMeters,
            pointCount = pointCount,
        )
    }

    private fun StaySegmentEntity.toPlaceStay(): PlaceStay? {
        val id = placeId ?: return null
        val key = DayKeys.parse(dayKey) ?: return null
        return PlaceStay(
            placeId = id,
            dayKey = key,
            startMs = startMs,
            endMs = endMs,
        )
    }

    private fun PlaceSummary.toPlaceRef(): PlaceRef =
        PlaceRef(
            id = place.id,
            label = place.label,
            suppressed = place.suppressed,
        )

    private companion object {
        const val TOP_PLACES = 5
    }
}
