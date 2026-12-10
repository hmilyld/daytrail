package com.hmilyld.daytrail.location

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 看门狗的两条约束：
 *
 * 1. **问题状态变化才回调**——每轮都写一次状态会让界面无谓重组，日志也会被刷满；
 * 2. **节拍跟着档位走**——休眠时放宽到 5 分钟，因为那段时间 `FixSilence`
 *    整体抑制，每分钟醒一次只为读一次定位开关（AGENTS 4.48）。
 */
class RecordingWatchdogTest {
    @Test
    fun `问题状态变化时才回调`() =
        runTest {
            var probe: LocationFailureReason? = null
            var reported: LocationFailureReason? = null
            val changes = mutableListOf<LocationFailureReason?>()

            val watchdog =
                RecordingWatchdog(
                    scope = backgroundScope,
                    probeIssue = { probe },
                    reportedIssue = { reported },
                    silentMs = { 0L },
                    sleeping = { false },
                    onIssueChanged = {
                        changes += it
                        reported = it
                    },
                    onSilence = {},
                    tickMs = 60_000L,
                )

            watchdog.start()

            probe = LocationFailureReason.PERMISSION_DENIED
            advanceTimeBy(60_001)
            runCurrent()

            // 状态没变：不该再回调
            advanceTimeBy(120_000)
            runCurrent()

            probe = null
            advanceTimeBy(60_000)
            runCurrent()

            assertEquals(
                listOf(LocationFailureReason.PERMISSION_DENIED, null),
                changes,
            )
        }

    @Test
    fun `休眠时按 5 分钟节拍检查`() =
        runTest {
            var checks = 0
            val watchdog =
                RecordingWatchdog(
                    scope = backgroundScope,
                    probeIssue = { null },
                    reportedIssue = { null },
                    silentMs = { 0L },
                    sleeping = { true },
                    onIssueChanged = {},
                    onSilence = { checks++ },
                    tickMs = 60_000L,
                    idleTickMs = 300_000L,
                )

            watchdog.start()

            advanceTimeBy(299_999)
            runCurrent()
            assertEquals("休眠下 5 分钟内不该醒", 0, checks)

            advanceTimeBy(2)
            runCurrent()
            assertEquals(1, checks)
        }

    @Test
    fun `每轮都转发静默判定`() =
        runTest {
            var silent = 0L
            val decisions = mutableListOf<FixSilence.Decision>()
            val watchdog =
                RecordingWatchdog(
                    scope = backgroundScope,
                    probeIssue = { null },
                    reportedIssue = { null },
                    silentMs = { silent },
                    sleeping = { false },
                    onIssueChanged = {},
                    onSilence = { decisions += it },
                    tickMs = 60_000L,
                )

            watchdog.start()

            silent = FixSilence.STALE_AFTER_MS + 1
            advanceTimeBy(60_001)
            runCurrent()

            assertEquals(1, decisions.size)
            assertEquals(true, decisions.single().markStale)
        }
}
