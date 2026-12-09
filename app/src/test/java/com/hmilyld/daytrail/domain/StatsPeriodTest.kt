package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsPeriodTest {
    private val end = DayKey("2026-12-09")

    @Test
    fun `seven day range includes the end day`() {
        val range = StatsRanges.endingOn(end, StatsPeriod.LAST_7)

        assertEquals(DayKey("2026-12-03"), range.start)
        assertEquals(end, range.end)
        assertEquals(7, StatsRanges.days(range).size)
        assertEquals(DayKey("2026-12-03"), StatsRanges.days(range).first())
        assertEquals(end, StatsRanges.days(range).last())
    }

    @Test
    fun `thirty day range starts thirty days back`() {
        val range = StatsRanges.endingOn(end, StatsPeriod.LAST_30)

        assertEquals(DayKey("2026-11-10"), range.start)
        assertEquals(30, StatsRanges.days(range).size)
    }

    @Test
    fun `ninety day range starts ninety days back`() {
        val range = StatsRanges.endingOn(end, StatsPeriod.LAST_90)

        assertEquals(DayKey("2026-09-11"), range.start)
        assertEquals(90, StatsRanges.days(range).size)
    }

    @Test
    fun `previous range ends the day before the current start`() {
        val current = StatsRanges.endingOn(end, StatsPeriod.LAST_7)
        val previous = StatsRanges.previous(current)

        assertEquals(DayKey("2026-11-26"), previous.start)
        assertEquals(DayKey("2026-12-02"), previous.end)
        assertEquals(7, StatsRanges.days(previous).size)
    }
}
