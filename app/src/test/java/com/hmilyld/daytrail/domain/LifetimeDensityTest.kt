package com.hmilyld.daytrail.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LifetimeDensityTest {
    @Test
    fun `small area uses the minimum cell size`() {
        val plan =
            LifetimeDensity.plan(
                GeoBounds(
                    minLatitude = 31.20,
                    maxLatitude = 31.24,
                    minLongitude = 121.45,
                    maxLongitude = 121.49,
                ),
            )

        // 4 公里左右的城市范围：400 列时每格 10 米，必须夹到 140 米的下限。
        assertEquals(LifetimeDensity.MIN_CELL_METERS, plan.cellMeters, 0.001)
    }

    @Test
    fun `continent sized area grows the cell size`() {
        val plan =
            LifetimeDensity.plan(
                GeoBounds(
                    minLatitude = 18.0,
                    maxLatitude = 53.0,
                    minLongitude = 73.0,
                    maxLongitude = 135.0,
                ),
            )

        // 东北到西南约 7000 公里，除以 400 列后大于 5 公里的上限。
        assertEquals(LifetimeDensity.MAX_CELL_METERS, plan.cellMeters, 0.001)
    }

    @Test
    fun `longitude step shrinks with latitude`() {
        val atEquator =
            LifetimeDensity.plan(
                GeoBounds(0.0, 20.0, 100.0, 140.0),
            )
        val atSixty =
            LifetimeDensity.plan(
                GeoBounds(60.0, 80.0, 100.0, 140.0),
            )

        // 同样的地面宽度，高纬度的经度跨度更大，步长必须更小。
        assertTrue(atSixty.lonStep > atEquator.lonStep * 1.5)
    }

    @Test
    fun `single point still produces a usable plan`() {
        val plan = LifetimeDensity.plan(GeoBounds(31.2, 31.2, 121.4, 121.4))

        assertEquals(LifetimeDensity.MIN_CELL_METERS, plan.cellMeters, 0.001)
        assertTrue(plan.latStep > 0.0)
        assertTrue(plan.lonStep > 0.0)
    }

    @Test
    fun `grid maps rows and columns back to coordinates`() {
        val plan =
            LifetimeDensity.plan(
                GeoBounds(31.0, 32.0, 121.0, 122.0),
            )
        val grid =
            LifetimeDensity.grid(
                listOf(
                    GridCellCount(row = 100, col = 200, count = 3),
                    GridCellCount(row = 110, col = 210, count = 9),
                ),
                plan = plan,
            )

        assertEquals(9, grid.maxCount)
        assertEquals(2, grid.cells.size)
        assertEquals(100 * plan.latStep, grid.cells[0].latitude, 1e-9)
        assertEquals(200 * plan.lonStep, grid.cells[0].longitude, 1e-9)
        assertEquals(3, grid.cells[0].count)
    }

    @Test
    fun `empty grid has no bounds`() {
        val plan = LifetimeDensity.plan(GeoBounds(31.0, 32.0, 121.0, 122.0))

        assertTrue(LifetimeDensity.grid(emptyList(), plan).cells.isEmpty())
        assertNull(LifetimeDensity.boundsOf(emptyList(), plan))
    }

    @Test
    fun `bounds cover half a cell around the outermost centres`() {
        val plan = DensityPlan(cellMeters = 140.0, latStep = 0.001, lonStep = 0.001)
        val bounds =
            LifetimeDensity.boundsOf(
                listOf(
                    GridCellCount(row = 10, col = 20, count = 1),
                    GridCellCount(row = 12, col = 25, count = 2),
                ),
                plan,
            )

        // 行号是格子中心：10 号格占 0.0095–0.0105，12 号格占 0.0115–0.0125。
        assertEquals(0.0095, bounds?.minLatitude ?: 0.0, 1e-9)
        assertEquals(0.0125, bounds?.maxLatitude ?: 0.0, 1e-9)
        assertEquals(0.0195, bounds?.minLongitude ?: 0.0, 1e-9)
        assertEquals(0.0255, bounds?.maxLongitude ?: 0.0, 1e-9)
    }
}
