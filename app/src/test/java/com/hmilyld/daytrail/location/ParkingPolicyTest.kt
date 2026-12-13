package com.hmilyld.daytrail.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 停放状态机的稳定期、开关与时钟回拨。
 *
 * 每条都对应一类真实误判：
 * - 电梯、地库、mesh 换 AP 造成短时掉线；
 * - 用户中途关掉开关；
 * - 系统时间被往回调。
 */
class ParkingPolicyTest {
    private val settle = ParkingPolicy.SETTLE_MS

    @Test
    fun `connecting for less than the settle window does not park`() {
        val policy = ParkingPolicy()

        assertEquals(ParkingAction.NONE, policy.observe(true, true, 0L))
        assertEquals(ParkingAction.NONE, policy.observe(true, true, settle - 1))

        assertFalse(policy.isParked)
    }

    @Test
    fun `connecting for the full settle window parks`() {
        val policy = ParkingPolicy()

        policy.observe(true, true, 0L)

        assertEquals(ParkingAction.PARK, policy.observe(true, true, settle))
        assertTrue(policy.isParked)
    }

    @Test
    fun `disconnecting for less than the settle window does not resume`() {
        val policy = ParkingPolicy()
        policy.observe(true, true, 0L)
        policy.observe(true, true, settle)

        assertEquals(ParkingAction.NONE, policy.observe(false, true, settle))
        assertEquals(ParkingAction.NONE, policy.observe(false, true, settle + settle - 1))
        assertTrue(policy.isParked)
    }

    @Test
    fun `disconnecting for the full settle window resumes`() {
        val policy = ParkingPolicy()
        policy.observe(true, true, 0L)
        policy.observe(true, true, settle)
        policy.observe(false, true, settle)

        assertEquals(ParkingAction.UNPARK, policy.observe(false, true, settle + settle))
        assertFalse(policy.isParked)
    }

    @Test
    fun `a reversal inside the window restarts the countdown`() {
        val policy = ParkingPolicy()
        policy.observe(true, true, 0L)

        // 30 秒后掉线：清零
        assertEquals(ParkingAction.NONE, policy.observe(false, true, 30_000L))
        // 又连上：从此刻重新计时，而不是接着 30 秒之前算
        assertEquals(ParkingAction.NONE, policy.observe(true, true, 40_000L))
        assertEquals(ParkingAction.NONE, policy.observe(true, true, 40_000L + settle - 1))
        assertEquals(ParkingAction.PARK, policy.observe(true, true, 40_000L + settle))
    }

    @Test
    fun `turning the switch off unparks immediately`() {
        val policy = ParkingPolicy()
        policy.observe(true, true, 0L)
        policy.observe(true, true, settle)
        assertTrue(policy.isParked)

        assertEquals(ParkingAction.UNPARK, policy.observe(true, false, settle + 1))
        assertFalse(policy.isParked)
    }

    @Test
    fun `turning the switch off while recording does nothing`() {
        val policy = ParkingPolicy()

        assertEquals(ParkingAction.NONE, policy.observe(true, false, 0L))
        assertEquals(ParkingAction.NONE, policy.observe(true, false, settle))

        assertFalse(policy.isParked)
    }

    @Test
    fun `a clock going backwards restarts the countdown`() {
        val policy = ParkingPolicy()
        policy.observe(true, true, 1_000_000L)

        // 系统时间被往回调：不能把负数当成「已经等满」
        assertEquals(ParkingAction.NONE, policy.observe(true, true, 500_000L))
        assertEquals(ParkingAction.NONE, policy.observe(true, true, 500_000L + settle - 1))
        assertEquals(ParkingAction.PARK, policy.observe(true, true, 500_000L + settle))
    }

    @Test
    fun `reset forgets the parked state`() {
        val policy = ParkingPolicy()
        policy.observe(true, true, 0L)
        policy.observe(true, true, settle)

        policy.reset()

        assertFalse(policy.isParked)
        // 重置后即使还连着 WiFi，也要重新等满一个稳定期
        assertEquals(ParkingAction.NONE, policy.observe(true, true, settle + 1))
    }
}
