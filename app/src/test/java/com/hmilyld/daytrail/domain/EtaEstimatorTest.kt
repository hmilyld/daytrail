package com.hmilyld.daytrail.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EtaEstimatorTest {
    private fun minutesOrNull(
        distance: Double,
        speed: Double = EtaEstimator.FALLBACK_SPEED_MPS,
    ): Int? = EtaEstimator.minutes(distance, speed)

    @Test
    fun `near home returns zero minutes`() {
        assertEquals(0, minutesOrNull(EtaEstimator.NEAR_METERS) ?: -1)
        assertEquals(0, minutesOrNull(50.0) ?: -1)
    }

    @Test
    fun `far away omits the minute count`() {
        assertNull(minutesOrNull(EtaEstimator.FAR_METERS + 1))
    }

    @Test
    fun `minutes round up`() {
        // 6000 米 ÷ 8.3 m/s ≈ 12.05 分钟 → 13
        assertEquals(13, minutesOrNull(6000.0, 8.3) ?: -1)
    }

    @Test
    fun `at least one minute above the near threshold`() {
        assertEquals(1, minutesOrNull(201.0, 16.7) ?: -1)
    }

    @Test
    fun `absurdly slow speed is clamped up`() {
        // 0.1 m/s 会让 6 公里变成 1000 分钟，夹到 3.6 km/h 之后才像个数字
        assertEquals(100, minutesOrNull(6000.0, 0.1) ?: -1)
    }

    @Test
    fun `walking speed is not clamped away`() {
        // 1.3 m/s ≈ 4.7 km/h，步行回家时不该被抬到驾车速度
        assertEquals(52, minutesOrNull(4000.0, 1.3) ?: -1)
    }

    @Test
    fun `invalid speed falls back to driving`() {
        assertEquals(
            EtaEstimator.minutes(6000.0),
            EtaEstimator.minutes(6000.0, Double.NaN),
        )
    }

    @Test
    fun `negative distance returns null`() {
        assertNull(minutesOrNull(-1.0))
    }

    @Test
    fun `average speed needs both inputs`() {
        assertNull(EtaEstimator.averageSpeed(0.0, 60_000L))
        assertNull(EtaEstimator.averageSpeed(1000.0, 0L))
        assertEquals(5.0, EtaEstimator.averageSpeed(1000.0, 200_000L)!!, 0.001)
    }
}
