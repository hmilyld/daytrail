package com.hmilyld.daytrail.ui.screens.overview

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.DaySummary
import com.hmilyld.daytrail.domain.DensityView
import com.hmilyld.daytrail.domain.LifetimeDensity
import com.hmilyld.daytrail.domain.OverviewRange
import com.hmilyld.daytrail.domain.StatsDay
import com.hmilyld.daytrail.domain.StatsRange

// 总览与全屏地图页共用的取数逻辑。
//
// 两页看的是同一份数据、同一个范围，差别只在呈现方式。把这些小函数放一处，
// 避免「总览的 30 天」和「地图页的 30 天」在边界上有一点不一样。

/**
 * 用字符串比较筛日期。
 *
 * `yyyy-MM-dd` 的字典序与时间顺序一致（零填充、定长），所以不需要逐个解析成
 * `LocalDate`——十年 3650 行，每次范围切换都解析一遍纯属浪费。
 */
internal fun List<DaySummary>.inRange(range: StatsRange): List<DaySummary> =
    filter { it.dateKey >= range.start.value && it.dateKey <= range.end.value }

internal fun DaySummary.toStatsDay(): StatsDay? {
    val key = DayKeys.parse(dateKey) ?: return null
    return StatsDay(
        dateKey = key,
        distanceMeters = distanceMeters,
        pointCount = pointCount,
    )
}

/** 库里最早的一条记录。范围选「全部」时，区间的起点由它决定。 */
internal fun List<DaySummary>.earliestDay(): DayKey? =
    minByOrNull { it.dateKey }?.let { DayKeys.parse(it.dateKey) }

/**
 * 密度点云：先拿外接框决定格子多大，再按这个步长聚合。
 *
 * 两步都是 SQL 聚合，返回的只是几千行格子，不会把原始点拉进内存。
 */
internal suspend fun TrackRepository.densityOf(range: StatsRange): DensityView? {
    val bounds = pointBounds(range.start, range.end) ?: return null
    val plan = LifetimeDensity.plan(bounds)
    return LifetimeDensity.view(densityCells(range.start, range.end, plan), plan)
}

/** 范围在界面上的名字。总览标题旁与全屏地图页标题共用。 */
@Composable
internal fun overviewRangeLabel(selection: OverviewRange): String =
    when (selection) {
        is OverviewRange.Recent -> stringResource(R.string.overview_range_recent, selection.days)
        is OverviewRange.Year -> stringResource(R.string.overview_range_year, selection.year)
        is OverviewRange.Quarter ->
            stringResource(R.string.overview_range_quarter, selection.year, selection.quarter)
        OverviewRange.All -> stringResource(R.string.overview_range_all)
    }
