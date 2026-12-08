package com.hmilyld.daytrail.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushTemplateTest {
    private val values =
        mapOf(
            PushVariables.TIME to "08:12",
            PushVariables.TRIP to "距离家 6.2 km，约 18 分钟到",
            PushVariables.MAP to "https://uri.amap.com/marker?position=1,2",
        )

    @Test
    fun `known variables are replaced`() {
        val rendered =
            PushTemplate.render(
                template = "我出发了，{时间}。\n{行程}\n{地图链接}",
                values = values,
            )

        assertEquals(
            "我出发了，08:12。\n距离家 6.2 km，约 18 分钟到\n" +
                "https://uri.amap.com/marker?position=1,2",
            rendered,
        )
    }

    @Test
    fun `unknown variable becomes empty`() {
        assertEquals("我出发了，。", PushTemplate.render("我出发了，{距离说明}。", values))
    }

    @Test
    fun `empty variable leaves no trailing spaces`() {
        // 占位符消失后不能留下「距离 」这种尾巴
        val rendered = PushTemplate.render("距离{距离}。", values)

        assertEquals("距离。", rendered)
    }

    @Test
    fun `line with an empty variable disappears`() {
        // {行程} 没有值时整行删掉，正文里不留一个空行
        val rendered =
            PushTemplate.render(
                template = "第一行\n{行程}\n第三行",
                values = mapOf(PushVariables.TIME to "08:12"),
            )

        assertEquals("第一行\n第三行", rendered)
    }

    @Test
    fun `line with a valued variable is kept`() {
        val rendered =
            PushTemplate.render(
                template = "第一行\n{行程}\n第三行",
                values = mapOf(PushVariables.TRIP to "距离家 6.2 km"),
            )

        assertEquals("第一行\n距离家 6.2 km\n第三行", rendered)
    }

    @Test
    fun `consecutive blank lines collapse`() {
        assertEquals("第一行\n\n第三行", PushTemplate.render("第一行\n\n\n\n第三行", emptyMap()))
    }

    @Test
    fun `template without placeholders is trimmed as is`() {
        assertEquals("就一句话", PushTemplate.render("  就一句话  ", emptyMap()))
    }

    @Test
    fun `unknown variables are reported`() {
        val unknown = PushTemplate.unknownVariables("{时间} {距离说明} {路程}")

        assertEquals(listOf("距离说明", "路程"), unknown)
    }

    @Test
    fun `known variables are not reported`() {
        assertTrue(PushTemplate.unknownVariables("{时间}{行程}{地图链接}").isEmpty())
    }
}
