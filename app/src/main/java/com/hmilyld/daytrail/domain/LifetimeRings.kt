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
}
