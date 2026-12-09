package com.hmilyld.daytrail.domain

/**
 * 推送文案的变量名。
 *
 * 用中文而不是 `{distance}`：模板是给用户编辑的，
 * 编辑器里点一下就能插入，不需要记英文标识。
 *
 * 这里只声明名字，替换逻辑在 [PushTemplate]，取值逻辑在 [PushComposer]。
 */
object PushVariables {
    /** 当前所在的地点名。没匹配到地点时为空。 */
    const val PLACE = "地点"

    /** 「家」的地点名。用户没指定时为空。 */
    const val HOME = "家"

    /** 到家的距离，例如 `6.2 km`。 */
    const val DISTANCE = "距离"

    /** 预计还要几分钟。 */
    const val MINUTES = "分钟"

    /** 预计到达时刻，例如 `18:30`。 */
    const val ARRIVE = "到达"

    /** 现在几点。 */
    const val TIME = "时间"

    /** 这个位置是什么时候取的。省电档下一个点可能是十分钟前的。 */
    const val FIX_TIME = "位置时间"

    /**
     * 一整句行程说明，例如「离家 6.2 km，约 18 分钟到（18:30）」。
     *
     * 单独提供是为了**降级**：没有位置或没设「家」时整句消失，
     * 而不是留下一句「距离  约  分钟到」。
     */
    const val TRIP = "行程"

    /** 高德地图链接。 */
    const val MAP = "地图链接"

    /** 纬度，六位小数。没有位置时为空。 */
    const val LATITUDE = "纬度"

    /** 经度，六位小数。没有位置时为空。 */
    const val LONGITUDE = "经度"

    /**
     * 已经渲染好的消息标题。
     *
     * 只在**自定义请求的请求体**里可用：它就是用户在面板上看到的那一行标题。
     * 消息模板自己不能用它（会自我引用）。
     */
    const val TITLE = "标题"

    /** 已经渲染好的消息正文。同上，只在请求体模板里可用。 */
    const val BODY = "正文"

    /** 消息模板可用的变量。顺序即编辑器里那一排。 */
    val all: List<String> =
        listOf(
            PLACE,
            HOME,
            DISTANCE,
            MINUTES,
            ARRIVE,
            TIME,
            FIX_TIME,
            TRIP,
            MAP,
            LATITUDE,
            LONGITUDE,
        )

    /**
     * 自定义请求的**请求体**可用的变量：消息变量 + `{标题}` + `{正文}`。
     *
     * `{标题}` / `{正文}` 不能出现在消息模板里——那时消息还没渲染出来。
     */
    val requestAll: List<String> = all + listOf(TITLE, BODY)

    /** 需要路网计算的变量。模板里一个都没用到时，就不必为这次发送调路径规划。 */
    private val tripVariables: List<String> = listOf(DISTANCE, MINUTES, ARRIVE, TRIP)

    /**
     * 这些模板里是否引用了距离 / 分钟 / 到达 / 行程。
     *
     * 用来决定要不要为这次发送调一次「驾车路径规划」：点「我到了」时模板里
     * 没有这些变量，白调一次既费配额又拖慢发送。
     */
    fun needsTrip(templates: List<String?>): Boolean =
        templates.any { template ->
            !template.isNullOrBlank() && tripVariables.any { template.contains("{$it}") }
        }
}
