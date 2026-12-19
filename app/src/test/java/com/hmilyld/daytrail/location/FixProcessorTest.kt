package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.core.GeoPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 定位结果的编排：坐标系转换、过滤、节奏判定三者的顺序。
 *
 * 这里钉住的是一条**曾经漏掉的约束**：被 `PointFilter` 丢掉的点不能参与节奏判定。
 * 实测后果是一次 GPS 跳变（约 900 km/h）就能把采样切到驾车档并持续 5 分钟，
 * 而这条约束本来就写在 [SamplingTempo.observe] 的文档里。
 */
class FixProcessorTest {
    @Test
    fun `被丢弃的跳变点不得改变档位`() =
        runTest {
            val tempo = SamplingTempo(SamplingProfiles.defaultTempo())
            val processor = FixProcessor(TrackRecorder(FakeTrackRepository(), this), tempo)

            processor.onFix(fixAt(T0, LAT, LON))
            // 20 秒后出现在 5 公里外：PointFilter 判 TELEPORT（约 900 km/h）。
            // 若拿它算速度，升档立即生效，档位会当场变成 DRIVING。
            val jumped = processor.onFix(fixAt(T0 + 20_000, LAT + 0.045, LON))!!

            assertFalse("跳变点应当被过滤器丢掉", jumped.accepted)
            assertEquals(TempoTier.MOVING, jumped.tier)
        }

    @Test
    fun `正常移动会切到驾车档`() =
        runTest {
            val tempo = SamplingTempo(SamplingProfiles.defaultTempo())
            val processor = FixProcessor(TrackRecorder(FakeTrackRepository(), this), tempo)

            processor.onFix(fixAt(T0, LAT, LON))
            // 60 秒走 300 米，约 5 m/s，高于驾车阈值 4 m/s
            val moved = processor.onFix(fixAt(T0 + 60_000, LAT + 0.0027, LON))!!

            assertTrue("普通移动点必须入库", moved.accepted)
            assertEquals(TempoTier.DRIVING, moved.tier)
        }

    @Test
    fun `错误码非零的结果直接忽略`() =
        runTest {
            val tempo = SamplingTempo(SamplingProfiles.defaultTempo())
            val processor = FixProcessor(TrackRecorder(FakeTrackRepository(), this), tempo)

            val failed = processor.onFix(fixAt(T0, LAT, LON).copy(errorCode = 4))

            assertNull(failed)
        }

    @Test
    fun `已知地点内会缩短进入休眠所需的时间`() =
        runTest {
            val tempo = SamplingTempo(SamplingProfiles.defaultTempo())
            val home = GeoPoint(LAT, LON)
            val processor =
                FixProcessor(
                    TrackRecorder(FakeTrackRepository(), this),
                    tempo,
                    knownPlaces = { listOf(home) },
                )

            processor.onFix(fixAt(T0, LAT, LON))
            val still = processor.onFix(fixAt(T0 + 16 * 60_000, LAT, LON))!!

            assertTrue("在已知地点内的静止点必须入库", still.accepted)
            assertTrue("应当报告在已知地点内", still.insideKnownPlace)
            assertEquals("静止 16 分钟足够在地点内进入休眠", TempoTier.SLEEP, still.tier)
        }

    /**
     * 夹具直接用 GCJ-02。
     *
     * `FixProcessor` 会把 WGS-84 转成 GCJ-02（国内偏移约 500 米），
     * 用 WGS-84 造点会让「已知地点 120 米内」这类几何断言变得难以阅读。
     * 转换本身有 `LocationFixTransformTest` 覆盖，这里只关心编排顺序。
     */
    private fun fixAt(
        timestampMs: Long,
        latitude: Double,
        longitude: Double,
    ): LocationFix =
        LocationFix(
            timestampMs = timestampMs,
            point = GeoPoint(latitude, longitude),
            accuracyMeters = 5f,
            speedMps = null,
            bearingDegrees = null,
            isMock = false,
            coordinateSystem = CoordinateSystem.GCJ02,
        )

    private companion object {
        /** 固定时间基准：2026-12-10 08:00 UTC+8。 */
        const val T0 = 1_796_865_600_000L
        const val LAT = 31.2304
        const val LON = 121.4737
    }
}
