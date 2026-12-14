package com.hmilyld.daytrail.ui.screens.overview

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.ActivityHours
import com.hmilyld.daytrail.domain.DatedTrackPointSample
import com.hmilyld.daytrail.domain.DaySummary
import com.hmilyld.daytrail.domain.DensityView
import com.hmilyld.daytrail.domain.HourBucket
import com.hmilyld.daytrail.domain.LifetimeRings
import com.hmilyld.daytrail.domain.OverviewRange
import com.hmilyld.daytrail.domain.OverviewRanges
import com.hmilyld.daytrail.domain.PlaceRanking
import com.hmilyld.daytrail.domain.PlaceRef
import com.hmilyld.daytrail.domain.PlaceUsage
import com.hmilyld.daytrail.domain.RingShape
import com.hmilyld.daytrail.domain.RingShapes
import com.hmilyld.daytrail.domain.RingYear
import com.hmilyld.daytrail.domain.StatsRange
import com.hmilyld.daytrail.domain.StatsRanges
import com.hmilyld.daytrail.domain.StatsTrend
import com.hmilyld.daytrail.domain.TrendSummary
import com.hmilyld.daytrail.domain.YearTotal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** 总览页状态。 */
@Immutable
data class OverviewUiState(
    val selection: OverviewRange = OverviewRange.Recent(30),
    val loading: Boolean = true,
    val range: StatsRange? = null,
    val trend: TrendSummary? = null,
    val rings: List<RingYear> = emptyList(),
    /** 月度弧的数据；只有 [shape] 为 MONTH_ARC 时才画。 */
    val months: List<Int> = emptyList(),
    val shape: RingShape = RingShape.STARTER,
    /** 年份条：全库每年的总量，**不随范围变化**，否则点一年就看不到别的年份。 */
    val allYears: List<YearTotal> = emptyList(),
    val hours: List<HourBucket> = emptyList(),
    /** 范围太大时不读原始点，时段分布整块隐藏，而不是给一张空图。 */
    val hoursAvailable: Boolean = true,
    val topPlaces: List<PlaceUsage> = emptyList(),
    /** 当前范围有没有轨迹。 */
    val hasAnyRecord: Boolean = false,
    /** 全库有没有轨迹。两个空态要分开：全库空才隐藏范围控件。 */
    val hasAnyRecordInDb: Boolean = false,
    /** 范围选择器里可选的年份，最新在前。 */
    val years: List<Int> = emptyList(),
    /** 密度点云；这段时间一个点都没有时为 null。 */
    val density: DensityView? = null,
    /** 去过的城市数量。与时间范围无关，是累计资产。 */
    val cityCount: Int = 0,
)

/**
 * 总览页 ViewModel。
 *
 * 数据分三类，代价差两个数量级：
 * - 汇总、趋势、年轮读 `track_day`，十年也只有 3650 行，可以随范围随便切；
 * - 常去地点读区间内的停留段，万级以内；
 * - 时段分布要读**原始点**，所以设了 [MAX_SAMPLE_DAYS] 上限：
 *   十年的点有几十万行，为了 24 根柱子把几十兆拉进内存并不划算。
 *
 * 范围可以是「全部」，它的起点来自库里最早的一条记录，所以区间本身
 * 要等 `track_day` 到齐才能算——`observeDaysWithData` 先发，再算区间与其余数据。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    private val selection = MutableStateFlow<OverviewRange>(OverviewRange.Recent(30))

    val uiState: StateFlow<OverviewUiState> =
        combine(selection, DayKeys.todayChanges()) { selected, today -> selected to today }
            .distinctUntilChanged()
            .flatMapLatest { (selected, today) ->
                repository.observeDaysWithData().map { days -> Snapshot(selected, today, days) }
            }.mapLatest { snapshot ->
                withContext(Dispatchers.Default) { buildState(snapshot) }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = OverviewUiState(),
            )

    fun selectRange(value: OverviewRange) {
        selection.value = value
    }

    private suspend fun buildState(snapshot: Snapshot): OverviewUiState {
        val allDays = snapshot.days
        val earliest = allDays.earliestDay()
        val range = OverviewRanges.resolve(snapshot.selection, snapshot.today, earliest)
        val years = OverviewRanges.years(snapshot.today, earliest)

        val previousRange = StatsRanges.previous(range)
        val inRange = allDays.inRange(range)
        val previousDays = allDays.inRange(previousRange).mapNotNull { it.toStatsDay() }
        val statsDays = inRange.mapNotNull { it.toStatsDay() }
        val trend = StatsTrend.build(range, statsDays, previousDays)
        val rings = LifetimeRings.build(statsDays)
        val shape = RingShapes.choose(rings.size, trend.activeDays)

        val stays = repository.observeStaysRange(range.start, range.end).first()
        val places = repository.observePlaces().first()
        val ranking =
            PlaceRanking.rank(
                stays.mapNotNull {
                    it.toPlaceStay()
                },
                places.map { it.toPlaceRef() },
            )

        val samples = loadSamples(range)
        return OverviewUiState(
            selection = snapshot.selection,
            loading = false,
            range = range,
            trend = trend,
            rings = rings,
            months = LifetimeRings.months(statsDays),
            shape = shape,
            allYears = LifetimeRings.yearly(allDays.mapNotNull { it.toStatsDay() }),
            hours = ActivityHours.buckets(samples),
            hoursAvailable = range.days <= MAX_SAMPLE_DAYS,
            topPlaces = ranking,
            hasAnyRecord = trend.activeDays > 0,
            hasAnyRecordInDb = allDays.isNotEmpty(),
            years = years,
            density = repository.densityOf(range),
            cityCount = repository.observeCityUnits().first().size,
        )
    }

    /**
     * 生成壁纸所需的轨迹。范围取当前选择，分段沿用地图的判据，
     * 再按点数上限抽稀——「全部」范围可能有几十万个点。
     */
    suspend fun wallpaperData(): com.hmilyld.daytrail.domain.WallpaperData? {
        val current = uiState.value
        val range = current.range ?: return null
        val trend = current.trend ?: return null
        val samples = repository.pointSamples(range.start, range.end).map { it.sample }
        return com.hmilyld.daytrail.domain.WallpaperData(
            segments =
                com.hmilyld.daytrail.domain.WallpaperSketch.thin(
                    com.hmilyld.daytrail.domain.TrackSegmenter
                        .segment(samples),
                ),
            totalMeters = trend.totalMeters,
            activeDays = trend.activeDays,
            firstDay = range.start,
            lastDay = range.end,
        )
    }

    private suspend fun loadSamples(range: StatsRange): List<DatedTrackPointSample> =
        if (range.days > MAX_SAMPLE_DAYS) {
            emptyList()
        } else {
            repository.pointSamples(range.start, range.end)
        }

    private data class Snapshot(
        val selection: OverviewRange,
        val today: DayKey,
        val days: List<DaySummary>,
    )

    private fun PlaceSummary.toPlaceRef(): PlaceRef =
        PlaceRef(
            id = place.id,
            label = place.label,
            suppressed = place.suppressed,
        )

    private companion object {
        const val TOP_PLACES = 5

        /**
         * 读原始点的天数上限。
         *
         * 400 天大约覆盖「一年 + 一个季度」，平衡档下是几万个点，读进来只为一件事
         * （24 小时分布）可以接受；再往上就是几十万行，页面打开要等好几秒。
         * 超过上限时整块隐藏——空图会被当成「这段时间没出门」。
         */
        const val MAX_SAMPLE_DAYS = 400
    }
}
