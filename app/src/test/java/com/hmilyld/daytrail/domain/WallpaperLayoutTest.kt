package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperLayoutTest {
    private fun point(
        lat: Double,
        lon: Double,
    ) = GeoPoint(lat, lon)

    @Test
    fun `fit centers the trajectory and keeps it inside the padding`() {
        val points =
            listOf(
                point(31.20, 121.45),
                point(31.30, 121.55),
            )
        val projection = WallpaperFit.fit(points, widthPx = 1080, heightPx = 2400)!!

        val xs = points.map { projection.x(it.longitude).toDouble() }
        val ys = points.map { projection.y(it.latitude).toDouble() }
        val padding = 1080 * WallpaperFit.PADDING_FRACTION

        assertTrue(xs.min() >= padding - 1)
        assertTrue(xs.max() <= 1080 - padding + 1)
        assertTrue(ys.min() >= 0)
        assertTrue(ys.max() <= 2400)

        val centerX = (xs.min() + xs.max()) / 2
        assertEquals(540.0, centerX, 1.0)
    }

    @Test
    fun `square area stays square on the canvas`() {
        // 纬度跨度与经度跨度在地面上接近相等时，画出来也应该是正方形。
        val points =
            listOf(
                point(31.20, 121.40),
                point(31.20 + 0.05, 121.40 + 0.05 / 0.854),
            )
        val projection = WallpaperFit.fit(points, widthPx = 1000, heightPx = 1000)!!
        val dx = (projection.x(121.40 + 0.05 / 0.854) - projection.x(121.40)).toDouble()
        val dy = (projection.y(31.20 + 0.05) - projection.y(31.20)).toDouble()

        assertEquals(dx, -dy, 5.0)
    }

    @Test
    fun `single point is centered`() {
        val projection = WallpaperFit.fit(listOf(point(31.2, 121.4)), 1080, 2400)!!

        assertEquals(540.0, projection.x(121.4).toDouble(), 0.5)
        assertEquals(1200.0, projection.y(31.2).toDouble(), 0.5)
    }

    @Test
    fun `empty input has no projection`() {
        assertNull(WallpaperFit.fit(emptyList(), 1080, 2400))
    }

    @Test
    fun `small drawings are left untouched`() {
        val segments = listOf(listOf(point(1.0, 1.0), point(1.1, 1.1)))

        assertEquals(segments, WallpaperSketch.thin(segments, maxPoints = 100))
    }

    @Test
    fun `large drawings are thinned but keep the last point`() {
        val segment = (0 until 1000).map { point(31.0 + it * 0.001, 121.0 + it * 0.001) }
        val thinned = WallpaperSketch.thin(listOf(segment), maxPoints = 100)

        assertTrue(thinned.single().size <= 100)
        assertEquals(segment.first(), thinned.single().first())
        assertEquals(segment.last(), thinned.single().last())
    }

    @Test
    fun `two point segments survive thinning`() {
        val short = listOf(point(1.0, 1.0), point(1.001, 1.001))
        val long = (0 until 100).map { point(31.0 + it * 0.001, 121.0 + it * 0.001) }

        val thinned = WallpaperSketch.thin(listOf(short, long), maxPoints = 10)

        assertEquals(short, thinned.first())
    }
}
