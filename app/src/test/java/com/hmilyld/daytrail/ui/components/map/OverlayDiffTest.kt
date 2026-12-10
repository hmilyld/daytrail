package com.hmilyld.daytrail.ui.components.map

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 采样点增量绘制的判定。
 *
 * 这一层必须能被单测覆盖：地图在 x86_64 模拟器上不可用（高德只提供 ARM 原生库），
 * 覆盖物逻辑只能靠真机肉眼验收，而「什么时候可以只追加、什么时候必须重画」
 * 是可以纯逻辑钉住的。
 */
class OverlayDiffTest {
    @Test
    fun `已画的点集是新列表的前缀时可以只追加`() {
        val drawn = listOf(p(1), p(2), p(3))
        val next = listOf(p(1), p(2), p(3), p(4))

        assertTrue(canAppendDots(drawn, next))
    }

    @Test
    fun `内容完全相同也算可以追加（此时没有新增点）`() {
        val points = listOf(p(1), p(2))

        assertTrue(canAppendDots(points, points))
    }

    @Test
    fun `点变少了必须重画`() {
        val drawn = listOf(p(1), p(2), p(3))
        val next = listOf(p(1), p(2))

        assertFalse(canAppendDots(drawn, next))
    }

    @Test
    fun `中间某个点变了必须重画`() {
        // 换天、切到手动微调、纠偏结果替换都会让整条线换掉，
        // 前缀一断就得整层重建，否则地图上会留着上一天的点。
        val drawn = listOf(p(1), p(2), p(3))
        val next = listOf(p(1), p(9), p(3), p(4))

        assertFalse(canAppendDots(drawn, next))
    }

    @Test
    fun `从空开始总是可以追加`() {
        assertTrue(canAppendDots(emptyList(), listOf(p(1))))
        assertTrue(canAppendDots(emptyList(), emptyList()))
    }

    private fun p(seed: Int) = GeoPoint(31.0 + seed * 0.001, 121.0 + seed * 0.001)
}
