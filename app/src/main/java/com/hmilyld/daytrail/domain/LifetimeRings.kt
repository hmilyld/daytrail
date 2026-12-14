package com.hmilyld.daytrail.domain

import java.time.LocalDate

/**
 * 年轮上的一根柱：一年里的某一天。
 *
 * 为什么不直接用 [com.hmilyld.daytrail.core.DayKey]：画环时只需要「这是第几天」，
 * 而 `dayOfYear` 天然处理闰年（2024 有 366 个位置，12 月 31 日不会错位到最后一天之外）。
 */
data class RingDay(
    /** 1..365 或 366。 */
    val dayOfYear: Int,
    val pointCount: Int,
    val distanceMeters: Double,
)

/**
 * 年轮的一圈：一年。
 *
 * [days] 只含**有记录**的日子。没有记录的日子不画柱，但位置仍然保留——
 * 位置由 `dayOfYear` 决定，不需要补零。
 */
data class RingYear(
    val year: Int,
    val days: List<RingDay>,
    val distanceMeters: Double,
    val activeDays: Int,
)

/**
 * 一年在年份条上的样子。与 [RingYear] 的区别：这里不带每一天的细节，
 * 只保留画柱子需要的三个数，十年也只有十行。
 */
data class YearTotal(
    val year: Int,
    val distanceMeters: Double,
    val activeDays: Int,
)

/** 年轮在数据量不足时的三种形态。 */
enum class RingShape {
    /** 一年一圈、一天一根。 */
    RINGS,

    /** 只有一年：环分 12 个月，柱是当月有记录的天数。 */
    MONTH_ARC,

    /** 不足 30 天：不画环，给一句说明。 */
    STARTER,
}

object RingShapes {
    /** 少于这么多天时不画环——26 天画在 365 个位置上，93% 的环是空的。 */
    const val STARTER_MAX_DAYS = 30

    fun choose(
        years: Int,
        activeDays: Int,
    ): RingShape =
        when {
            activeDays < STARTER_MAX_DAYS -> RingShape.STARTER
            years <= 1 -> RingShape.MONTH_ARC
            else -> RingShape.RINGS
        }
}

/**
 * 把每天的汇总折成「一年一圈」。
 *
 * 这是长版「档案图」的唯一数据来源：一圈一年，由外向内是从早到晚，
 * 每根柱代表那一天的点数。它只吃 `track_day` 的日汇总，不读原始点，
 * 所以十年数据也只有 3650 行，在手机上可以随时重算。
 *
 * **年份顺序固定为升序**：调用方按「外圈是最早的一年」绘制，
 * 不在这里倒序——否则「由外向内」的读法会随数据方向改变。
 */
object LifetimeRings {
    fun build(days: Iterable<StatsDay>): List<RingYear> {
        val grouped = LinkedHashMap<Int, MutableList<RingDay>>()
        for (day in days) {
            if (day.pointCount <= 0) continue
            val date = LocalDate.parse(day.dateKey.value)
            grouped.getOrPut(date.year) { mutableListOf() } +=
                RingDay(
                    dayOfYear = date.dayOfYear,
                    pointCount = day.pointCount,
                    distanceMeters = day.distanceMeters,
                )
        }

        return grouped.entries
            .sortedBy { it.key }
            .map { (year, ringDays) ->
                RingYear(
                    year = year,
                    days = ringDays.sortedBy { it.dayOfYear },
                    distanceMeters = ringDays.sumOf { it.distanceMeters },
                    activeDays = ringDays.size,
                )
            }
    }

    /** 年份条的数据：每年一行，升序。 */
    fun yearly(days: Iterable<StatsDay>): List<YearTotal> =
        build(days).map { ring ->
            YearTotal(
                year = ring.year,
                distanceMeters = ring.distanceMeters,
                activeDays = ring.activeDays,
            )
        }

    /**
     * 月度弧的数据：12 个月各自「有记录的天数」。
     *
     * 只有一年数据时，按月比按天诚实：一天一根柱时 365 个位置里只有几十根，
     * 按月时每个月的弧长都能对上「这个月出没过几次」。
     */
    fun months(days: Iterable<StatsDay>): List<Int> {
        val counts = IntArray(MONTHS)
        for (day in days) {
            if (day.pointCount <= 0) continue
            val month = LocalDate.parse(day.dateKey.value).monthValue - 1
            counts[month] += 1
        }
        return counts.toList()
    }

    private const val MONTHS = 12
}
