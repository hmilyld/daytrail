package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceRankingTest {
    private fun stay(
        placeId: Long,
        dayKey: String,
        minutes: Long,
        startMs: Long = 0L,
    ): PlaceStay {
        val endMs = startMs + minutes * 60_000L
        return PlaceStay(
            placeId = placeId,
            dayKey = DayKey(dayKey),
            startMs = startMs,
            endMs = endMs,
        )
    }

    @Test
    fun `ranks by total duration and counts distinct days`() {
        val places =
            listOf(
                PlaceRef(1, "家"),
                PlaceRef(2, "公司"),
            )
        val stays =
            listOf(
                stay(1, "2026-12-01", 60),
                stay(1, "2026-12-01", 30, startMs = 3_600_000L),
                stay(1, "2026-12-02", 10),
                stay(2, "2026-12-01", 200),
            )

        val ranking = PlaceRanking.rank(stays, places)

        assertEquals(listOf(2L, 1L), ranking.map { it.placeId })
        assertEquals(200, ranking[0].totalMillis / 60_000)
        assertEquals(1, ranking[0].visitDays)
        assertEquals(100, ranking[1].totalMillis / 60_000)
        assertEquals(2, ranking[1].visitDays)
        assertEquals("家", ranking[1].label)
    }

    @Test
    fun `suppressed and unknown places are excluded`() {
        val places =
            listOf(
                PlaceRef(1, "家"),
                PlaceRef(2, "旧地点", suppressed = true),
            )
        val stays =
            listOf(
                stay(1, "2026-12-01", 10),
                stay(2, "2026-12-01", 300),
                stay(99, "2026-12-01", 500),
            )

        val ranking = PlaceRanking.rank(stays, places)

        assertEquals(1, ranking.size)
        assertEquals(1L, ranking.single().placeId)
    }

    @Test
    fun `respects the limit`() {
        val places = (1L..3L).map { PlaceRef(it, "地点 $it") }
        val stays =
            listOf(
                stay(1, "2026-12-01", 10),
                stay(2, "2026-12-01", 20),
                stay(3, "2026-12-01", 30),
            )

        val ranking = PlaceRanking.rank(stays, places, limit = 2)

        assertEquals(listOf(3L, 2L), ranking.map { it.placeId })
    }

    @Test
    fun `place without visits is not ranked`() {
        val places = listOf(PlaceRef(1, "手动地点"))

        assertEquals(emptyList<PlaceUsage>(), PlaceRanking.rank(emptyList(), places))
    }
}
