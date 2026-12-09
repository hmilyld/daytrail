package com.hmilyld.daytrail.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushVariablesTest {
    @Test
    fun `trip variables are detected`() {
        assertTrue(PushVariables.needsTrip(listOf("距离{家}{距离}")))
        assertTrue(PushVariables.needsTrip(listOf("{行程}")))
        assertTrue(PushVariables.needsTrip(listOf("约 {分钟} 分钟")))
        assertTrue(PushVariables.needsTrip(listOf("{到达}见")))
    }

    @Test
    fun `templates without trip variables do not need a route`() {
        // 「我到了」这类模板不含距离/时长，不必为它调一次路径规划
        assertFalse(PushVariables.needsTrip(listOf("我到了{地点}。", "{时间}", "{地图链接}")))
    }

    @Test
    fun `any template in the list counts`() {
        // 消息模板没用到，但自定义请求体用了，仍然要算
        assertTrue(
            PushVariables.needsTrip(
                listOf("我出发了，{时间}。", """{"d":"{距离}"}"""),
            ),
        )
    }

    @Test
    fun `blank and null templates are ignored`() {
        assertFalse(PushVariables.needsTrip(listOf(null, "", "   ")))
        assertFalse(PushVariables.needsTrip(emptyList()))
    }

    @Test
    fun `substring that is not a placeholder does not count`() {
        // 用户把变量名写进普通文字里（没有花括号）不算引用
        assertFalse(PushVariables.needsTrip(listOf("距离家还有一段路")))
    }
}
