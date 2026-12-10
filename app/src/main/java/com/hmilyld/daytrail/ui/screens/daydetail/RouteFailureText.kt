package com.hmilyld.daytrail.ui.screens.daydetail

import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.route.RouteException
import com.hmilyld.daytrail.data.route.RouteFailure
import com.hmilyld.daytrail.ui.UiText

/**
 * 补全路线失败的文案。
 *
 * 只有 [RouteFailure.Server] 走 [UiText.Raw]：那是**高德返回的原文**（外部数据），
 * 翻译它反而丢掉排查信息。`AGENTS.md` 4.50 要求把失败原因显示出来，
 * 不能笼统地说「补全失败」——纠偏最常见的失败是 30001（点太稀疏），
 * 用户看到这句才会想到去调采样档位。
 *
 * 其余类别都是我们自己判定的，措辞留在 `strings.xml`。
 */
internal fun Throwable.toRouteText(): UiText =
    when (val failure = (this as? RouteException)?.failure) {
        RouteFailure.NoKey -> UiText.Res(R.string.day_detail_route_no_key)

        RouteFailure.TooFewPoints -> UiText.Res(R.string.day_detail_route_too_few)

        RouteFailure.TooSparse -> UiText.Res(R.string.day_detail_route_too_sparse)

        RouteFailure.Network -> UiText.Res(R.string.day_detail_route_network)

        is RouteFailure.Http ->
            UiText.Res(R.string.day_detail_route_http, listOf(failure.code))

        is RouteFailure.Server -> UiText.Raw(failure.errmsg)

        // 反序列化之类的意外：不猜类别，给一句通用兜底。
        null -> UiText.Res(R.string.day_detail_route_failed)
    }
