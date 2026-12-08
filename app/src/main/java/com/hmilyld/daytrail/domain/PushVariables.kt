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

    /** 编辑器里「可用变量」那一排的顺序。 */
    val all: List<String> =
        listOf(PLACE, HOME, DISTANCE, MINUTES, ARRIVE, TIME, FIX_TIME, TRIP, MAP)
}
