package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint

/** 一个带时间戳的轨迹点，供日汇总与断点检测使用。 */
data class TrackPointSample(
    val timestampMs: Long,
    val point: GeoPoint,
    /**
     * 定位精度（米）。用于判断位移是否可信。
     *
     * 默认 0 表示「未提供」：视为精确点，不做噪声过滤，
     * 这样既有测试与调用方不需要改。
     */
    val accuracyMeters: Float = 0f,
)

/** 一天的统计结果。 */
data class DayStats(
    val distanceMeters: Double,
    val movingMillis: Long,
    val stoppedMillis: Long,
    val pointCount: Int,
    val startedAt: Long?,
    val endedAt: Long?,
)

/**
 * 日汇总（纯逻辑，可单测）。
 *
 * 里程用 haversine 逐点累加，不用高德 SDK 的算路距离：
 * 后者会联网，且给的是路网距离而不是实际轨迹距离。
 *
 * 相邻段的分类（精度阈值、10 分钟间隔、0.5 m/s 速度）统一放在
 * [TrackSegments]，统计页的时段分布读的是同一份结果，两处不会漂移。
 */
object DayAggregator {
    fun aggregate(points: List<TrackPointSample>): DayStats {
        if (points.isEmpty()) {
            return DayStats(
                distanceMeters = 0.0,
                movingMillis = 0L,
                stoppedMillis = 0L,
                pointCount = 0,
                startedAt = null,
                endedAt = null,
            )
        }

        if (points.size == 1) {
            return DayStats(
                distanceMeters = 0.0,
                movingMillis = 0L,
                stoppedMillis = 0L,
                pointCount = 1,
                startedAt = points.first().timestampMs,
                endedAt = points.first().timestampMs,
            )
        }

        var distance = 0.0
        var movingMs = 0L
        var stoppedMs = 0L

        TrackSegments.of(points).forEach { segment ->
            if (segment.countsAsDistance) {
                distance += segment.distanceMeters
            }
            // 长间隔无法判断移动还是静止，计入任一边都会失真；
            // 里程仍然累加，因为确实移动了。
            if (!segment.countsAsTime) return@forEach

            if (segment.countsAsMoving) {
                movingMs += segment.elapsedMs
            } else {
                stoppedMs += segment.elapsedMs
            }
        }

        return DayStats(
            distanceMeters = distance,
            movingMillis = movingMs,
            stoppedMillis = stoppedMs,
            pointCount = points.size,
            startedAt = points.first().timestampMs,
            endedAt = points.last().timestampMs,
        )
    }
}
