package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters

/**
 * 推送文案里用到的一个地点。
 *
 * 不带 Room 实体：`domain` 只依赖纯数据类型，映射在 data 层完成。
 * `label` 为 null 表示这个地点还没命名。
 */
data class PushPlaceRef(
    val id: Long,
    val label: String?,
    val point: GeoPoint,
    val radiusMeters: Double,
)

/**
 * 从当前位置找出最可能的地点。
 *
 * 只认**地点自己的半径**（见 AGENTS 4.54）：同一个小区里两处停车差两三百米很常见，
 * 写死 120 米会把一处判成两个地方。
 */
object PushPlaces {
    /**
     * 匹配半径上限。
     *
     * 与 `PlaceMerge.MAX_DISTANCE_METERS` 对齐：合并出来的大地点半径最多 500 米，
     * 再大的圈会把隔壁的店铺也吸进来。
     */
    const val MAX_MATCH_METERS = 500.0

    /** 落在圈内、且离得最近的那个；都不在圈内返回 null。 */
    fun nearest(
        point: GeoPoint,
        places: List<PushPlaceRef>,
    ): PushPlaceRef? =
        places
            .mapNotNull { place ->
                val distance = distanceMeters(point, place.point)
                val limit = place.radiusMeters.coerceIn(0.0, MAX_MATCH_METERS)
                if (distance <= limit) place to distance else null
            }.minByOrNull { it.second }
            ?.first

    /** 按 id 找地点。id 为 null 或找不到时返回 null（地点被删除后就会这样）。 */
    fun byId(
        places: List<PushPlaceRef>,
        id: Long?,
    ): PushPlaceRef? = id?.let { placeId -> places.firstOrNull { it.id == placeId } }
}
