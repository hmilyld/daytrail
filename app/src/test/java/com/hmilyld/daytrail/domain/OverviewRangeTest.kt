package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import org.junit.Assert.assertEquals
import org.junit.Test

class OverviewRangeTest {
    private val today = DayKey("2026-12-14")

    private fun resolve(
        selection: OverviewRange,
        earliest: DayKey? = null,
    ) = OverviewRanges.resolve(selection, today, earliest)

    @Test
    fun `recent range includes today`() {
        val range = resolve(OverviewRange.Recent(30))

        assertEquals(DayKey("2026-11-15"), range.start)
        assertEquals(today, range.end)
        assertEquals(30, range.days)
        assertEquals(StatsBucket.DAY, range.bucket)
    }

    @Test
    fun `past year covers the whole calendar year`() {
        val range = resolve(OverviewRange.Year(2024))

        assertEquals(DayKey("2024-01-01"), range.start)
        assertEquals(DayKey("2024-12-31"), range.end)
        // 2024 是闰年：按日历天数，不是 365。
        assertEquals(366, range.days)
        assertEquals(StatsBucket.WEEK, range.bucket)
    }

    @Test
    fun `current year stops at today`() {
        val range = resolve(OverviewRange.Year(2026))

        assertEquals(DayKey("2026-01-01"), range.start)
        assertEquals(today, range.end)
        assertEquals(348, range.days)
    }

    @Test
    fun `quarter ends on its last month day`() {
        val range = resolve(OverviewRange.Quarter(2025, 4))

        assertEquals(DayKey("2025-10-01"), range.start)
        assertEquals(DayKey("2025-12-31"), range.end)
        assertEquals(92, range.days)
    }

    @Test
    fun `current quarter stops at today`() {
        val range = resolve(OverviewRange.Quarter(2026, 4))

        assertEquals(DayKey("2026-10-01"), range.start)
        assertEquals(today, range.end)
    }

    @Test
    fun `quarter with second quarter ends in june`() {
        val range = resolve(OverviewRange.Quarter(2025, 2))

        assertEquals(DayKey("2025-04-01"), range.start)
        assertEquals(DayKey("2025-06-30"), range.end)
    }

    @Test
    fun `all starts at the earliest record`() {
        val range = resolve(OverviewRange.All, earliest = DayKey("2019-04-06"))

        assertEquals(DayKey("2019-04-06"), range.start)
        assertEquals(today, range.end)
        assertEquals(StatsBucket.YEAR, range.bucket)
    }

    @Test
    fun `all without records degrades to a single day`() {
        val range = resolve(OverviewRange.All, earliest = null)

        assertEquals(today, range.start)
        assertEquals(today, range.end)
        assertEquals(1, range.days)
    }

    @Test
    fun `years are listed newest first and skip the future`() {
        val years = OverviewRanges.years(today, DayKey("2019-04-06"))

        assertEquals(listOf(2026, 2025, 2024, 2023, 2022, 2021, 2020, 2019), years)
    }

    @Test
    fun `years fall back to the current year without records`() {
        assertEquals(listOf(2026), OverviewRanges.years(today, earliest = null))
    }

    @Test
    fun `bucket grows with the span length`() {
        assertEquals(StatsBucket.DAY, StatsRanges.bucketFor(7))
        assertEquals(StatsBucket.DAY, StatsRanges.bucketFor(31))
        assertEquals(StatsBucket.WEEK, StatsRanges.bucketFor(32))
        assertEquals(StatsBucket.WEEK, StatsRanges.bucketFor(366))
        assertEquals(StatsBucket.MONTH, StatsRanges.bucketFor(367))
        assertEquals(StatsBucket.MONTH, StatsRanges.bucketFor(1800))
        assertEquals(StatsBucket.YEAR, StatsRanges.bucketFor(1801))
    }

    @Test
    fun `range codec round trips every shape`() {
        val shapes =
            listOf(
                OverviewRange.All,
                OverviewRange.Recent(30),
                OverviewRange.Year(2026),
                OverviewRange.Quarter(2026, 4),
            )

        shapes.forEach { shape ->
            assertEquals(shape, OverviewRangeCodec.decode(OverviewRangeCodec.encode(shape)))
        }
    }

    @Test
    fun `range codec falls back to all on garbage`() {
        listOf("", "nonsense", "recent:0", "2026-q9", "-1").forEach { text ->
            assertEquals(OverviewRange.All, OverviewRangeCodec.decode(text))
        }
    }
}
