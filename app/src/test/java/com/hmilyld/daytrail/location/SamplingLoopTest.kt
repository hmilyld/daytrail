package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.core.GeoPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 采样循环的三条硬约束（都踩过坑，见 AGENTS 4.43 / 4.30）：
 *
 * 1. **一条常驻订阅**，不是每轮 request + remove；
 * 2. 档位变了才重新注册，同值不重注册；
 * 3. 订阅本身失败要重试，不能退出。
 *
 * 另外覆盖 WiFi 停放的悬挂：置 0 要取消订阅，恢复要重新注册，
 * 悬挂期间 `refresh()` 不能把订阅带回来。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SamplingLoopTest {
    @Test
    fun `启动时先取一个点，再按间隔订阅`() =
        runTest {
            val source = FakeSource()
            val fixes = mutableListOf<LocationFix>()
            val loop =
                SamplingLoop(
                    source = source,
                    scope = backgroundScope,
                    nextIntervalMs = { 60_000L },
                    onFix = { fixes += it },
                )

            loop.start()
            runCurrent()

            assertEquals("会话首个点必须先主动取一次", 1, source.onceCount)
            assertEquals(listOf(60_000L), source.subscribedIntervals)
            assertTrue("首个点与订阅回调都要进 onFix", fixes.size >= 2)
        }

    @Test
    fun `换档重新订阅，同值不重订阅`() =
        runTest {
            var interval = 60_000L
            val source = FakeSource()
            val loop =
                SamplingLoop(
                    source = source,
                    scope = backgroundScope,
                    nextIntervalMs = { interval },
                    onFix = {},
                )

            loop.start()
            runCurrent()
            assertEquals(listOf(60_000L), source.subscribedIntervals)

            interval = 120_000L
            loop.refresh()
            runCurrent()
            assertEquals("换档要重新注册", listOf(60_000L, 120_000L), source.subscribedIntervals)

            loop.refresh()
            runCurrent()
            assertEquals("同值不该重复注册", 2, source.subscribedIntervals.size)
        }

    @Test
    fun `订阅失败后按退避重试，不退出`() =
        runTest {
            val source = FakeSource(failuresBeforeSuccess = 1)
            val failures = mutableListOf<Throwable>()
            val loop =
                SamplingLoop(
                    source = source,
                    scope = backgroundScope,
                    nextIntervalMs = { 60_000L },
                    onFix = {},
                    retryDelayMs = 30_000L,
                    onSubscribeFailure = { failures += it },
                )

            loop.start()
            runCurrent()
            assertEquals(1, failures.size)
            assertEquals("失败时只有第一次订阅", 1, source.subscribedIntervals.size)

            advanceTimeBy(30_000)
            runCurrent()

            assertEquals("退避之后要重新订阅", 2, source.subscribedIntervals.size)
        }

    @Test
    fun `重复 start 不会叠加第二个循环`() =
        runTest {
            val source = FakeSource()
            val loop =
                SamplingLoop(
                    source = source,
                    scope = backgroundScope,
                    nextIntervalMs = { 60_000L },
                    onFix = {},
                )

            loop.start()
            runCurrent()
            loop.start()
            runCurrent()

            assertEquals(1, source.onceCount)
            assertEquals(1, source.subscribedIntervals.size)
        }

    @Test
    fun `悬挂会取消订阅，恢复后重新注册`() =
        runTest {
            val source = FakeSource()
            val loop =
                SamplingLoop(
                    source = source,
                    scope = backgroundScope,
                    nextIntervalMs = { 60_000L },
                    onFix = {},
                )

            loop.start()
            runCurrent()
            assertEquals(listOf(60_000L), source.subscribedIntervals)

            loop.suspendUpdates()
            runCurrent()

            assertEquals("悬挂必须移除 LocationManager 的 listener", 1, source.cancelledCount)

            loop.resumeUpdates()
            runCurrent()

            assertEquals(
                "恢复后用当前档位重新注册",
                listOf(60_000L, 60_000L),
                source.subscribedIntervals,
            )
        }

    @Test
    fun `悬挂期间改档位不会恢复订阅`() =
        runTest {
            var interval = 60_000L
            val source = FakeSource()
            val loop =
                SamplingLoop(
                    source = source,
                    scope = backgroundScope,
                    nextIntervalMs = { interval },
                    onFix = {},
                )

            loop.start()
            runCurrent()
            loop.suspendUpdates()
            runCurrent()

            // applyTier / 运动唤醒 / 探针收尾都会调 refresh，停放中不能让它把订阅带回来
            interval = 120_000L
            loop.refresh()
            runCurrent()

            assertEquals("悬挂期间 refresh 必须无效", 1, source.subscribedIntervals.size)

            loop.resumeUpdates()
            runCurrent()

            assertEquals(listOf(60_000L, 120_000L), source.subscribedIntervals)
        }

    private fun fix(offsetMs: Long) =
        LocationFix(
            timestampMs = 1_796_865_600_000L + offsetMs,
            point = GeoPoint(31.2304, 121.4737),
            accuracyMeters = 5f,
            speedMps = null,
            bearingDegrees = null,
            isMock = false,
            coordinateSystem = CoordinateSystem.GCJ02,
        )

    /**
     * 假的定位源：记录每次订阅的间隔，`updates` 发一个点后挂起（模拟常驻订阅）。
     */
    private inner class FakeSource(
        private val failuresBeforeSuccess: Int = 0,
    ) : LocationSource {
        val subscribedIntervals = mutableListOf<Long>()
        var onceCount = 0
        var cancelledCount = 0
        private var updatesCalls = 0

        override suspend fun requestOnce(
            highAccuracy: Boolean,
            timeoutMs: Long,
        ): LocationFix {
            onceCount++
            return fix(-1)
        }

        override fun updates(intervalMs: Long): Flow<LocationFix> {
            subscribedIntervals += intervalMs
            updatesCalls++
            if (updatesCalls <= failuresBeforeSuccess) {
                return flow { throw IllegalStateException("provider 被关掉") }
            }
            return flow {
                try {
                    emit(fix(intervalMs))
                    awaitCancellation()
                } finally {
                    cancelledCount++
                }
            }
        }

        override fun release() = Unit
    }
}
