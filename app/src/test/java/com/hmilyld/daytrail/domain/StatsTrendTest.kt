package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatsTrendTest {
    private val end = DayKey("2026-12-09")
    private val range = StatsRanges.endingOn(end, 7)

    private fun day(
        key: String,
        meters: Double,
        points: Int = 10,
    ) = StatsDay(DayKey(key), meters, points)

    @Test
    fun `missing days are zero filled and marked as no record`() {
        val summary =
            StatsTrend.build(
                range = range,
                days =
                    listOf(
                        day("2026-12-03", 5000.0),
                        day("2026-12-04", 0.0, points = 0),
                        day("2026-12-05", 3000.0),
                    ),
                previous = emptyList(),
            )

        assertEquals(7, summary.points.size)
        assertEquals(2, summary.activeDays)
        assertEquals(8000.0, summary.totalMeters, 0.001)
        assertEquals(4000.0, summary.averageMeters, 0.001)
        assertEquals(DayKey("2026-12-03"), summary.points.first().start)
        assertTrue(summary.points[0].hasRecord)
        assertFalse(summary.points[1].hasRecord)
        assertEquals(5000.0, summary.peak?.distanceMeters ?: 0.0, 0.001)
        assertNull(summary.comparisonPercent)
    }

    @Test
    fun `comparison uses the previous equal length period`() {
        val summary =
            StatsTrend.build(
                range = range,
                days = listOf(day("2026-12-09", 15000.0)),
                previous = listOf(day("2026-12-02", 10000.0)),
            )

        assertEquals(50, summary.comparisonPercent)
    }

    @Test
    fun `less than the previous period is negative`() {
        val summary =
            StatsTrend.build(
                range = range,
                days = listOf(day("2026-12-09", 5000.0)),
                previous = listOf(day("2026-12-02", 10000.0)),
            )

        assertEquals(-50, summary.comparisonPercent)
    }

    @Test
    fun `no previous record means no comparison`() {
        val summary =
            StatsTrend.build(
                range = range,
                days = listOf(day("2026-12-09", 5000.0)),
                previous = listOf(day("2026-12-02", 0.0, points = 0)),
            )

        assertNull(summary.comparisonPercent)
        assertEquals(0, summary.previousActiveDays)
    }

    @Test
    fun `previous records without distance are not labelled as no record`() {
        val summary =
            StatsTrend.build(
                range = range,
                days = listOf(day("2026-12-09", 5000.0)),
                previous = listOf(day("2026-12-02", 0.0, points = 1)),
            )

        assertNull(summary.comparisonPercent)
        assertEquals(1, summary.previousActiveDays)
    }

    @Test
    fun `weekly buckets start on monday and cover the range`() {
        // 2026-11-30 是周一；这 10 天会切成 11/30–12/6 与 12/7–12/9 两段。
        val start = LocalDate.of(2026, 11, 30)
        val keys = (0 until 10).map { DayKey(start.plusDays(it.toLong()).toString()) }
        val days =
            listOf(
                day("2026-11-30", 1000.0),
                day("2026-12-01", 2000.0),
                day("2026-12-07", 4000.0),
                day("2026-12-09", 0.0, points = 0),
            )
        val byKey = days.associateBy { it.dateKey }
        val points = StatsTrend.weekly(keys, byKey)

        assertEquals(2, points.size)
        assertEquals(DayKey("2026-11-30"), points[0].start)
        assertEquals(DayKey("2026-12-06"), points[0].end)
        assertEquals(3000.0, points[0].distanceMeters, 0.001)
        assertTrue(points[0].hasRecord)
        assertEquals(DayKey("2026-12-07"), points[1].start)
        assertEquals(DayKey("2026-12-09"), points[1].end)
        assertEquals(4000.0, points[1].distanceMeters, 0.001)
        assertTrue(points[1].hasRecord)
    }

    @Test
    fun `weekly bucket without records is marked`() {
        val start = LocalDate.of(2026, 11, 30)
        val keys = (0 until 14).map { DayKey(start.plusDays(it.toLong()).toString()) }
        val points = StatsTrend.weekly(keys, emptyMap())

        assertEquals(2, points.size)
        assertEquals(0.0, points[0].distanceMeters, 0.001)
        assertFalse(points[0].hasRecord)
    }

    @Test
    fun `monthly buckets split at calendar months`() {
        val keys =
            listOf("2026-01-05", "2026-01-31", "2026-02-01", "2026-02-28")
                .map { DayKey(it) }
        val days =
            listOf(
                day("2026-01-05", 1000.0),
                day("2026-01-31", 2000.0),
                day("2026-02-01", 500.0),
            )
        val points = StatsTrend.grouped(keys, StatsBucket.MONTH, days.associateBy { it.dateKey })

        assertEquals(2, points.size)
        assertEquals(DayKey("2026-01-05"), points[0].start)
        assertEquals(DayKey("2026-01-31"), points[0].end)
        assertEquals(3000.0, points[0].distanceMeters, 0.001)
        assertEquals(DayKey("2026-02-01"), points[1].start)
        assertEquals(500.0, points[1].distanceMeters, 0.001)
    }

    @Test
    fun `yearly buckets split at calendar years`() {
        val keys = listOf("2024-12-31", "2025-01-01", "2025-03-01").map { DayKey(it) }
        val days =
            listOf(
                day("2024-12-31", 1000.0),
                day("2025-01-01", 2000.0),
                day("2025-03-01", 3000.0),
            )
        val points = StatsTrend.grouped(keys, StatsBucket.YEAR, days.associateBy { it.dateKey })

        assertEquals(2, points.size)
        assertEquals(DayKey("2024-12-31"), points[0].start)
        assertEquals(5000.0, points[1].distanceMeters, 0.001)
    }
}
