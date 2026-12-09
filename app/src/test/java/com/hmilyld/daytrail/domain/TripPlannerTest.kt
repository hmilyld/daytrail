package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TripPlannerTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val shanghai = GeoPoint(31.2304, 121.4737)
    private val hangzhou = GeoPoint(30.2741, 120.1551)

    private fun millis(
        date: String,
        hour: Int,
    ): Long =
        LocalDate
            .parse(date)
            .atTime(hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun stay(
        date: String,
        startHour: Int,
        endHour: Int,
        point: GeoPoint,
        label: String? = null,
        placeId: Long? = null,
    ): TripStay =
        TripStay(
            dayKey = DayKey(date),
            startMs = millis(date, startHour),
            endMs = millis(date, endHour),
            point = point,
            label = label,
            placeId = placeId,
        )

    private fun day(
        date: String,
        distanceKm: Double,
        vararg stays: TripStay,
    ): TripDay =
        TripDay(
            dateKey = DayKey(date),
            distanceMeters = distanceKm * 1000.0,
            pointCount = 20,
            stays = stays.toList(),
        )

    @Test
    fun `groups away days into one trip and finishes at home`() {
        val days =
            listOf(
                day(
                    "2026-10-01",
                    100.0,
                    stay("2026-10-01", 8, 9, shanghai),
                    stay("2026-10-01", 12, 22, hangzhou),
                ),
                day(
                    "2026-10-02",
                    100.0,
                    stay("2026-10-02", 9, 12, hangzhou),
                    stay("2026-10-02", 15, 20, shanghai),
                ),
                day("2026-10-03", 5.0, stay("2026-10-03", 9, 10, shanghai)),
            )

        val trips = TripPlanner.build(days, shanghai, "上海")

        assertEquals(1, trips.size)
        val trip = trips.single()
        assertEquals(DayKey("2026-10-01"), trip.startDay)
        assertEquals(DayKey("2026-10-02"), trip.endDay)
        assertEquals(listOf("上海", "杭州"), trip.route)
        assertEquals(2, trip.dayCount)
        assertEquals(4, trip.stayCount)
        assertEquals(200_000.0, trip.distanceMeters, 0.001)
    }

    @Test
    fun `same city far away is a commute not a trip`() {
        // 离上海市中心约 41 km，仍属上海；只按距离会被误判成出差。
        val shanghaiFar = GeoPoint(31.6000, 121.5000)
        val days =
            listOf(
                day("2026-10-01", 50.0, stay("2026-10-01", 9, 18, shanghaiFar)),
            )

        assertTrue(TripPlanner.build(days, shanghai, "上海").isEmpty())
    }

    @Test
    fun `gap over 12 hours splits the trip`() {
        val days =
            listOf(
                day("2026-10-01", 100.0, stay("2026-10-01", 8, 18, hangzhou)),
                day("2026-10-02", 100.0, stay("2026-10-02", 9, 18, hangzhou)),
            )

        val trips = TripPlanner.build(days, shanghai, "上海")

        assertEquals(2, trips.size)
        assertEquals(listOf("上海", "杭州"), trips.first().route)
    }

    @Test
    fun `gap within 12 hours keeps one trip`() {
        val days =
            listOf(
                day("2026-10-01", 100.0, stay("2026-10-01", 8, 22, hangzhou)),
                day("2026-10-02", 100.0, stay("2026-10-02", 9, 18, hangzhou)),
            )

        assertEquals(1, TripPlanner.build(days, shanghai, "上海").size)
    }

    @Test
    fun `a day at home splits the trip`() {
        val days =
            listOf(
                day("2026-10-01", 100.0, stay("2026-10-01", 8, 18, hangzhou)),
                day("2026-10-02", 5.0, stay("2026-10-02", 9, 18, shanghai)),
                day("2026-10-03", 100.0, stay("2026-10-03", 8, 18, hangzhou)),
            )

        assertEquals(2, TripPlanner.build(days, shanghai, "上海").size)
    }

    @Test
    fun `route removes consecutive duplicate cities`() {
        val days =
            listOf(
                day("2026-10-01", 100.0, stay("2026-10-01", 8, 22, hangzhou)),
                day("2026-10-02", 100.0, stay("2026-10-02", 9, 18, hangzhou)),
            )

        assertEquals(
            listOf("上海", "杭州"),
            TripPlanner.build(days, shanghai, "上海").single().route,
        )
    }

    @Test
    fun `route can start without a base name or city`() {
        // 不在任何已知城市 50 km 内的常驻地：没有城市名，也没有 baseName。
        val ruralBase = GeoPoint(35.0, 100.0)
        val days =
            listOf(
                day("2026-10-01", 100.0, stay("2026-10-01", 8, 18, hangzhou)),
            )

        assertEquals(
            listOf("杭州"),
            TripPlanner.build(days, ruralBase, baseName = null).single().route,
        )
    }

    @Test
    fun `no base means no trips`() {
        val days =
            listOf(
                day("2026-10-01", 100.0, stay("2026-10-01", 8, 18, hangzhou)),
            )

        assertTrue(TripPlanner.build(days, base = null).isEmpty())
    }

    @Test
    fun `stay at the work place does not start a trip`() {
        // 家在苏州、公司在上海：每天跨城通勤都能满足「超过 30 km + 换城市」，
        // 不排除公司地点的话，行程列表会被每个工作日塞满。
        val suzhouHome = GeoPoint(31.2989, 120.5853)
        val days =
            listOf(
                day(
                    "2026-10-01",
                    100.0,
                    stay("2026-10-01", 7, 8, suzhouHome, "家", placeId = 1L),
                    stay("2026-10-01", 10, 18, shanghai, "公司大楼", placeId = 7L),
                ),
            )

        assertTrue(
            TripPlanner
                .build(
                    days = days,
                    base = suzhouHome,
                    baseName = "苏州",
                    excludedPlaceIds = setOf(7L),
                ).isEmpty(),
        )
    }

    @Test
    fun `excluded work stay does not hide a real trip`() {
        val suzhouHome = GeoPoint(31.2989, 120.5853)
        val days =
            listOf(
                day(
                    "2026-10-01",
                    260.0,
                    stay("2026-10-01", 7, 8, suzhouHome, "家", placeId = 1L),
                    stay("2026-10-01", 10, 11, shanghai, "公司大楼", placeId = 7L),
                    stay("2026-10-01", 14, 22, hangzhou, "西湖", placeId = 8L),
                ),
            )

        val trip =
            TripPlanner
                .build(
                    days = days,
                    base = suzhouHome,
                    baseName = "苏州",
                    excludedPlaceIds = setOf(7L),
                ).single()

        assertEquals(listOf("苏州", "杭州"), trip.route)
        // 停留次数仍然按当天全部停留算，和行程详情的每日摘要一致。
        assertEquals(3, trip.stayCount)
    }
}
