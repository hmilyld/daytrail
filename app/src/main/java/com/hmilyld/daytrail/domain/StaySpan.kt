package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.GeoPoint

/**
 * 一天的停留记录：`stay_segment` 这一行对应的**界面模型**。
 *
 * 与 [StaySegment] 的分工是刻意的：
 * - [StaySegment] 只有几何（时间窗 + 一个锚点 + 半径），画线吸附与地图标记只需要它；
 * - [StaySpan] 多带身份——属于哪一天（[dayKey]）、聚到哪个地点（[placeId]）。
 *
 * 为什么留 [dayKey] 而不从 [startMs] 现算：跨时区查看时现算的结果会和
 * `track_day`、统计页的日边界对不上（记录时的日边界是写入那一刻定下的，
 * 见 `DayKeys.of`）。库里存了 `day_key` 就是为了不再算第二次。
 *
 * `label_source` 不进这个模型：「这个名字是用户起的还是自动取的」是展示策略，
 * 需要时从 `place` 上取，不该混进「这一段停留是什么」。
 */
data class StaySpan(
    val dayKey: DayKey,
    val startMs: Long,
    val endMs: Long,
    val point: GeoPoint,
    val radiusMeters: Double,
    /** 归属地点；null 表示还没聚到任何地点（或被用户删掉后尚未重算）。 */
    val placeId: Long?,
) {
    val durationMs: Long get() = endMs - startMs

    /** 几何形态，给 `TrackDisplay` 吸附与 `StayMarkers` 用。 */
    fun toSegment(): StaySegment =
        StaySegment(
            startMs = startMs,
            endMs = endMs,
            point = point,
            radiusMeters = radiusMeters,
        )

    /** 统计页的视角：只关心「哪个地点、哪天、多久」。 */
    fun toPlaceStay(): PlaceStay? =
        placeId?.let { PlaceStay(placeId = it, dayKey = dayKey, startMs = startMs, endMs = endMs) }
}
