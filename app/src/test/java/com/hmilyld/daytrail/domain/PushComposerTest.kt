package com.hmilyld.daytrail.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushComposerTest {
    private val texts =
        PushTexts(
            tripNear = "就在家附近",
            tripWithEta = "距离%1\$s%2\$s，约 %3\$d 分钟到",
            tripWithoutEta = "距离%1\$s%2\$s",
            etaSuffix = "（%1\$s 到）",
        )

    private fun context(
        place: String? = "公司",
        home: String? = "家",
        distance: String? = "6.2 km",
        eta: Int? = 18,
        arrive: String? = "18:30",
    ): PushContext =
        PushContext(
            placeLabel = place,
            homeLabel = home,
            distanceLabel = distance,
            etaMinutes = eta,
            arriveLabel = arrive,
            nowLabel = "08:12",
            mapUrl = "https://uri.amap.com/marker?position=1,2",
        )

    @Test
    fun `full context renders a complete sentence`() {
        val composed =
            PushComposer.compose(
                titleTemplate = "我出发了",
                bodyTemplate = "我出发了，{时间}。\n{行程}",
                context = context(),
                texts = texts,
            )

        assertEquals("我出发了", composed.title)
        assertEquals("我出发了，08:12。\n距离家 6.2 km，约 18 分钟到（18:30 到）", composed.body)
    }

    @Test
    fun `without distance the trip sentence disappears`() {
        val composed =
            PushComposer.compose(
                titleTemplate = "我出发了",
                bodyTemplate = "我出发了，{时间}。\n{行程}",
                context = context(distance = null, eta = null, arrive = null),
                texts = texts,
            )

        assertFalse(composed.body.contains("距离"))
    }

    @Test
    fun `no home name does not leave double space`() {
        val trip =
            PushComposer.values(context(home = null), texts)[PushVariables.TRIP]

        assertEquals("距离6.2 km，约 18 分钟到（18:30 到）", trip)
    }

    @Test
    fun `without eta only the distance remains`() {
        val trip =
            PushComposer.values(context(eta = null, arrive = null), texts)[PushVariables.TRIP]

        assertEquals("距离家 6.2 km", trip)
    }

    @Test
    fun `near home uses the near sentence`() {
        val trip =
            PushComposer.values(
                context(distance = "0.1 km", eta = 0, arrive = null),
                texts,
            )[PushVariables.TRIP]

        assertEquals("就在家附近", trip)
    }

    @Test
    fun `arrive time is optional`() {
        val trip =
            PushComposer.values(context(arrive = null), texts)[PushVariables.TRIP]

        assertEquals("距离家 6.2 km，约 18 分钟到", trip)
    }

    @Test
    fun `place label is exposed as its own variable`() {
        val values = PushComposer.values(context(), texts)

        assertEquals("公司", values[PushVariables.PLACE])
        assertEquals("08:12", values[PushVariables.TIME])
    }

    @Test
    fun `empty channel body does not throw`() {
        val composed =
            PushComposer.compose("", "", context(), texts)

        assertTrue(composed.title.isEmpty())
        assertTrue(composed.body.isEmpty())
    }

    @Test
    fun `request values carry the rendered message`() {
        val message = PushComposer.compose("我出发了", "正文内容", context(), texts)

        val values = PushComposer.requestValues(context(), texts, message)

        assertEquals("我出发了", values[PushVariables.TITLE])
        assertEquals("正文内容", values[PushVariables.BODY])
        // 消息变量也要一起给出来，请求体里同样能用
        assertEquals("公司", values[PushVariables.PLACE])
    }

    @Test
    fun `request body template renders with message and coordinates`() {
        val message = PushComposer.compose("我出发了", "正文内容", context(), texts)

        val body =
            PushComposer.renderRequest(
                template = """{"t":"{标题}","c":"{正文}","lat":"{纬度}"}""",
                context = context(),
                texts = texts,
                message = message,
            )

        // 这一份 context 没有坐标，{纬度} 渲染成空串
        assertEquals("""{"t":"我出发了","c":"正文内容","lat":""}""", body)
    }
}
