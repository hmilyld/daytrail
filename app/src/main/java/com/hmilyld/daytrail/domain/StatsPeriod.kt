package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import java.time.LocalDate

/** 趋势图的横轴粒度。90 天在手机上按周聚合，否则一根柱不到 4dp 宽。 */
enum class StatsBucket {
    DAY,
    WEEK,
}

/** 统计页的时间范围。日期按设备本地时区划分，与 `track_day` 一致。 */
enum class StatsPeriod(
    val days: Int,
    val bucket: StatsBucket,
) {
    LAST_7(7, StatsBucket.DAY),
    LAST_30(30, StatsBucket.DAY),
    LAST_90(90, StatsBucket.WEEK),
}

/** 一个闭区间，`start` 与 `end` 都包含在内。 */
data class StatsRange(
    val period: StatsPeriod,
    val start: DayKey,
    val end: DayKey,
)

object StatsRanges {
    /** 以 [end] 结尾、长度为 [StatsPeriod.days] 的区间。 */
    fun endingOn(
        end: DayKey,
        period: StatsPeriod,
    ): StatsRange {
        val endDate = LocalDate.parse(end.value)
        val startDate = endDate.minusDays((period.days - 1).toLong())
        return StatsRange(period = period, start = DayKey(startDate.toString()), end = end)
    }

    /**
     * 紧邻 [range] 之前的等长区间。
     *
     * 统计页的「比上一个 30 天多 18%」用它。右端是 `range.start` 的前一天，
     * 两个区间不重叠，也不需要额外处理边界。
     */
    fun previous(range: StatsRange): StatsRange {
        val endDate = LocalDate.parse(range.start.value).minusDays(1)
        val startDate = endDate.minusDays((range.period.days - 1).toLong())
        return StatsRange(
            period = range.period,
            start = DayKey(startDate.toString()),
            end = DayKey(endDate.toString()),
        )
    }

    /** 区间内的全部日期键，从 `start` 到 `end`，升序。 */
    fun days(range: StatsRange): List<DayKey> {
        val start = LocalDate.parse(range.start.value)
        return (0 until range.period.days).map { offset ->
            DayKey(start.plusDays(offset.toLong()).toString())
        }
    }
}
