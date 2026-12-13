package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * 一天的统计输入。
 *
 * 刻意不直接依赖 Room 实体：统计逻辑是纯函数，单测里不需要 Android 运行时。
 */
data class StatsDay(
    val dateKey: DayKey,
    val distanceMeters: Double,
    val pointCount: Int,
)

/** 趋势图上的一根柱。按周聚合时 [start] / [end] 是这一周的窗口。 */
data class TrendPoint(
    val start: DayKey,
    val end: DayKey,
    val distanceMeters: Double,
    val hasRecord: Boolean,
)

/** 统计页顶部的汇总。 */
data class TrendSummary(
    val points: List<TrendPoint>,
    val totalMeters: Double,
    /** 有记录的天数，不是柱数：90 天按周聚合后仍然是 30 多天。 */
    val activeDays: Int,
    val averageMeters: Double,
    val peak: TrendPoint?,
    val previousTotalMeters: Double,
    /** 上期有轨迹的天数。用来区分「无轨迹」和「有轨迹但没有里程」。 */
    val previousActiveDays: Int,
    /** 与上一个同长度区间的差异百分比；上期无轨迹时为 null。 */
    val comparisonPercent: Int?,
)

/**
 * 里程趋势与总览。
 *
 * 无轨迹的日子必须补成 0 并标成 `hasRecord = false`，不能直接跳过：
 * 跳过会让两次记录之间凭空连成一条趋势，看起来像那几天也在走。
 */
object StatsTrend {
    fun build(
        range: StatsRange,
        days: List<StatsDay>,
        previous: List<StatsDay>,
    ): TrendSummary {
        val byKey = days.associateBy { it.dateKey }
        val points =
            when (range.period.bucket) {
                StatsBucket.DAY ->
                    StatsRanges.days(range).map { key ->
                        val day = byKey[key]
                        TrendPoint(
                            start = key,
                            end = key,
                            distanceMeters = day?.distanceMeters ?: 0.0,
                            hasRecord = (day?.pointCount ?: 0) > 0,
                        )
                    }

                StatsBucket.WEEK -> weekly(StatsRanges.days(range), byKey)
            }

        val total = points.sumOf { it.distanceMeters }
        val activeDays = StatsRanges.days(range).count { (byKey[it]?.pointCount ?: 0) > 0 }
        val previousTotal = previous.sumOf { it.distanceMeters }
        val previousActiveDays = previous.count { it.pointCount > 0 }

        return TrendSummary(
            points = points,
            totalMeters = total,
            activeDays = activeDays,
            averageMeters = if (activeDays > 0) total / activeDays else 0.0,
            peak = points.filter { it.distanceMeters > 0.0 }.maxByOrNull { it.distanceMeters },
            previousTotalMeters = previousTotal,
            previousActiveDays = previousActiveDays,
            comparisonPercent =
                if (previousTotal > 0.0) {
                    ((total - previousTotal) / previousTotal * 100.0).roundToInt()
                } else {
                    null
                },
        )
    }

    /**
     * 按自然周（周一为起点）聚合。
     *
     * 区间首尾可能是不完整的一周：第一根柱从区间第一天开始，
     * 最后一根柱到区间最后一天为止。柱的标签用区间内的第一天，
     * 而不是它前面那个周一——否则会出现一个不在查询范围内的日期。
     */
    internal fun weekly(
        days: List<DayKey>,
        byKey: Map<DayKey, StatsDay>,
    ): List<TrendPoint> {
        val groups = LinkedHashMap<LocalDate, MutableList<DayKey>>()
        days.forEach { key ->
            val date = LocalDate.parse(key.value)
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            groups.getOrPut(monday) { mutableListOf() }.add(key)
        }

        return groups.values.map { keys ->
            val start = keys.first()
            val end = keys.last()
            TrendPoint(
                start = start,
                end = end,
                distanceMeters = keys.sumOf { byKey[it]?.distanceMeters ?: 0.0 },
                hasRecord = keys.any { (byKey[it]?.pointCount ?: 0) > 0 },
            )
        }
    }
}
