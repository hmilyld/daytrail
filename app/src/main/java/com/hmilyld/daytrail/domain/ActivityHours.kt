package com.hmilyld.daytrail.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 一个小时内处于移动中的毫秒数。 */
data class HourBucket(
    val hour: Int,
    val movingMillis: Long,
)

/**
 * 出行时段分布：一天里什么时候真的在路上。
 *
 * 只统计移动段，不统计点数：
 * - 点数会把「在公司坐着」也算成出行，因为静止时也在采样；
 * - 移动时长与日汇总里的 `movingMillis` 用的是同一套阈值（[TrackSegments]），
 *   两处加起来对得上，用户不会看到「统计页说 3 小时、日汇总只有 2 小时」。
 *
 * 跨午夜的一段不算：调用方按天切开，23:58 → 00:02 会被拆成两段，
 * 每段都不足一条移动记录，和日汇总的口径一致。
 */
object ActivityHours {
    private const val HOURS = 24

    /**
     * [points] 必须按时间升序（DAO 的 `ORDER BY ts ASC` 已经保证）。
     * 乱序输入会被按「相邻日期变化」切分，结果是错的。
     */
    fun buckets(
        points: List<TrackPointSample>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<HourBucket> {
        val moving = LongArray(HOURS)
        if (points.isNotEmpty()) {
            var index = 0
            while (index < points.size) {
                val date = localDate(points[index], zone)
                var end = index + 1
                while (end < points.size && localDate(points[end], zone) == date) {
                    end++
                }
                for (segment in TrackSegments.of(points.subList(index, end))) {
                    if (!segment.countsAsMoving) continue
                    val hour = Instant.ofEpochMilli(segment.startMs).atZone(zone).hour
                    if (hour in 0 until HOURS) {
                        moving[hour] += segment.elapsedMs
                    }
                }
                index = end
            }
        }
        return List(HOURS) { hour -> HourBucket(hour = hour, movingMillis = moving[hour]) }
    }

    private fun localDate(
        sample: TrackPointSample,
        zone: ZoneId,
    ): LocalDate = Instant.ofEpochMilli(sample.timestampMs).atZone(zone).toLocalDate()
}
