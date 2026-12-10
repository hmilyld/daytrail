package com.hmilyld.daytrail.data.route

/**
 * 补全路线（轨迹纠偏）的失败类别。
 *
 * 与更新、导入两条链路同一条原则：**数据层只回答「是哪一类失败」，措辞在
 * `strings.xml`**。但这里保留了一个例外——[Server] 携带的是**高德返回的 errmsg**，
 * 那是外部数据，原样展示比翻译更像「如实告诉用户原因」。
 *
 * 这条例外不是偷懒：`AGENTS.md` 4.50 明确要求把失败原因显示出来，
 * 而不是笼统地说「补全失败」——纠偏最典型的失败是 30001（点太稀疏），
 * 用户看到「点太稀疏」才会想到去调采样档位。
 */
sealed interface RouteFailure {
    /** 没有配置高德 Web 服务 Key。界面本该禁用按钮，走到这里是配置问题。 */
    data object NoKey : RouteFailure

    /** 少于两个点，连不成线。 */
    data object TooFewPoints : RouteFailure

    /** 服务返回非 2xx。 */
    data class Http(
        val code: Int,
    ) : RouteFailure

    /** 30001：点太少或太稀疏，抓路失败。60 秒采样最常见的结果。 */
    data object TooSparse : RouteFailure

    /** 网络没通（DNS、超时、连接被拒）。 */
    data object Network : RouteFailure

    /**
     * 高德自己给的错误文本（外部数据，原样展示）。
     *
     * [errcode] 一并留着：`errmsg` 可能是英文的
     * `ENGINE_RESPONSE_DATA_ERROR`，排查时需要错误码。
     */
    data class Server(
        val errmsg: String,
        val errcode: Int,
    ) : RouteFailure
}

/**
 * 带原因码的纠偏失败。
 *
 * `message` 只进日志（枚举的 `toString()`），用户看到的是 `RouteFailure` 翻出来的句子。
 */
class RouteException(
    val failure: RouteFailure,
) : Exception(failure.toString())
