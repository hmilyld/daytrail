package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSegmentsTest {
    private val base = GeoPoint(31.2304, 121.4737)

    private fun sample(
        metersNorth: Double,
        secondsLater: Long,
        accuracy: Float = 0f,
    ): TrackPointSample =
        TrackPointSample(
            timestampMs = 1_000_000L + secondsLater * 1000L,
            point = GeoPoint(base.latitude + metersNorth / 111_320.0, base.longitude),
            accuracyMeters = accuracy,
        )

    @Test
    fun `fewer than two points has no segments`() {
        assertEquals(emptyList<TrackSegment>(), TrackSegments.of(emptyList()))
        assertEquals(emptyList<TrackSegment>(), TrackSegments.of(listOf(sample(0.0, 0))))
    }

    @Test
    fun `normal movement counts as distance and moving time`() {
        val segment = TrackSegments.of(listOf(sample(0.0, 0), sample(1000.0, 60))).single()

        assertTrue(segment.countsAsDistance)
        assertTrue(segment.countsAsTime)
        assertTrue(segment.countsAsMoving)
    }

    @Test
    fun `slow drift counts as stopped time`() {
        val segment = TrackSegments.of(listOf(sample(0.0, 0), sample(1.0, 600))).single()

        assertFalse(segment.countsAsDistance)
        assertTrue(segment.countsAsTime)
        assertFalse(segment.countsAsMoving)
    }

    @Test
    fun `long gap keeps distance but excludes time`() {
        val segment = TrackSegments.of(listOf(sample(0.0, 0), sample(5000.0, 3600))).single()

        assertTrue(segment.countsAsDistance)
        assertFalse(segment.countsAsTime)
        assertFalse(segment.countsAsMoving)
    }

    @Test
    fun `jitter below accuracy is not distance`() {
        val segment =
            TrackSegments
                .of(
                    listOf(
                        sample(0.0, 0, accuracy = 300f),
                        sample(200.0, 60, accuracy = 300f),
                    ),
                ).single()

        // 200 米位移小于 2 × 300 米精度，不能算真实移动。
        assertFalse(segment.countsAsDistance)
    }

    @Test
    fun `non positive elapsed time is not counted`() {
        val segment = TrackSegments.of(listOf(sample(0.0, 60), sample(100.0, 60))).single()

        assertFalse(segment.countsAsTime)
        assertFalse(segment.countsAsMoving)
    }

    @Test
    fun `ten minute gap is still within the window`() {
        val segment = TrackSegments.of(listOf(sample(0.0, 0), sample(600.0, 600))).single()

        assertTrue(segment.countsAsTime)
        assertTrue(segment.countsAsMoving)
    }
}
