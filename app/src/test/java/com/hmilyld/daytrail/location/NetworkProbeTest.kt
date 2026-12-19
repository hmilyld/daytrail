package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.core.GeoPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 网络探针的四个护栏与两个结局。
 *
 * 这些都是「误判一次就白烧一次定位」的地方：电梯里 WiFi 反复掉线、
 * 人还在楼下、已经在开车、正在 WiFi 停放——四种情况都不该触发探针。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkProbeTest {
    @Test
    fun `还在原地只开守候窗口，不唤醒`() =
        runTest {
            val home = GeoPoint(31.2304, 121.4737)
            val tempo = stillTempo()
            val source = FakeSource(fix(home))
            val events = MutableSharedFlow<NetworkTransport>(extraBufferCapacity = 4)
            var settled = 0

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { listOf(home) },
                    onFix = {},
                    onSettled = { settled++ },
                    log = { _, _ -> },
                    now = { 1_000_000L },
                )
            probe.start(backgroundScope, events) { NetworkTransport.CELLULAR }
            runCurrent()

            events.tryEmit(NetworkTransport.CELLULAR)
            advanceTimeBy(60_001)
            runCurrent()

            assertEquals(1, source.onceCount)
            assertEquals("在原地不该唤醒，保持静止档", TempoTier.STILL, tempo.tier)
            assertEquals(1, settled)
        }

    @Test
    fun `离开了按出发处理`() =
        runTest {
            val home = GeoPoint(31.2304, 121.4737)
            // 五公里外：超过 PlaceProbe 的 200 米阈值
            val away = GeoPoint(31.2754, 121.4737)
            val tempo = stillTempo()
            val source = FakeSource(fix(away))
            val events = MutableSharedFlow<NetworkTransport>(extraBufferCapacity = 4)

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { listOf(home) },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    now = { 1_000_000L },
                )
            probe.start(backgroundScope, events) { NetworkTransport.CELLULAR }
            runCurrent()

            events.tryEmit(NetworkTransport.CELLULAR)
            advanceTimeBy(60_001)
            runCurrent()

            assertEquals("离开已知地点要唤醒", TempoTier.MOVING, tempo.tier)
        }

    @Test
    fun `冷却期内不重复探测`() =
        runTest {
            val home = GeoPoint(31.2304, 121.4737)
            val tempo = stillTempo()
            val source = FakeSource(fix(home))
            val events = MutableSharedFlow<NetworkTransport>(extraBufferCapacity = 4)
            var now = 1_000_000L

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { listOf(home) },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    now = { now },
                )
            probe.start(backgroundScope, events) { NetworkTransport.CELLULAR }
            runCurrent()

            repeat(3) {
                events.tryEmit(NetworkTransport.CELLULAR)
                advanceTimeBy(60_001)
                runCurrent()
            }

            assertEquals("5 分钟内只探一次", 1, source.onceCount)

            now += 5 * 60_000
            events.tryEmit(NetworkTransport.CELLULAR)
            advanceTimeBy(60_001)
            runCurrent()

            assertEquals("冷却结束后可以再探", 2, source.onceCount)
        }

    @Test
    fun `已经在移动时不探`() =
        runTest {
            val tempo = SamplingTempo(SamplingProfiles.defaultTempo())
            // 默认档位就是 MOVING：已经在密集采样，没必要再为网络切换烧一次定位
            val source = FakeSource(fix(GeoPoint(31.2304, 121.4737)))
            val events = MutableSharedFlow<NetworkTransport>(extraBufferCapacity = 4)

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { emptyList() },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    now = { 1_000_000L },
                )
            probe.start(backgroundScope, events) { NetworkTransport.CELLULAR }
            runCurrent()

            events.tryEmit(NetworkTransport.CELLULAR)
            advanceTimeBy(60_001)
            runCurrent()

            assertEquals(0, source.onceCount)
        }

    @Test
    fun `停放中不探`() =
        runTest {
            val home = GeoPoint(31.2304, 121.4737)
            val tempo = stillTempo()
            val source = FakeSource(fix(home))
            val events = MutableSharedFlow<NetworkTransport>(extraBufferCapacity = 4)

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { listOf(home) },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    parked = { true },
                    now = { 1_000_000L },
                )
            probe.start(backgroundScope, events) { NetworkTransport.CELLULAR }
            runCurrent()

            events.tryEmit(NetworkTransport.CELLULAR)
            advanceTimeBy(60_001)
            runCurrent()

            // 从蜂窝切到 WiFi 后第 60 秒，探针与停放同时到点；不挡住就会在
            // 刚进停放时白烧 20 秒 GPS，还会用 onSettled 把通知改回「已记录」。
            assertEquals("停放是零定位，网络事件不能把它打破", 0, source.onceCount)
        }

    @Test
    fun `事件到达时正在停放则忽略，不会在退出后补探`() =
        runTest {
            val home = GeoPoint(31.2304, 121.4737)
            val tempo = stillTempo()
            val source = FakeSource(fix(home))
            val events = MutableSharedFlow<NetworkTransport>(extraBufferCapacity = 4)
            var parked = true

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { listOf(home) },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    parked = { parked },
                    now = { 1_000_000L },
                )
            probe.start(backgroundScope, events) { NetworkTransport.CELLULAR }
            runCurrent()

            // 停放中到达的网络事件：直接忽略，不排队等待 60 秒
            events.tryEmit(NetworkTransport.CELLULAR)
            runCurrent()

            // 60 秒内退出停放（真实流程里 exitParking 自己会 probeNow）
            parked = false
            advanceTimeBy(60_001)
            runCurrent()

            assertEquals("事件到达时正在停放，退出后不该再补探", 0, source.onceCount)
        }

    @Test
    fun `解除停放主动探一次`() =
        runTest {
            val home = GeoPoint(31.2304, 121.4737)
            // 五公里外：超过 PlaceProbe 的 200 米阈值
            val away = GeoPoint(31.2754, 121.4737)
            val tempo = stillTempo()
            val source = FakeSource(fix(away))

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { listOf(home) },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    parked = { false },
                    now = { 1_000_000L },
                )

            probe.probeNow()

            assertEquals(1, source.onceCount)
            assertEquals("探针结果按出发处理", TempoTier.MOVING, tempo.tier)
        }

    @Test
    fun `停放中 probeNow 也不探`() =
        runTest {
            val tempo = stillTempo()
            val source = FakeSource(fix(GeoPoint(31.2304, 121.4737)))

            val probe =
                NetworkProbe(
                    source = source,
                    tempo = tempo,
                    knownPlaces = { emptyList() },
                    onFix = {},
                    onSettled = {},
                    log = { _, _ -> },
                    parked = { true },
                    now = { 1_000_000L },
                )

            probe.probeNow()

            assertEquals(0, source.onceCount)
        }

    /**
     * 把节奏推进到「静止档」：同一点、速度 0。
     *
     * 必须走两步：降档有 5 分钟延迟（AGENTS 4.23），单次 observe 只会挂上
     * 「降档候选」，不会立刻生效。
     */
    private fun stillTempo(): SamplingTempo {
        val tempo = SamplingTempo(SamplingProfiles.defaultTempo())
        val point = GeoPoint(31.2304, 121.4737)
        tempo.observe(previous = TempoSample(0L, point), sample = TempoSample(60_000L, point))
        tempo.observe(previous = TempoSample(60_000L, point), sample = TempoSample(420_000L, point))
        assertEquals(TempoTier.STILL, tempo.tier)
        return tempo
    }

    private fun fix(point: GeoPoint) =
        LocationFix(
            timestampMs = 1_000_000L,
            point = point,
            accuracyMeters = 5f,
            speedMps = null,
            bearingDegrees = null,
            isMock = false,
            coordinateSystem = CoordinateSystem.GCJ02,
        )

    private class FakeSource(
        private val fix: LocationFix?,
    ) : LocationSource {
        var onceCount = 0

        override suspend fun requestOnce(
            highAccuracy: Boolean,
            timeoutMs: Long,
        ): LocationFix? {
            onceCount++
            return fix
        }

        override fun updates(intervalMs: Long) = error("探针不该走常驻订阅")

        override fun release() = Unit
    }
}
