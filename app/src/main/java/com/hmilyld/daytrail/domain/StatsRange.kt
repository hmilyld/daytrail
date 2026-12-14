package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 趋势图的横轴粒度。
 *
 * 一天一根柱只在「近一个月」里可读：90 天按天画，每根柱不到 4dp 宽；
 * 一年按天画就是 365 根，手机上只剩一片灰。
 */
enum class StatsBucket {
    DAY,
    WEEK,
    MONTH,
    YEAR,
}

/**
 * 一个闭区间，[start] 与 [end] 都包含在内。
 *
 * 为什么带 [days] 而不是带枚举：[days] 是区间的真实长度（闰年 366、季度 92），
 * `previous()` 与 `days()` 都靠它，用枚举就表达不了「2024 年」。
 */
data class StatsRange(
    val start: DayKey,
    val end: DayKey,
    val days: Int,
    val bucket: StatsBucket,
)

object StatsRanges {
    /**
     * 横轴粒度按「柱子的数量」选，而不是按天数硬编码。
     *
     * 目标区间是 12–60 根柱：少于 12 根信息太粗，多于 60 根在 360dp 宽度上
     * 每根不到 5dp，标签也放不下。于是：
     * 7/30 天 → 天；一年以内 → 周；五年以内 → 月；更久 → 年。
     */
    fun bucketFor(days: Int): StatsBucket =
        when {
            days <= DAY_SPAN_MAX -> StatsBucket.DAY
            days <= WEEK_SPAN_MAX -> StatsBucket.WEEK
            days <= MONTH_SPAN_MAX -> StatsBucket.MONTH
            else -> StatsBucket.YEAR
        }

    private const val DAY_SPAN_MAX = 31
    private const val WEEK_SPAN_MAX = 366
    private const val MONTH_SPAN_MAX = 1_800

    /** 以 [end] 结尾、长度为 [days] 天的区间。 */
    fun endingOn(
        end: DayKey,
        days: Int,
    ): StatsRange {
        val endDate = LocalDate.parse(end.value)
        val startDate = endDate.minusDays((days - 1).toLong())
        return covering(DayKey(startDate.toString()), end)
    }

    /** 覆盖 `[start, end]` 的区间，粒度按长度自动选择。 */
    fun covering(
        start: DayKey,
        end: DayKey,
    ): StatsRange {
        val startDate = LocalDate.parse(start.value)
        val endDate = LocalDate.parse(end.value)
        val days = (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt().coerceAtLeast(1)
        return StatsRange(
            start = start,
            end = end,
            days = days,
            bucket = bucketFor(days),
        )
    }

    /**
     * 紧邻 [range] 之前的等长区间。
     *
     * 用来算「比上一个 30 天多 18%」。右端是 `range.start` 的前一天，
     * 两个区间不重叠，也不需要额外处理边界。
     */
    fun previous(range: StatsRange): StatsRange {
        val endDate = LocalDate.parse(range.start.value).minusDays(1)
        val startDate = endDate.minusDays((range.days - 1).toLong())
        return StatsRange(
            start = DayKey(startDate.toString()),
            end = DayKey(endDate.toString()),
            days = range.days,
            bucket = range.bucket,
        )
    }

    /** 区间内的全部日期键，从 `start` 到 `end`，升序。 */
    fun days(range: StatsRange): List<DayKey> {
        val start = LocalDate.parse(range.start.value)
        return (0 until range.days).map { offset ->
            DayKey(start.plusDays(offset.toLong()).toString())
        }
    }
}
