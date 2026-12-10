package com.hmilyld.daytrail.ui.screens.daydetail

import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.route.RouteException
import com.hmilyld.daytrail.data.route.RouteFailure
import com.hmilyld.daytrail.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 纠偏失败的文案映射。
 *
 * 钉住两件事：
 * 1. 我们自己判定的失败类别一律走资源（可翻译）；
 * 2. **只有高德返回的 errmsg 走 `UiText.Raw`**——那是外部数据，
 *    翻译它反而丢掉排查需要的原文与错误码。
 */
class RouteFailureTextTest {
    @Test
    fun `服务端原文原样展示，不翻译`() {
        val text =
            RouteException(
                RouteFailure.Server("ENGINE_RESPONSE_DATA_ERROR", 20000),
            ).toRouteText()

        assertEquals(UiText.Raw("ENGINE_RESPONSE_DATA_ERROR"), text)
    }

    @Test
    fun `30001 抓路失败给可行动的解释`() {
        val text = RouteException(RouteFailure.TooSparse).toRouteText()

        assertEquals(UiText.Res(R.string.day_detail_route_too_sparse), text)
    }

    @Test
    fun `HTTP 失败把状态码带进文案`() {
        val text = RouteException(RouteFailure.Http(503)).toRouteText()

        assertEquals(UiText.Res(R.string.day_detail_route_http, listOf(503)), text)
    }

    @Test
    fun `未分类的异常退回通用文案`() {
        val text = IllegalStateException("decode failed").toRouteText()

        assertEquals(UiText.Res(R.string.day_detail_route_failed), text)
    }

    @Test
    fun `没配 Key 时不显示技术细节`() {
        val text = RouteException(RouteFailure.NoKey).toRouteText()

        assertEquals(UiText.Res(R.string.day_detail_route_no_key), text)
    }
}
