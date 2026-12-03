package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackPlaybackTest {
    private fun sample(
        tsMs: Long,
        lat: Double = 31.0,
        lon: Double = 121.0,
    ): PlaybackSample = PlaybackSample(tsMs, GeoPoint(lat, lon))

    private fun span(
        startMs: Long,
        endMs: Long,
        points: List<PlaybackSample>,
    ): PlaybackSpan = PlaybackSpan(startMs, endMs, points)

    // ---- 切段 ----

    @Test
    fun `spans splits at gap end`() {
        val samples =
            listOf(
                sample(0L),
                sample(1_000L),
                sample(7_200_000L),
                sample(7_201_000L),
            )

        val spans = TrackPlayback.spans(samples, listOf(PlaybackGap(1_000L, 7_200_000L)))

        assertEquals(2, spans.size)
        assertEquals(listOf(0L, 1_000L), spans[0].samples.map { it.tsMs })
        assertEquals(listOf(7_200_000L, 7_201_000L), spans[1].samples.map { it.tsMs })
    }

    @Test
    fun `spans with no gaps is one span`() {
        val samples = listOf(sample(0L), sample(1_000L), sample(2_000L))

        val spans = TrackPlayback.spans(samples, emptyList())

        assertEquals(1, spans.size)
        assertEquals(0L, spans[0].startMs)
        assertEquals(2_000L, spans[0].endMs)
    }

    @Test
    fun `spans ignores gap after last sample`() {
        val samples = listOf(sample(0L), sample(1_000L))

        val spans = TrackPlayback.spans(samples, listOf(PlaybackGap(1_000L, 9_000L)))

        assertEquals(1, spans.size)
    }

    @Test
    fun `spans of empty samples is empty`() {
        assertTrue(TrackPlayback.spans(emptyList(), emptyList()).isEmpty())
    }

    // ---- 总时长与倍速 ----

    @Test
    fun `timeline duration includes gap pause`() {
        val spans =
            listOf(
                span(0L, 1_000L, listOf(sample(0L), sample(1_000L))),
                span(2_000L, 3_000L, listOf(sample(2_000L), sample(3_000L))),
            )

        val timeline = TrackPlayback.timeline(spans, 1.0)

        assertEquals(2_000L + TrackPlayback.GAP_PAUSE_MS, timeline.durationMs)
    }

    @Test
    fun `speed two halves the span duration`() {
        val spans = listOf(span(0L, 4_000L, listOf(sample(0L), sample(4_000L))))

        assertEquals(4_000L, TrackPlayback.timeline(spans, 1.0).durationMs)
        assertEquals(2_000L, TrackPlayback.timeline(spans, 2.0).durationMs)
    }

    @Test
    fun `single sample span is still visible`() {
        val spans = listOf(span(0L, 0L, listOf(sample(0L))))

        assertEquals(
            TrackPlayback.MIN_SPAN_DISPLAY_MS,
            TrackPlayback.timeline(spans, 1.0).durationMs,
        )
    }

    @Test
    fun `auto speed has no eight times cap`() {
        val spans =
            listOf(span(0L, 10 * 60 * 60_000L, listOf(sample(0L), sample(10 * 60 * 60_000L))))

        val speed = TrackPlayback.autoSpeed(spans)

        assertTrue("speed=$speed", speed > 100.0)
        val timeline = TrackPlayback.timeline(spans, speed)
        assertTrue(
            "duration=${timeline.durationMs}",
            timeline.durationMs in 39_000L..41_000L,
        )
    }

    @Test
    fun `auto speed never goes below one`() {
        val spans = listOf(span(0L, 100L, listOf(sample(0L), sample(100L))))

        assertEquals(TrackPlayback.MIN_SPEED, TrackPlayback.autoSpeed(spans), 1e-9)
    }

    @Test
    fun `auto speed of empty spans is one`() {
        assertEquals(TrackPlayback.MIN_SPEED, TrackPlayback.autoSpeed(emptyList()), 1e-9)
    }

    // ---- 插值与边界 ----

    @Test
    fun `frame interpolates between samples by real time`() {
        val spans =
            listOf(
                span(
                    0L,
                    1_000L,
                    listOf(sample(0L, 31.0, 121.0), sample(1_000L, 31.001, 121.002)),
                ),
            )
        val timeline = TrackPlayback.timeline(spans, 1.0)

        val frame = timeline.frameAt(500L)!!

        assertEquals(31.0005, frame.point.latitude, 1e-9)
        assertEquals(121.001, frame.point.longitude, 1e-9)
        assertEquals(500L, frame.tsMs)
        assertFalse(frame.inGap)
    }

    @Test
    fun `frames advance monotonically instead of looping back`() {
        val samples =
            listOf(
                sample(0L, 31.0, 121.0),
                sample(1_000L, 31.001, 121.002),
                sample(2_000L, 31.002, 121.004),
            )
        val timeline = TrackPlayback.timeline(listOf(span(0L, 2_000L, samples)), 1.0)

        var previous = Double.NEGATIVE_INFINITY
        for (t in 0L..timeline.durationMs step 50L) {
            val lon = timeline.frameAt(t)!!.point.longitude
            assertTrue("t=$t lon=$lon", lon >= previous - 1e-9)
            previous = lon
        }
    }

    // ---- 停留跳过 ----

    @Test
    fun `stay samples are left out of movement spans`() {
        val stay = StaySegment(1_000L, 3_000L, GeoPoint(31.5, 121.5), 120.0)
        val samples =
            listOf(
                sample(0L),
                sample(1_000L, 31.5003, 121.5004),
                sample(2_000L, 31.4997, 121.4996),
                sample(3_000L, 31.5004, 121.5003),
                sample(4_000L, 31.8, 121.8),
            )

        val spans = TrackPlayback.spans(samples, emptyList(), listOf(stay))

        // 窗内三个点一个都不进移动段；窗两侧各成一段，不会连成一条穿楼的直线。
        assertEquals(2, spans.size)
        assertEquals(listOf(0L), spans[0].samples.map { it.tsMs })
        assertEquals(listOf(4_000L), spans[1].samples.map { it.tsMs })
    }

    @Test
    fun `stay becomes a short hold with the skipped duration`() {
        val anchor = GeoPoint(31.5, 121.5)
        val stay = StaySegment(6_000L, 9_000L, anchor, 120.0)
        val samples =
            listOf(
                sample(0L, 31.0, 121.0),
                sample(5_000L, 31.1, 121.1),
                sample(6_000L, 31.5, 121.5),
                sample(9_000L, 31.5, 121.5),
                sample(10_000L, 31.7, 121.7),
                sample(15_000L, 31.8, 121.8),
            )
        val gaps = emptyList<PlaybackGap>()
        val spans = TrackPlayback.spans(samples, gaps, listOf(stay))
        val timeline = TrackPlayback.timeline(spans, 1.0, listOf(stay), gaps)

        // 5 秒移动 + 0.4 秒停留停顿 + 5 秒移动
        assertEquals(
            TrackPlayback.STAY_PAUSE_MS + 5_000L + 5_000L,
            timeline.durationMs,
        )

        // 停留只占固定的 0.4 秒，钟点停在到达时刻，然后跳到离开之后
        val hold = timeline.frameAt(5_200L)!!
        assertTrue(hold.inStay)
        assertEquals(3_000L, hold.skippedStayMs)
        assertEquals(anchor.latitude, hold.point.latitude, 1e-9)
        assertEquals(anchor.longitude, hold.point.longitude, 1e-9)
        assertEquals(6_000L, hold.tsMs)

        // 停留之后回到真实采样点，不再停在锚点上
        val after = timeline.frameAt(5_400L)!!
        assertFalse(after.inStay)
        assertEquals(10_000L, after.tsMs)
    }

    @Test
    fun `auto speed ignores stay durations`() {
        val stayEnd = 8 * 60 * 60_000L
        val movingEnd = stayEnd + 2 * 60 * 60_000L
        val stay = StaySegment(0L, stayEnd, GeoPoint(31.5, 121.5), 120.0)
        val spans =
            listOf(
                span(
                    stayEnd,
                    movingEnd,
                    listOf(sample(stayEnd, 31.0, 121.0), sample(movingEnd, 31.4, 121.4)),
                ),
            )

        val speed = TrackPlayback.autoSpeed(spans, listOf(stay))
        val timeline = TrackPlayback.timeline(spans, speed, listOf(stay))

        // 8 小时停留不进预算：2 小时移动仍然约 40 秒播完，
        // 而不是被停留抬到 10 小时 / 40 秒（≈900×）后一闪而过。
        assertTrue("duration=${timeline.durationMs}", timeline.durationMs in 39_000L..41_000L)
        assertTrue("speed=$speed", speed in 170.0..190.0)
    }

    @Test
    fun `gap after a stay still pauses`() {
        val stay = StaySegment(1_000L, 2_000L, GeoPoint(31.5, 121.5), 120.0)
        val samples =
            listOf(
                sample(0L),
                sample(1_000L),
                sample(2_000L),
                sample(5_000L),
                sample(6_000L),
            )
        val gaps = listOf(PlaybackGap(2_000L, 5_000L))

        val spans = TrackPlayback.spans(samples, gaps, listOf(stay))
        val timeline = TrackPlayback.timeline(spans, 1.0, listOf(stay), gaps)

        // 段之间既有停留又有断点：两个都要留，否则「数据缺失」被停留掩盖掉。
        val frames = (0L until timeline.durationMs step 50L).map { timeline.frameAt(it)!! }
        assertTrue(frames.any { it.inStay && it.skippedStayMs == 1_000L })
        assertTrue(frames.any { it.inGap })
    }

    @Test
    fun `leading and trailing stays get a short hold`() {
        val home = GeoPoint(31.0, 121.0)
        val office = GeoPoint(31.5, 121.5)
        val leading = StaySegment(0L, 8 * 60 * 60_000L, home, 120.0)
        val trailing = StaySegment(9 * 60 * 60_000L, 18 * 60 * 60_000L, office, 120.0)
        val start = 8 * 60 * 60_000L
        val end = 9 * 60 * 60_000L
        val spans =
            listOf(
                span(
                    start,
                    end,
                    listOf(sample(start, 31.0, 121.0), sample(end, 31.5, 121.5)),
                ),
            )

        val timeline = TrackPlayback.timeline(spans, 1.0, listOf(leading, trailing))

        // 开头停在「在家」、结尾停在「在公司」，都不是半路。
        val first = timeline.frameAt(0L)!!
        assertTrue(first.inStay)
        assertEquals(8 * 60 * 60_000L, first.skippedStayMs)

        val last = timeline.frameAt(timeline.durationMs)!!
        assertTrue(last.inStay)
        assertEquals(9 * 60 * 60_000L, last.skippedStayMs)
        assertEquals(office.latitude, last.point.latitude, 1e-9)
    }

    @Test
    fun `a day that is all stay still plays`() {
        val stay = StaySegment(0L, 3_600_000L, GeoPoint(31.5, 121.5), 120.0)
        val samples =
            listOf(
                sample(0L, 31.5, 121.5),
                sample(1_800_000L, 31.5001, 121.5001),
            )

        val spans = TrackPlayback.spans(samples, emptyList(), listOf(stay))

        // 没有移动段可播：退回「整段播放」，否则时间轴会空掉、按钮点了没反应。
        assertEquals(1, spans.size)
        assertEquals(2, spans[0].samples.size)

        // 退化路径里的点也必须吸附到锚点：否则指针会跟着 GPS 漂移，
        // 而界面仍写着「指针固定在地点锚点」。
        val frame = TrackPlayback.timeline(spans, 1.0, listOf(stay)).frameAt(1_000L)!!
        assertTrue(frame.inStay)
        assertEquals(stay.point.latitude, frame.point.latitude, 1e-9)
        assertEquals(stay.point.longitude, frame.point.longitude, 1e-9)
    }

    @Test
    fun `frame in gap uses previous span anchor`() {
        val spans =
            listOf(
                span(0L, 1_000L, listOf(sample(0L, 31.0, 121.0), sample(1_000L, 31.0, 121.0))),
                span(
                    2_000L,
                    3_000L,
                    listOf(sample(2_000L, 31.1, 121.1), sample(3_000L, 31.1, 121.1)),
                ),
            )
        val timeline = TrackPlayback.timeline(spans, 1.0)

        val frame = timeline.frameAt(1_200L)!!

        assertTrue(frame.inGap)
        assertEquals(0, frame.spanIndex)
        assertEquals(31.0, frame.point.latitude, 1e-9)
    }

    @Test
    fun `frame clamps negative and overflow`() {
        val spans = listOf(span(0L, 1_000L, listOf(sample(0L), sample(1_000L))))
        val timeline = TrackPlayback.timeline(spans, 1.0)

        assertEquals(0L, timeline.frameAt(-1L)!!.tsMs)
        assertEquals(1_000L, timeline.frameAt(999_999L)!!.tsMs)
    }

    @Test
    fun `frame of empty timeline is null`() {
        assertNull(TrackPlayback.timeline(emptyList(), 1.0).frameAt(0L))
    }

    @Test
    fun `out of china coordinates are not shifted`() {
        // 回放只读原始点，不做任何坐标转换（库内已是 GCJ-02）
        val spans = listOf(span(0L, 0L, listOf(sample(0L, 35.6762, 139.6503))))
        val frame = TrackPlayback.timeline(spans, 1.0).frameAt(0L)!!

        assertEquals(35.6762, frame.point.latitude, 1e-9)
        assertEquals(139.6503, frame.point.longitude, 1e-9)
    }
}
