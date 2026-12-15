package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.GeoPoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.ZoneId

/**
 * 一段 WiFi 停放（connection → disconnection）。
 *
 * 停放期间不采 `track_point`，于是 `StayDetector` 拿不到点、地点也就不会被记录。
 * 这里把停放区间作为**停留证据**留给重算：坐标是进入停放时的最后位置，
 * 不进入轨迹、点数、里程与回放。
 */
@Serializable
data class ParkingSpan(
    val startMs: Long,
    val endMs: Long,
    val latitude: Double,
    val longitude: Double,
) {
    val point: GeoPoint get() = GeoPoint(latitude, longitude)

    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0)
}

/** 落在单独一天里的一段停放。 */
data class ParkingDaySlice(
    val dayKey: DayKey,
    val span: ParkingSpan,
)

/**
 * 停放区间的切分、合并与编码（纯逻辑，单测覆盖）。
 *
 * 数据放在 `track_day.parking_spans` 这一列里（JSON），**不新建表**：
 * `BackupManifest.TABLES` 是精确白名单，多一张表会让旧备份被判不完整
 * （见 `AGENTS.md` 4.58 / 4.61）。只加列时 Room 迁移就是一条 `ALTER TABLE`。
 */
object ParkingSpans {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 按设备本地时区的日界把一段停放切成若干段。
     *
     * 跨天停放（晚上回家到第二天出门）必须拆开：`StayDetector` 与 `stay_segment`
     * 都是按天识别的，不拆的话两天各自只有一个点，谁也成不了停留。
     * 时长小于 `endMs - startMs` 的边界情况（零长度）直接返回空。
     */
    fun splitByDay(
        startMs: Long,
        endMs: Long,
        point: GeoPoint,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ParkingDaySlice> {
        if (endMs <= startMs) return emptyList()
        val slices = mutableListOf<ParkingDaySlice>()
        var cursor = startMs
        while (cursor < endMs) {
            val dayKey = DayKeys.of(cursor, zone)
            val dayEnd = DayKeys.startOfNextDay(dayKey, zone)
            val sliceEnd = minOf(endMs, dayEnd)
            slices +=
                ParkingDaySlice(
                    dayKey = dayKey,
                    span =
                        ParkingSpan(
                            startMs = cursor,
                            endMs = sliceEnd,
                            latitude = point.latitude,
                            longitude = point.longitude,
                        ),
                )
            cursor = sliceEnd
        }
        return slices
    }

    /** 按开始时间排序，合并同一天内重叠或相接的段。零长度段丢弃。 */
    fun merge(spans: List<ParkingSpan>): List<ParkingSpan> {
        val sorted = spans.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        val merged = mutableListOf<ParkingSpan>()
        for (span in sorted) {
            val last = merged.lastOrNull()
            if (last != null && span.startMs <= last.endMs) {
                merged[merged.lastIndex] = last.copy(endMs = maxOf(last.endMs, span.endMs))
            } else {
                merged += span
            }
        }
        return merged
    }

    /**
     * 转成交给 [StayDetector] 的停留证据点：每段起止各一个，坐标都取进入停放时的位置。
     *
     * 两个同坐标的点间隔就是停放时长：超过 8 分钟就会被识别成一段停留，
     * 继而走 [PlaceResolver] 归到已有地点或创建新地点。
     */
    fun evidencePoints(spans: List<ParkingSpan>): List<StayDetector.TimedPoint> =
        spans.flatMap { span ->
            if (span.endMs <= span.startMs) {
                emptyList()
            } else {
                listOf(
                    StayDetector.TimedPoint(span.startMs, span.point),
                    StayDetector.TimedPoint(span.endMs, span.point),
                )
            }
        }

    fun encode(spans: List<ParkingSpan>): String {
        val usable = spans.filter { it.endMs > it.startMs }
        return if (usable.isEmpty()) "" else json.encodeToString(usable)
    }

    /**
     * 解析 `track_day.parking_spans`。空串或损坏的 JSON 都按「没有停放」处理。
     *
     * 这一列是派生停留的辅助证据，损坏时不应该让整天的重算失败。
     */
    fun decode(raw: String): List<ParkingSpan> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ParkingSpan>>(
                raw,
            )
        }.getOrDefault(emptyList())
    }
}
