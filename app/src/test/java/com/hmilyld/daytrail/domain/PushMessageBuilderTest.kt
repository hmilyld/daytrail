package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PushMessageBuilderTest {
    private val office = GeoPoint(31.2304, 121.4737)

    /** 正北 [meters] 米。 */
    private fun north(
        point: GeoPoint,
        meters: Double,
    ): GeoPoint = GeoPoint(point.latitude + meters / 111_320.0, point.longitude)

    private val officePlace =
        PushPlaceRef(id = 1L, label = "公司", point = office, radiusMeters = 120.0)
    private val homePlace =
        PushPlaceRef(id = 2L, label = "家", point = north(office, 1000.0), radiusMeters = 120.0)
    private val places = listOf(officePlace, homePlace)

    private fun context(
        point: GeoPoint? = office,
        homePlaceId: Long? = 2L,
        places: List<PushPlaceRef> = this.places,
        todayDistanceMeters: Double = 1000.0,
        todayMovingMillis: Long = 200_000,
    ): PushContext =
        PushMessageBuilder.context(
            point = point,
            fixTimeMs = 1_000_000L,
            places = places,
            homePlaceId = homePlaceId,
            todayDistanceMeters = todayDistanceMeters,
            todayMovingMillis = todayMovingMillis,
            nowMs = 2_000_000L,
            mapUrl = "https://uri.amap.com/marker?position=1,2",
        )

    @Test
    fun `matches the nearest place and computes distance`() {
        val result = context()

        assertEquals("公司", result.placeLabel)
        assertEquals("家", result.homeLabel)
        assertEquals("1.0 km", result.distanceLabel)
        // 1000 米 ÷ 5 m/s = 200 秒 → 3.33 分钟 → 4
        assertEquals(4, result.etaMinutes ?: -1)
        assertNotNull(result.arriveLabel)
    }

    @Test
    fun `no home means no distance and no eta`() {
        val result = context(homePlaceId = null)

        assertEquals("公司", result.placeLabel)
        assertNull(result.homeLabel)
        assertNull(result.distanceLabel)
        assertNull(result.etaMinutes)
    }

    @Test
    fun `no point means no place and no distance`() {
        val result = context(point = null)

        assertNull(result.placeLabel)
        assertNull(result.distanceLabel)
        assertNull(result.etaMinutes)
    }

    @Test
    fun `point outside the radius matches nothing`() {
        // 400 米外，超出 120 米半径 → 不硬认一个地点
        val result = context(point = north(office, 400.0))

        assertNull(result.placeLabel)
        // 距离仍然算得出来：它只需要坐标，不需要地点名
        assertEquals("0.6 km", result.distanceLabel)
    }

    @Test
    fun `deleted place id is treated as unset`() {
        val result = context(homePlaceId = 99L)

        assertNull(result.homeLabel)
        assertNull(result.distanceLabel)
    }

    @Test
    fun `unnamed place does not leak an empty label`() {
        val unnamed =
            listOf(
                PushPlaceRef(id = 7L, label = "  ", point = office, radiusMeters = 120.0),
            )

        val result = context(places = unnamed, homePlaceId = null)

        assertNull(result.placeLabel)
    }

    @Test
    fun `no speed history falls back to driving`() {
        val result = context(todayDistanceMeters = 0.0, todayMovingMillis = 0L)

        // 1000 米 ÷ 30 km/h ≈ 2 分钟
        assertEquals(3, result.etaMinutes ?: -1)
    }
}
