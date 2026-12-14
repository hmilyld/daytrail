package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LifetimeRingsTest {
    private fun day(
        key: String,
        meters: Double,
        points: Int = 20,
    ) = StatsDay(DayKey(key), meters, points)

    @Test
    fun `days are grouped by year and ordered ascending`() {
        val rings =
            LifetimeRings.build(
                listOf(
                    day("2024-05-01", 1000.0),
                    day("2022-12-31", 2000.0),
                    day("2023-01-02", 3000.0),
                    day("2024-05-02", 4000.0),
                ),
            )

        assertEquals(listOf(2022, 2023, 2024), rings.map { it.year })
        assertEquals(2, rings.last().days.size)
        assertEquals(5000.0, rings.last().distanceMeters, 0.001)
        assertEquals(2, rings.last().activeDays)
    }

    @Test
    fun `leap day keeps its real position in the year`() {
        val rings =
            LifetimeRings.build(
                listOf(
                    day("2024-02-29", 100.0),
                    day("2023-03-01", 100.0),
                ),
            )

        val leap = rings.first { it.year == 2024 }
        assertEquals(60, leap.days.single().dayOfYear)

        // 非闰年 3 月 1 日是第 60 天，两天落在同一个位置上——
        // 这正是「按真实日序」而不是「按序号」的意义。
        val normal = rings.first { it.year == 2023 }
        assertEquals(60, normal.days.single().dayOfYear)
    }

    @Test
    fun `days inside a year are sorted by day of year`() {
        val rings =
            LifetimeRings.build(
                listOf(
                    day("2026-12-31", 1.0),
                    day("2026-01-01", 1.0),
                    day("2026-06-15", 1.0),
                ),
            )

        assertEquals(listOf(1, 166, 365), rings.single().days.map { it.dayOfYear })
    }

    @Test
    fun `days without points do not produce a bar`() {
        val rings =
            LifetimeRings.build(
                listOf(
                    day("2026-03-01", 0.0, points = 0),
                    day("2026-03-02", 500.0, points = 3),
                ),
            )

        val ring = rings.single()
        assertEquals(1, ring.days.size)
        assertEquals(500.0, ring.distanceMeters, 0.001)
        assertEquals(1, ring.activeDays)
    }

    @Test
    fun `empty input produces no rings`() {
        assertTrue(LifetimeRings.build(emptyList()).isEmpty())
    }

    @Test
    fun `single day still produces one ring`() {
        val rings = LifetimeRings.build(listOf(day("2026-06-01", 1200.0)))
        assertEquals(1, rings.size)
        assertEquals(2026, rings.single().year)
    }

    @Test
    fun `ring shape degrades when there is not enough data`() {
        assertEquals(RingShape.STARTER, RingShapes.choose(years = 1, activeDays = 29))
        assertEquals(RingShape.MONTH_ARC, RingShapes.choose(years = 1, activeDays = 30))
        assertEquals(RingShape.RINGS, RingShapes.choose(years = 2, activeDays = 400))
        assertEquals(RingShape.MONTH_ARC, RingShapes.choose(years = 0, activeDays = 60))
    }

    @Test
    fun `months count active days per month`() {
        val months =
            LifetimeRings.months(
                listOf(
                    day("2026-01-05", 100.0),
                    day("2026-01-06", 100.0),
                    day("2026-12-01", 100.0),
                    day("2026-02-01", 0.0, points = 0),
                ),
            )

        assertEquals(12, months.size)
        assertEquals(2, months[0])
        assertEquals(0, months[1])
        assertEquals(1, months[11])
    }

    @Test
    fun `yearly totals keep one row per year`() {
        val years =
            LifetimeRings.yearly(
                listOf(
                    day("2025-12-31", 100.0),
                    day("2026-01-01", 200.0),
                ),
            )

        assertEquals(listOf(2025, 2026), years.map { it.year })
        assertEquals(1, years.first().activeDays)
        assertEquals(200.0, years.last().distanceMeters, 0.001)
    }
}
