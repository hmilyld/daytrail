package com.hmilyld.daytrail.ui.screens.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.data.db.entity.TrackDayEntity
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.ui.screens.trip.TripsUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

/** 历史页的一天。 */
data class DayCard(
    val dateKey: String,
    /** 日号，列表左侧的大数字。 */
    val dayOfMonth: Int,
    /** `周二`。 */
    val weekday: String,
    val distanceKm: Double,
)

/** 历史页状态。 */
@Immutable
data class HistoryUiState(
    val year: Int = 0,
    val month: Int = 0,
    /** 当月每天的里程，索引 0 对应 1 号。 */
    val monthlyKm: List<Double> = emptyList(),
    /** 当月有记录的日卡片，按日期倒序。 */
    val days: List<DayCard> = emptyList(),
    /** 是否还能往后翻。已经是当月时不能再往后。 */
    val canGoNext: Boolean = false,
    /** 当月总里程，展示用。 */
    val monthTotalKm: Double = 0.0,
    /** 有记录的天数。 */
    val activeDays: Int = 0,
    /** 有记录时的日均里程，`25.6`。没有记录时为空串。 */
    val averageKm: String = "",
    /** 月份数据是否还在加载。初始为 true，避免先闪一帧「本月没有记录」。 */
    val loading: Boolean = false,
)

/**
 * 历史页 ViewModel。
 *
 * 支持按月翻阅：早期版本把年月写成 `val`，月历永远停在当月，
 * 用满一个月之后旧数据只能在列表里翻，月历热力完全失效。
 *
 * 数据按「当前选中月」的日期区间查询，不扫全表；
 * 月历热力与日卡片都从同一份查询结果派生，两者永远一致。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    /**
     * 用户手动翻到的月份。`null` = 跟着当月走，跨月后自动前进。
     *
     * 早期版本是 `val currentMonth = YearMonth.now()`：ViewModel 活过月底时月历会停在
     * 旧月份，`canGoNext` 甚至会把用户挡在真正的当月之外。和今日页的日期键是同一个
     * 错误（见 `TodayViewModel` / AGENTS.md 4.56）。
     */
    private val pickedMonth = MutableStateFlow<YearMonth?>(null)

    /**
     * 最近几次行程，供历史页顶部的「行程」卡片。
     *
     * 行程是全时段派生的，不跟着月份翻页；放在单独的流里，
     * 避免翻月时重算、也避免把整段行程塞进月历状态。
     */
    val recentTrips: StateFlow<TripsUiState> =
        repository
            .observeTrips()
            .map { TripsUiState(trips = it.take(RECENT_TRIPS), loading = false) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = TripsUiState(),
            )

    /** 当前展示的月份：用户手动翻过就用他的，否则用墙钟的当月。 */
    private fun shownMonth(): YearMonth = pickedMonth.value ?: YearMonth.now()

    val uiState: StateFlow<HistoryUiState> =
        combine(
            DayKeys.todayChanges().map(DayKeys::monthOf),
            pickedMonth,
        ) { now, picked -> picked ?: now }
            .distinctUntilChanged()
            .flatMapLatest { month ->
                val from = DayKey("%04d-%02d-01".format(month.year, month.monthValue))
                val to =
                    DayKey(
                        "%04d-%02d-%02d".format(
                            month.year,
                            month.monthValue,
                            month.lengthOfMonth(),
                        ),
                    )
                repository.observeRange(from, to).map { rows -> buildState(rows, month) }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue =
                    HistoryUiState(
                        year = YearMonth.now().year,
                        month = YearMonth.now().monthValue,
                        canGoNext = false,
                        loading = true,
                    ),
            )

    fun previousMonth() {
        pickedMonth.value = shownMonth().minusMonths(1)
    }

    fun nextMonth() {
        val now = YearMonth.now()
        val next = shownMonth().plusMonths(1)
        // 不允许翻到未来
        if (next > now) return
        // 翻回当月就重新跟随墙钟，跨月后不用手动再翻一次
        pickedMonth.value = if (next == now) null else next
    }

    private fun buildState(
        rows: List<TrackDayEntity>,
        month: YearMonth,
    ): HistoryUiState {
        val byKey = rows.associateBy { it.dateKey }
        val monthKeyList = DayKeys.daysInMonth(month.year, month.monthValue)

        val monthlyKm =
            monthKeyList.map { key -> (byKey[key.value]?.distanceMeters ?: 0.0) / 1000.0 }

        val days =
            rows
                .filter { it.pointCount > 0 }
                .sortedByDescending { it.dateKey }
                .map { row ->
                    val date = runCatching { LocalDate.parse(row.dateKey) }.getOrNull()
                    DayCard(
                        dateKey = row.dateKey,
                        dayOfMonth = date?.dayOfMonth ?: 0,
                        weekday = date?.let(DateLabels::weekday).orEmpty(),
                        distanceKm = row.distanceMeters / 1000.0,
                    )
                }

        val totalKm = monthlyKm.sum()
        val activeDays = monthlyKm.count { it > 0.0 }

        return HistoryUiState(
            year = month.year,
            month = month.monthValue,
            monthlyKm = monthlyKm,
            days = days,
            canGoNext = month < YearMonth.now(),
            monthTotalKm = totalKm,
            activeDays = activeDays,
            averageKm =
                if (activeDays > 0) {
                    DistanceFormat.kilometers(totalKm * 1000.0 / activeDays)
                } else {
                    ""
                },
        )
    }

    private companion object {
        /** 历史页顶部只展示最近几次，全部行程在「行程」页。 */
        const val RECENT_TRIPS = 3
    }
}
