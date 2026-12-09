package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import java.time.Instant
import java.time.ZoneId

/** 一个小时内处于移动中的毫秒数。 */
data class HourBucket(
    val hour: Int,
    val movingMillis: Long,
)

/**
 * 带「记录时日期键」的采样点。
 *
 * 统计页不能用当前时区重新推算日期：跨时区查看时，它会和 `track_day`、
 * 单日详情的日边界不一致。这里保留采样时写入的 `day_key`，分组和日汇总完全同源。
 */
data class DatedTrackPointSample(
    val dayKey: DayKey,
    val sample: TrackPointSample,
)

/**
 * 出行时段分布：一天里什么时候真的在路上。
 *
 * 只统计移动段，不统计点数：
 * - 点数会把「在公司坐着」也算成出行，因为静止时也在采样；
 * - 移动时长与日汇总里的 `movingMillis` 用的是同一套阈值（[TrackSegments]），
 *   两处加起来对得上，用户不会看到「统计页说 3 小时、日汇总只有 2 小时」。
 *
 * **按 [DatedTrackPointSample.dayKey] 分组**：调用方必须传 `track_point` 里
 * 记录时写入的 `day_key`，不要用当前时区重新推算。小时按 [zone]（当前时区）
 * 显示，但日边界仍然是记录时的日边界。同一组内的点必须按时间升序
 * （DAO 的 `ORDER BY ts ASC` 保证）。
 *
 * 跨午夜的一段不算：两个点属于不同的 `day_key` 时会被分到两组，
 * 各自不足一条移动记录，和日汇总的口径一致。
 */
object ActivityHours {
    private const val HOURS = 24

    fun buckets(
        samples: List<DatedTrackPointSample>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<HourBucket> {
        val moving = LongArray(HOURS)
        samples.groupBy { it.dayKey }.values.forEach { daySamples ->
            for (segment in TrackSegments.of(daySamples.map { it.sample })) {
                if (!segment.countsAsMoving) continue
                val hour = Instant.ofEpochMilli(segment.startMs).atZone(zone).hour
                if (hour in 0 until HOURS) {
                    moving[hour] += segment.elapsedMs
                }
            }
        }
        return List(HOURS) { hour -> HourBucket(hour = hour, movingMillis = moving[hour]) }
    }
}
