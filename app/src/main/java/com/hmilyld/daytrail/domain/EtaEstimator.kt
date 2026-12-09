package com.hmilyld.daytrail.domain

import kotlin.math.ceil

/**
 * 预计到达时间的估算。
 *
 * 只说「约」，因为这里没有任何路况数据：用当天已经走出来的平均速度，
 * 除以直线距离，是最诚实的近似。三个边界必须处理：
 * - 已经很近（≤ 200 米）时不说分钟，界面显示「马上到」，避免「约 1 分钟」
 * - 超过 100 公里不报分钟：跨城通勤的数字没有参考价值，不如不说
 * - 没有任何历史速度时退回城市驾车 30 km/h
 */
object EtaEstimator {
    /** 距离近到这个值就不再报分钟。 */
    const val NEAR_METERS = 200.0

    /** 超过这个距离不报分钟。 */
    const val FAR_METERS = 100_000.0

    /** 没有任何历史速度时的兜底：城市驾车 30 km/h。 */
    const val FALLBACK_SPEED_MPS = 8.3

    /**
     * 速度夹取区间。
     *
     * 下限留到 3.6 km/h 而不是驾车速度：步行回家时把速度抬到 30 km/h，
     * 会得出一个明显偏短的分钟数，比不报还糟。
     */
    private const val MIN_SPEED_MPS = 1.0
    private const val MAX_SPEED_MPS = 16.7

    /** 用兜底速度估算。 */
    fun minutes(distanceMeters: Double): Int? = minutes(distanceMeters, FALLBACK_SPEED_MPS)

    /** 返回 null 表示「不给分钟数」。0 表示「马上到」。 */
    fun minutes(
        distanceMeters: Double,
        speedMps: Double,
    ): Int? {
        if (!distanceMeters.isFinite() || distanceMeters < 0.0) return null
        if (distanceMeters <= NEAR_METERS) return 0
        if (distanceMeters > FAR_METERS) return null

        val speed =
            if (speedMps.isFinite() && speedMps > 0.0) {
                speedMps.coerceIn(MIN_SPEED_MPS, MAX_SPEED_MPS)
            } else {
                FALLBACK_SPEED_MPS
            }
        return ceil(distanceMeters / speed / 60.0).toInt().coerceAtLeast(1)
    }

    /**
     * 当天移动段里的平均速度（米/秒）。
     *
     * 用 `track_day` 的里程与移动时长，不扫原始点：这两个值本来就已经算好了，
     * 而且包含停留的时间不会把速度拉低。
     */
    fun averageSpeed(
        distanceMeters: Double,
        movingMillis: Long,
    ): Double? {
        if (distanceMeters <= 0.0 || movingMillis <= 0L) return null
        return distanceMeters / (movingMillis / 1000.0)
    }
}
