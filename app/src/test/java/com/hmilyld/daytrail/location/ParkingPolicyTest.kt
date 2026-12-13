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
 *
 * 注意 [ParkingPolicy.observe] 只负责开始计时，翻转在 [ParkingPolicy.settle]。
 * 这是 0.14.0 的真实 bug：流上只有一次状态变化，如果指望 observe 再被调一次，
 * 停放永远不会发生。
 */
class ParkingPolicyTest {
    private val settle = ParkingPolicy.SETTLE_MS

    @Test
    fun `observing without settling never parks`() {
        val policy = ParkingPolicy()

        assertEquals(ParkingAction.NONE, policy.observe(true, true, 0L))

        assertFalse("翻转必须由 settle 触发", policy.isParked)
    }

    @Test
    fun `connecting for less than the settle window does not park`() {
        val policy = ParkingPolicy()

        assertEquals(ParkingAction.NONE, policy.observe(true, true, 0L))
        assertEquals(ParkingAction.NONE, policy.settle(settle - 1))

        assertFalse(policy.isParked)
    }

    @Test
    fun `connecting for the full settle window parks`() {
        val policy = ParkingPolicy()

        policy.observe(true, true, 0L)

        assertEquals(ParkingAction.PARK, policy.settle(settle))
        assertTrue(policy.isParked)
    }

    @Test
    fun `disconnecting for less than the settle window does not resume`() {
        val policy = parkedPolicy()

        assertEquals(ParkingAction.NONE, policy.observe(false, true, settle))
        assertEquals(ParkingAction.NONE, policy.settle(settle + settle - 1))

        assertTrue(policy.isParked)
    }

    @Test
    fun `disconnecting for the full settle window resumes`() {
        val policy = parkedPolicy()

        policy.observe(false, true, settle)

        assertEquals(ParkingAction.UNPARK, policy.settle(settle + settle))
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
        assertEquals(ParkingAction.NONE, policy.settle(40_000L + settle - 1))
        assertEquals(ParkingAction.PARK, policy.settle(40_000L + settle))
    }

    @Test
    fun `turning the switch off unparks immediately`() {
        val policy = parkedPolicy()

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
        assertEquals(ParkingAction.NONE, policy.settle(500_000L + settle - 1))
        assertEquals(ParkingAction.PARK, policy.settle(500_000L + settle))
    }

    @Test
    fun `settle without a pending change does nothing`() {
        val policy = ParkingPolicy()

        assertEquals(ParkingAction.NONE, policy.settle(0L))
    }

    @Test
    fun `reset forgets the parked state`() {
        val policy = parkedPolicy()

        policy.reset()

        assertFalse(policy.isParked)
        // 重置后即使还连着 WiFi，也要重新等满一个稳定期
        assertEquals(ParkingAction.NONE, policy.observe(true, true, settle + 1))
        assertEquals(ParkingAction.NONE, policy.settle(settle + 1))
    }

    /** 先进入停放，方便验证退出路径。 */
    private fun parkedPolicy(): ParkingPolicy {
        val policy = ParkingPolicy()
        policy.observe(true, true, 0L)
        assertEquals(ParkingAction.PARK, policy.settle(settle))
        return policy
    }
}
