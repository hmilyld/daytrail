package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.distanceMeters

/**
 * 相邻两点之间的一段，以及它在统计口径里算不算距离 / 移动时间。
 *
 * 抽成独立类型是为了让日汇总（[DayAggregator]）和出行时段（[ActivityHours]）
 * 共用同一套阈值。两处各写一份的话，改了间隔或速度阈值之后，
 * 统计页的移动时长就会和日汇总加总对不上。
 */
data class TrackSegment(
    val startMs: Long,
    val elapsedMs: Long,
    val distanceMeters: Double,
    /** 位移明显超过定位误差，可以计入里程。 */
    val countsAsDistance: Boolean,
    /** 间隔在合理范围内，可以参与移动 / 停留时长统计。 */
    val countsAsTime: Boolean,
    /** 速度达到移动阈值。前提是 [countsAsTime] 为 true。 */
    val countsAsMoving: Boolean,
)

/**
 * 把一串按时间升序排列的采样点切成相邻段。
 *
 * 三条规则都来自日汇总：
 * - 位移必须超过「15 米或 2 倍精度」才计入里程，否则静止时的抖动也会累加；
 * - 间隔超过 10 分钟视为数据缺失，不计入任何时长，但里程照常累加；
 * - 速度低于 0.5 m/s 算静止。
 *
 * 注意：这里只处理同一天的点。跨天的一段必须由调用方先按天切开，
 * 否则跨午夜的那几秒会被算成一次移动。
 */
object TrackSegments {
    /** 相邻两点时间差超过该值，视为数据缺失，不计入时长。 */
    private const val GAP_THRESHOLD_MS = 10 * 60_000L

    /** 速度低于该值视为静止（约 1.8 km/h）。 */
    private const val STILL_SPEED_MPS = 0.5

    /**
     * 计算里程时的最小可信位移（米）。
     *
     * 即使两个点都标称 5 米精度，5 米以内的抖动也不该累加，
     * 否则静止一分钟就能凭空多出几十米。
     */
    private const val MIN_DISTANCE_ACCURACY_METERS = 15f

    fun of(points: List<TrackPointSample>): List<TrackSegment> {
        if (points.size < 2) return emptyList()

        val segments = ArrayList<TrackSegment>(points.size - 1)
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            val elapsed = current.timestampMs - previous.timestampMs
            val distance = distanceMeters(previous.point, current.point)
            val accuracy = maxOf(previous.accuracyMeters, current.accuracyMeters)
            val threshold = maxOf(MIN_DISTANCE_ACCURACY_METERS, 2f * accuracy).toDouble()
            val countsAsTime = elapsed > 0 && elapsed <= GAP_THRESHOLD_MS
            val speed = if (elapsed > 0) distance / (elapsed / 1000.0) else 0.0

            segments +=
                TrackSegment(
                    startMs = previous.timestampMs,
                    elapsedMs = elapsed,
                    distanceMeters = distance,
                    countsAsDistance = distance > threshold,
                    countsAsTime = countsAsTime,
                    countsAsMoving = countsAsTime && speed >= STILL_SPEED_MPS,
                )
        }
        return segments
    }
}
