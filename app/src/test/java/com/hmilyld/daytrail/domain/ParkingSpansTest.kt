package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 停放区间的切分、合并、编码与停留证据。
 *
 * 最关键的是跨天切分：`StayDetector` 与 `stay_segment` 都按天识别，
 * 不切开的话「晚上回家连 WiFi 到第二天出门」两天各自只有一个点，
 * 谁也成不了停留——地点也就不会被记录。
 */
class ParkingSpansTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val point = GeoPoint(31.2304, 121.4737)

    private fun at(
        day: String,
        hour: Int,
        minute: Int = 0,
    ): Long = DayKeys.startOfDay(DayKey(day), zone) + hour * 3_600_000L + minute * 60_000L

    @Test
    fun `a span inside one day stays one slice`() {
        val slices =
            ParkingSpans.splitByDay(
                startMs = at("2026-12-13", 9),
                endMs = at("2026-12-13", 11),
                point = point,
                zone = zone,
            )

        assertEquals(1, slices.size)
        assertEquals(DayKey("2026-12-13"), slices[0].dayKey)
        assertEquals(at("2026-12-13", 9), slices[0].span.startMs)
        assertEquals(at("2026-12-13", 11), slices[0].span.endMs)
    }

    @Test
    fun `a span across midnight is split at local midnight`() {
        val slices =
            ParkingSpans.splitByDay(
                startMs = at("2026-12-13", 22),
                endMs = at("2026-12-14", 8),
                point = point,
                zone = zone,
            )

        assertEquals(2, slices.size)
        assertEquals(DayKey("2026-12-13"), slices[0].dayKey)
        assertEquals(at("2026-12-13", 22), slices[0].span.startMs)
        assertEquals(at("2026-12-14", 0), slices[0].span.endMs)
        assertEquals(DayKey("2026-12-14"), slices[1].dayKey)
        assertEquals(at("2026-12-14", 0), slices[1].span.startMs)
        assertEquals(at("2026-12-14", 8), slices[1].span.endMs)
    }

    @Test
    fun `a multi-day span produces one slice per day`() {
        val slices =
            ParkingSpans.splitByDay(
                startMs = at("2026-12-13", 22),
                endMs = at("2026-12-15", 8),
                point = point,
                zone = zone,
            )

        assertEquals(3, slices.size)
        assertEquals(
            listOf(DayKey("2026-12-13"), DayKey("2026-12-14"), DayKey("2026-12-15")),
            slices.map { it.dayKey },
        )
        assertEquals(
            "中间那天应是完整的 24 小时",
            DayKeys.startOfNextDay(DayKey("2026-12-14"), zone) -
                DayKeys.startOfDay(DayKey("2026-12-14"), zone),
            slices[1].span.durationMs,
        )
    }

    @Test
    fun `zero or negative length produces no slice`() {
        assertTrue(ParkingSpans.splitByDay(1000L, 1000L, point, zone).isEmpty())
        assertTrue(ParkingSpans.splitByDay(2000L, 1000L, point, zone).isEmpty())
    }

    @Test
    fun `merge sorts, joins overlaps and drops empty spans`() {
        val merged =
            ParkingSpans.merge(
                listOf(
                    ParkingSpan(at("2026-12-13", 14), at("2026-12-13", 15), 31.0, 121.0),
                    ParkingSpan(at("2026-12-13", 8), at("2026-12-13", 9), 31.0, 121.0),
                    ParkingSpan(at("2026-12-13", 9), at("2026-12-13", 10), 31.0, 121.0),
                    ParkingSpan(at("2026-12-13", 20), at("2026-12-13", 20), 31.0, 121.0),
                ),
            )

        assertEquals(2, merged.size)
        assertEquals(at("2026-12-13", 8), merged[0].startMs)
        assertEquals(at("2026-12-13", 10), merged[0].endMs)
        assertEquals(at("2026-12-13", 14), merged[1].startMs)
        assertEquals(at("2026-12-13", 15), merged[1].endMs)
    }

    @Test
    fun `evidence points carry the entry position at both ends`() {
        val points =
            ParkingSpans.evidencePoints(
                listOf(
                    ParkingSpan(
                        at("2026-12-13", 9),
                        at("2026-12-13", 11),
                        point.latitude,
                        point.longitude,
                    ),
                ),
            )

        assertEquals(2, points.size)
        assertEquals(at("2026-12-13", 9), points[0].timestampMs)
        assertEquals(at("2026-12-13", 11), points[1].timestampMs)
        assertEquals(point, points[0].point)
        assertEquals(point, points[1].point)
    }

    @Test
    fun `evidence points become a stay of the parked duration`() {
        val points =
            ParkingSpans.evidencePoints(
                listOf(
                    ParkingSpan(
                        at("2026-12-13", 9),
                        at("2026-12-13", 11),
                        point.latitude,
                        point.longitude,
                    ),
                ),
            )

        val stays = StayDetector().detect(points)

        assertEquals(1, stays.size)
        assertEquals(at("2026-12-13", 9), stays[0].startMs)
        assertEquals(at("2026-12-13", 11), stays[0].endMs)
    }

    @Test
    fun `encode and decode round trip`() {
        val spans =
            listOf(
                ParkingSpan(
                    at("2026-12-13", 9),
                    at("2026-12-13", 11),
                    point.latitude,
                    point.longitude,
                ),
                ParkingSpan(
                    at("2026-12-14", 0),
                    at("2026-12-14", 8),
                    point.latitude,
                    point.longitude,
                ),
            )

        val raw = ParkingSpans.encode(spans)

        assertEquals(spans, ParkingSpans.decode(raw))
        assertEquals("", ParkingSpans.encode(emptyList()))
    }

    @Test
    fun `blank or broken json decodes to no spans`() {
        assertTrue(ParkingSpans.decode("").isEmpty())
        assertTrue(ParkingSpans.decode("not json").isEmpty())
    }
}
