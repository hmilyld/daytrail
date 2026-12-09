package com.hmilyld.daytrail.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupPlanTest {
    private val day = AutoBackupPlan.DAY_MS

    @Test
    fun `never backed up is due`() {
        assertEquals(
            AutoBackupPlan.Verdict.Due,
            AutoBackupPlan.isDue(
                nowMs = 1_000_000L,
                lastSuccessAtMs = 0L,
                lastAttemptAtMs = 0L,
                intervalDays = 1,
            ),
        )
    }

    @Test
    fun `exactly at interval is due`() {
        val last = 1_700_000_000_000L
        assertEquals(
            AutoBackupPlan.Verdict.Due,
            AutoBackupPlan.isDue(last + day, last, 0L, 1),
        )
    }

    @Test
    fun `one millisecond before interval is not due`() {
        val last = 1_700_000_000_000L
        val verdict = AutoBackupPlan.isDue(last + day - 1, last, 0L, 1)
        assertTrue(verdict is AutoBackupPlan.Verdict.NotYet)
        assertEquals(last + day, (verdict as AutoBackupPlan.Verdict.NotYet).nextAttemptAtMs)
    }

    @Test
    fun `three day interval waits three days`() {
        val last = 1_700_000_000_000L
        assertTrue(
            AutoBackupPlan.isDue(last + 2 * day, last, 0L, 3) is AutoBackupPlan.Verdict.NotYet,
        )
        assertEquals(AutoBackupPlan.Verdict.Due, AutoBackupPlan.isDue(last + 3 * day, last, 0L, 3))
    }

    @Test
    fun `recent failure is throttled even when schedule is due`() {
        val last = 1_700_000_000_000L
        val now = last + 2 * day
        val attempt = now - 5 * 60 * 1000

        val verdict = AutoBackupPlan.isDue(now, last, attempt, 1)
        assertTrue(verdict is AutoBackupPlan.Verdict.NotYet)
        assertEquals(
            attempt + AutoBackupPlan.RETRY_DELAY_MS,
            (verdict as AutoBackupPlan.Verdict.NotYet).nextAttemptAtMs,
        )
    }

    @Test
    fun `failure throttle expires`() {
        val last = 1_700_000_000_000L
        val now = last + 2 * day
        val attempt = now - AutoBackupPlan.RETRY_DELAY_MS
        assertEquals(AutoBackupPlan.Verdict.Due, AutoBackupPlan.isDue(now, last, attempt, 1))
    }

    @Test
    fun `first attempt failure is also throttled`() {
        val now = 1_700_000_000_000L
        val attempt = now - 60_000L
        val verdict = AutoBackupPlan.isDue(now, 0L, attempt, 1)
        assertTrue(verdict is AutoBackupPlan.Verdict.NotYet)
    }

    @Test
    fun `clock moved backwards is due`() {
        val last = 1_700_000_000_000L
        assertEquals(AutoBackupPlan.Verdict.Due, AutoBackupPlan.isDue(last - day, last, 0L, 7))
    }

    @Test
    fun `retry delay does not scale with interval`() {
        assertEquals(6L * 60 * 60 * 1000, AutoBackupPlan.RETRY_DELAY_MS)

        // 两周一次的档位失败后也只等 6 小时：故障通常可恢复，不该等到下个周期。
        val last = 1_700_000_000_000L
        val now = last + 30 * day
        val attempt = now - 60 * 60 * 1000
        val verdict = AutoBackupPlan.isDue(now, last, attempt, 14)
        assertTrue(verdict is AutoBackupPlan.Verdict.NotYet)
        assertEquals(
            attempt + AutoBackupPlan.RETRY_DELAY_MS,
            (verdict as AutoBackupPlan.Verdict.NotYet).nextAttemptAtMs,
        )
    }

    @Test
    fun `interval is clamped to supported range`() {
        assertEquals(day, AutoBackupPlan.intervalMs(0))
        assertEquals(14 * day, AutoBackupPlan.intervalMs(99))
    }

    @Test
    fun `next run uses success time`() {
        val last = 1_700_000_000_000L
        assertEquals(0L, AutoBackupPlan.nextRunAtMs(0L, 7))
        assertEquals(last + 7 * day, AutoBackupPlan.nextRunAtMs(last, 7))
    }
}
