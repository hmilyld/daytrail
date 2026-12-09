package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 行程判定里的一段停留。 */
data class TripStay(
    val dayKey: DayKey,
    val startMs: Long,
    val endMs: Long,
    val point: GeoPoint,
    val label: String?,
    /** 关联的地点；工作地会用它在出发判定里排除。 */
    val placeId: Long? = null,
)

/** 行程判定里的一天。 */
data class TripDay(
    val dateKey: DayKey,
    val distanceMeters: Double,
    val pointCount: Int,
    val stays: List<TripStay>,
)

/**
 * 一次行程的摘要。
 *
 * 行程是**派生数据**：由日汇总与停留实时归并，不落库。稳定标识是 [startDay]，
 * 行程详情按这个起始日重新加载当天/整段数据。
 */
data class TripSummary(
    val startDay: DayKey,
    val endDay: DayKey,
    /** 城市/地点序列，已去掉连续重复；第一项通常是常驻地。 */
    val route: List<String>,
    /** 日期跨度（含首尾），不是「有停留的天数」。 */
    val dayCount: Int,
    val stayCount: Int,
    val distanceMeters: Double,
)

/**
 * 行程归并（纯逻辑，可单测）。
 *
 * 规则：
 * 1. 以「常驻地」为基准。常驻地优先取用户标成「家」的地点，没有就取访问天数最多的地点。
 * 2. 一天里存在一段**离常驻地超过 30 km、且落在另一个城市**的停留，才算「在外」。
 *    只按距离判断会把同城 40 km 的通勤日误判成出差；城市判断复用 [CityLookup]
 *    的 50 km 最近中心点。标成「公司」的地点（[excludedPlaceIds]）不参与判断，
 *    否则跨城通勤会每天开一次「上海 → 苏州」。
 * 3. 连续「在外」的日子归成一次行程；相邻两天的停留间隔超过 12 小时就断开。
 *    中间有一天没有停留（例如只在路上、没有 8 分钟以上的停靠）也会断开——
 *    停留是当前版本判断「到了哪」的唯一可靠信号。
 *
 * 行程标题的城市序列从每天**离常驻地最远的那段停留**取：优先城市名，其次地点名。
 */
object TripPlanner {
    /** 离开常驻地超过该距离才可能算行程。 */
    const val AWAY_RADIUS_METERS = 30_000.0

    /** 相邻两天停留之间的最大间隔。超过就视为两次行程。 */
    const val MAX_GAP_MS = 12 * 60 * 60 * 1000L

    fun build(
        days: List<TripDay>,
        base: GeoPoint?,
        baseName: String? = null,
        /** 工作地等不应触发行程的地点。 */
        excludedPlaceIds: Set<Long> = emptySet(),
    ): List<TripSummary> {
        if (base == null) return emptyList()

        val baseCity = CityLookup.nearest(base)
        val startName = baseName?.takeIf { it.isNotBlank() } ?: baseCity
        val summaries = mutableListOf<TripSummary>()
        var current: TripBuilder? = null

        days.sortedBy { it.dateKey.value }.forEach { day ->
            val stays = day.stays.sortedBy { it.startMs }
            val farthest =
                stays
                    .map { stay -> stay to distanceMeters(stay.point, base) }
                    .filter { (stay, distance) ->
                        val excluded = stay.placeId?.let { it in excludedPlaceIds } ?: false
                        !excluded &&
                            distance > AWAY_RADIUS_METERS &&
                            (baseCity == null || CityLookup.nearest(stay.point) != baseCity)
                    }.maxByOrNull { (_, distance) -> distance }
                    ?.first

            if (farthest == null) {
                current?.let { summaries += it.build(startName) }
                current = null
                return@forEach
            }

            val previous = current
            if (previous != null && stays.first().startMs - previous.lastEndMs > MAX_GAP_MS) {
                summaries += previous.build(startName)
                current = null
            }

            val trip = current ?: TripBuilder(day.dateKey).also { current = it }
            trip.add(day, stays, farthest)
        }

        current?.let { summaries += it.build(startName) }
        return summaries.sortedByDescending { it.startDay.value }
    }

    private class TripBuilder(
        private val startDay: DayKey,
    ) {
        private var endDay: DayKey = startDay
        private var distanceMeters = 0.0
        private var stayCount = 0
        var lastEndMs: Long = 0L
        private val names = mutableListOf<String>()

        fun add(
            day: TripDay,
            stays: List<TripStay>,
            farthest: TripStay,
        ) {
            endDay = day.dateKey
            distanceMeters += day.distanceMeters
            stayCount += stays.size
            lastEndMs = stays.maxOf { it.endMs }

            val name =
                CityLookup.nearest(farthest.point)
                    ?: farthest.label?.takeIf { it.isNotBlank() }
            if (name != null && names.lastOrNull() != name) {
                names += name
            }
        }

        fun build(startName: String?): TripSummary {
            val route = mutableListOf<String>()
            if (startName != null) route += startName
            names.forEach { name ->
                if (route.lastOrNull() != name) route += name
            }
            val start = LocalDate.parse(startDay.value)
            val end = LocalDate.parse(endDay.value)
            return TripSummary(
                startDay = startDay,
                endDay = endDay,
                route = route,
                dayCount = (ChronoUnit.DAYS.between(start, end) + 1).toInt(),
                stayCount = stayCount,
                distanceMeters = distanceMeters,
            )
        }
    }
}
