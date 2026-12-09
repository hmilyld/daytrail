package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey

/** 一段停留，只保留地点排行需要的字段。 */
data class PlaceStay(
    val placeId: Long,
    val dayKey: DayKey,
    val startMs: Long,
    val endMs: Long,
)

/** 地点的展示信息。`suppressed = true` 的地点仍在库里，但不应出现在排行里。 */
data class PlaceRef(
    val id: Long,
    val label: String?,
    val suppressed: Boolean = false,
)

/** 一个地点在这段时间里的使用情况。 */
data class PlaceUsage(
    val placeId: Long,
    val label: String?,
    /** 去过几天。同一天内的多段停留只算一天。 */
    val visitDays: Int,
    val totalMillis: Long,
)

/**
 * 常去地点排行。
 *
 * 按累计停留时长排序，天数只作为第二列——这与网页版的口径一致：
 * 用户问的是「我把时间花在哪了」，不是「我打卡了几次」。
 *
 * 只统计这段时间内真的有到访的地点。手动新增、还没去过的地点不会进榜，
 * 它们仍然在「地点」页里。
 */
object PlaceRanking {
    fun rank(
        stays: List<PlaceStay>,
        places: List<PlaceRef>,
        limit: Int = 5,
    ): List<PlaceUsage> {
        if (limit <= 0) return emptyList()
        val known = places.filterNot { it.suppressed }.associateBy { it.id }

        val grouped = LinkedHashMap<Long, MutableList<PlaceStay>>()
        stays.forEach { stay ->
            if (known.containsKey(stay.placeId)) {
                grouped.getOrPut(stay.placeId) { mutableListOf() }.add(stay)
            }
        }

        return grouped
            .map { (placeId, visits) ->
                PlaceUsage(
                    placeId = placeId,
                    label = known[placeId]?.label,
                    visitDays = visits.map { it.dayKey }.distinct().size,
                    totalMillis = visits.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) },
                )
            }.sortedWith(
                compareByDescending<PlaceUsage> { it.totalMillis }
                    .thenByDescending { it.visitDays }
                    .thenBy { it.placeId },
            ).take(limit)
    }
}
