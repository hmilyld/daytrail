package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ActivityHoursTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val base = GeoPoint(31.2304, 121.4737)

    private fun timestamp(
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(2026, 12, day, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun sample(
        timestampMs: Long,
        metersNorth: Double,
        accuracy: Float = 0f,
    ): TrackPointSample =
        TrackPointSample(
            timestampMs = timestampMs,
            point = GeoPoint(base.latitude + metersNorth / 111_320.0, base.longitude),
            accuracyMeters = accuracy,
        )

    private fun dated(
        sample: TrackPointSample,
        day: Int = 9,
    ): DatedTrackPointSample =
        DatedTrackPointSample(
            dayKey = DayKey("2026-12-%02d".format(day)),
            sample = sample,
        )

    @Test
    fun `always returns 24 buckets`() {
        val buckets = ActivityHours.buckets(emptyList(), zone)

        assertEquals(24, buckets.size)
        assertEquals((0 until 24).toList(), buckets.map { it.hour })
        assertEquals(0L, buckets.sumOf { it.movingMillis })
    }

    @Test
    fun `moving segment is attributed to the start hour`() {
        val buckets =
            ActivityHours.buckets(
                listOf(
                    dated(sample(timestamp(9, 8, 0), 0.0)),
                    dated(sample(timestamp(9, 8, 5), 600.0)),
                ),
                zone,
            )

        assertEquals(5 * 60_000L, buckets[8].movingMillis)
        assertEquals(0L, buckets[9].movingMillis)
    }

    @Test
    fun `stationary segment is not counted`() {
        val buckets =
            ActivityHours.buckets(
                listOf(
                    dated(sample(timestamp(9, 8, 0), 0.0)),
                    dated(sample(timestamp(9, 8, 5), 1.0)),
                ),
                zone,
            )

        assertEquals(0L, buckets[8].movingMillis)
    }

    @Test
    fun `long gap is not counted`() {
        val buckets =
            ActivityHours.buckets(
                listOf(
                    dated(sample(timestamp(9, 8, 0), 0.0)),
                    dated(sample(timestamp(9, 8, 20), 5000.0)),
                ),
                zone,
            )

        assertEquals(0L, buckets.sumOf { it.movingMillis })
    }

    @Test
    fun `cross midnight segment is split and not counted`() {
        // 两个点属于不同的 day_key，不能连成一段。
        val buckets =
            ActivityHours.buckets(
                listOf(
                    dated(sample(timestamp(9, 23, 58), 0.0), day = 9),
                    dated(sample(timestamp(10, 0, 2), 300.0), day = 10),
                ),
                zone,
            )

        assertEquals(0L, buckets[23].movingMillis)
        assertEquals(0L, buckets[0].movingMillis)
    }

    @Test
    fun `movement time does not require distance above accuracy`() {
        // 与 DayAggregator 一致：移动时长看速度，不看位移是否超过 2 倍精度。
        // 网页版多了一个位移门槛，这里刻意不跟它，否则两处移动时长会对不上。
        val buckets =
            ActivityHours.buckets(
                listOf(
                    dated(sample(timestamp(9, 10, 0), 0.0, accuracy = 300f)),
                    dated(sample(timestamp(9, 10, 5), 200.0, accuracy = 300f)),
                ),
                zone,
            )

        assertEquals(5 * 60_000L, buckets[10].movingMillis)
    }

    @Test
    fun `segments in the same hour accumulate`() {
        val buckets =
            ActivityHours.buckets(
                listOf(
                    dated(sample(timestamp(9, 8, 0), 0.0)),
                    dated(sample(timestamp(9, 8, 5), 600.0)),
                    dated(sample(timestamp(9, 8, 10), 1200.0)),
                ),
                zone,
            )

        assertEquals(10 * 60_000L, buckets[8].movingMillis)
    }
}
