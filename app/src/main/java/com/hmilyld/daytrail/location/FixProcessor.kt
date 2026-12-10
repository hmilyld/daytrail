package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import com.hmilyld.daytrail.domain.PlaceResolver

/**
 * 一个定位结果的编排（纯逻辑，可单测）。
 *
 * 从 `RecordingService.onFix` 抽出来，因为这里有两段**顺序敏感**的约束，
 * 放在 Service 里就只能靠真机验收：
 * 1. **先用上一个被接受的点更新节奏，再写缓冲**——顺序反过来等于拿新点和自己比，速度恒为 0；
 * 2. **被过滤器丢掉的点不参与节奏判定**——一次 GPS 跳变（`TELEPORT`）会让「平均速度」
 *    变成几百 km/h，当场把采样切到驾车档，并持续整个降档窗口（5 分钟高频定位）。
 *
 * 第 2 条以前是漏的：无论 `TrackRecorder.offer` 是否接受，都会拿原始点去算速度。
 * 这条约束本来就写在 [SamplingTempo.observe] 的文档里（「被过滤器丢掉的点不参与判定」），
 * 实现却没守住。
 */
class FixProcessor(
    private val recorder: TrackRecorder,
    private val tempo: SamplingTempo,
    /** 已知地点（家 / 公司）。由 Service 后台订阅地点表刷新，这里只读。 */
    private val knownPlaces: () -> List<GeoPoint> = { emptyList() },
) {
    /**
     * 处理结果。`null` 表示这个定位结果根本没被采纳（错误码非 0），调用方直接忽略。
     *
     * [speedMps] 与 [insideKnownPlace] 只用于诊断日志：档位切换是用户最容易提问的现象
     * （「为什么今天点这么少」），日志里必须有速度与地点判定。
     */
    data class Outcome(
        val accepted: Boolean,
        /** 已转成 GCJ-02。地图圆点与「是否在已知地点内」都用它。 */
        val point: GeoPoint,
        val previousTier: TempoTier,
        val tier: TempoTier,
        val speedMps: Double,
        val insideKnownPlace: Boolean,
    ) {
        val tierChanged: Boolean get() = previousTier != tier
    }

    suspend fun onFix(fix: LocationFix): Outcome? {
        if (fix.errorCode != 0) return null

        val point = fix.toGcj02()
        val previous = recorder.lastAccepted?.let { TempoSample(it.timestampMs, it.point) }
        val insideKnownPlace =
            knownPlaces().any { place ->
                distanceMeters(place, point) <= PlaceResolver.MATCH_RADIUS_METERS
            }

        val accepted = recorder.offer(fix)
        val previousTier = tempo.tier
        if (accepted) {
            tempo.observe(
                previous = previous,
                sample = TempoSample(fix.timestampMs, point),
                insideKnownPlace = insideKnownPlace,
            )
        }

        return Outcome(
            accepted = accepted,
            point = point,
            previousTier = previousTier,
            tier = tempo.tier,
            speedMps = averageSpeedMps(previous, fix.timestampMs, point),
            insideKnownPlace = insideKnownPlace,
        )
    }

    private fun averageSpeedMps(
        previous: TempoSample?,
        timestampMs: Long,
        point: GeoPoint,
    ): Double {
        if (previous == null) return 0.0
        val seconds = ((timestampMs - previous.timestampMs) / 1000.0).coerceAtLeast(1.0)
        return distanceMeters(previous.point, point) / seconds
    }
}
