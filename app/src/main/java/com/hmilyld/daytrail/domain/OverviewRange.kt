package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import java.time.LocalDate

/**
 * 总览页的时间范围。
 *
 * 年、季度、全部这类区间天数随日历变化，不能写进枚举常量；
 * 近 7/30/90 天也放在这里，是因为总览只有一个范围选择器——
 * 用户不该在两个控件里各选一次时间。
 */
sealed interface OverviewRange {
    /** 近 N 天，含今天。 */
    data class Recent(
        val days: Int,
    ) : OverviewRange

    data class Year(
        val year: Int,
    ) : OverviewRange

    /** 季度取 1..4。 */
    data class Quarter(
        val year: Int,
        val quarter: Int,
    ) : OverviewRange

    /** 从库里最早的一条记录到今天。 */
    data object All : OverviewRange
}

object OverviewRanges {
    /**
     * 把选择折算成闭区间。
     *
     * 绝对区间的右端一律夹到今天：选了「今年」时不该查询未来的日期——
     * `track_day` 里没有未来行，多查一段只会让横轴出现一排不可能的柱子。
     * 未来年份同理，退化成「今天一天」，界面也不该给出这种选项（见 [years]）。
     */
    fun resolve(
        selection: OverviewRange,
        today: DayKey,
        earliest: DayKey?,
    ): StatsRange {
        val todayDate = LocalDate.parse(today.value)
        return when (selection) {
            is OverviewRange.Recent -> StatsRanges.endingOn(today, selection.days)

            is OverviewRange.Year -> {
                val start = LocalDate.of(selection.year, 1, 1)
                val end = LocalDate.of(selection.year, 12, 31)
                coveringClamped(start, end, todayDate)
            }

            is OverviewRange.Quarter -> {
                val firstMonth = (selection.quarter - 1) * 3 + 1
                val start = LocalDate.of(selection.year, firstMonth, 1)
                val end = start.plusMonths(3).minusDays(1)
                coveringClamped(start, end, todayDate)
            }

            OverviewRange.All -> {
                val start = earliest?.let { LocalDate.parse(it.value) } ?: todayDate
                coveringClamped(start, todayDate, todayDate)
            }
        }
    }

    /**
     * 可选年份，最新在前，**不含未来年份**。
     *
     * 一条记录都没有时返回今年：范围选择器不能是空的，否则页面会没有标题右侧的控件。
     */
    fun years(
        today: DayKey,
        earliest: DayKey?,
    ): List<Int> {
        val current = LocalDate.parse(today.value).year
        val first =
            earliest?.let { LocalDate.parse(it.value).year }?.coerceAtMost(current) ?: current
        return (current downTo first).toList()
    }

    private fun coveringClamped(
        start: LocalDate,
        end: LocalDate,
        today: LocalDate,
    ): StatsRange {
        val clampedEnd = if (end.isAfter(today)) today else end
        val clampedStart = if (start.isAfter(clampedEnd)) clampedEnd else start
        return StatsRanges.covering(
            DayKey(clampedStart.toString()),
            DayKey(clampedEnd.toString()),
        )
    }
}

/**
 * 范围与导航参数之间的编码。
 *
 * domain 里没有任何 `@Serializable`，而「按当前范围打开全屏地图页」需要把范围
 * 塞进 NavKey。用一条短字符串承载，比给整个 sealed 层级加序列化注解干净。
 */
object OverviewRangeCodec {
    private const val ALL = "all"
    private const val RECENT_PREFIX = "recent:"
    private const val QUARTER_SEPARATOR = "-q"
    private const val MIN_YEAR = 1970
    private const val MAX_YEAR = 2200

    fun encode(selection: OverviewRange): String =
        when (selection) {
            OverviewRange.All -> ALL
            is OverviewRange.Recent -> "$RECENT_PREFIX${selection.days}"
            is OverviewRange.Year -> selection.year.toString()
            is OverviewRange.Quarter -> "${selection.year}$QUARTER_SEPARATOR${selection.quarter}"
        }

    /** 解析失败一律退到「全部」：宁可少一次筛选，也不要因为一个坏参数崩掉页面。 */
    fun decode(text: String): OverviewRange {
        val normalized = text.trim().lowercase()
        if (normalized == ALL) return OverviewRange.All

        if (normalized.startsWith(RECENT_PREFIX)) {
            val days = normalized.removePrefix(RECENT_PREFIX).toIntOrNull()
            return if (days != null && days > 0) OverviewRange.Recent(days) else OverviewRange.All
        }

        val quarterIndex = normalized.indexOf(QUARTER_SEPARATOR)
        if (quarterIndex > 0) {
            val year = normalized.substring(0, quarterIndex).toIntOrNull()
            val quarter =
                normalized.substring(quarterIndex + QUARTER_SEPARATOR.length).toIntOrNull()
            if (year != null && quarter != null && quarter in 1..4) {
                return OverviewRange.Quarter(year, quarter)
            }
        }

        val year = normalized.toIntOrNull()
        if (year != null && year in MIN_YEAR..MAX_YEAR) return OverviewRange.Year(year)
        return OverviewRange.All
    }
}
