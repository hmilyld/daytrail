package com.hmilyld.daytrail.data.push

import android.content.Context
import com.hmilyld.daytrail.R

/**
 * 内置的三条快捷消息。
 *
 * 文案放在 `strings.xml`（界面文案规则），这里只负责组装。
 * 用户可以把它们改成任何样子；删光之后「恢复默认」按 [ids] 再加回来。
 *
 * 正文刻意用整句变量 `{行程}`：缺位置或没设「家」时整句消失，
 * 不会剩下「距离  约  分钟到」这种残句。
 */
object BuiltinTemplates {
    const val DEPART = "depart"
    const val ARRIVE = "arrive"
    const val DELAY = "delay"

    val ids: List<String> = listOf(DEPART, ARRIVE, DELAY)

    fun defaults(context: Context): List<PushTemplate> = ids.map { create(context, it) }

    fun create(
        context: Context,
        builtinId: String,
    ): PushTemplate {
        val (titleRes, bodyRes) =
            when (builtinId) {
                DEPART ->
                    R.string.push_template_depart_title to R.string.push_template_depart_body
                ARRIVE ->
                    R.string.push_template_arrive_title to R.string.push_template_arrive_body
                else ->
                    R.string.push_template_delay_title to R.string.push_template_delay_body
            }
        return PushTemplate(
            id = templateId(builtinId),
            title = context.getString(titleRes),
            body = context.getString(bodyRes),
            builtinId = builtinId,
        )
    }

    fun templateId(builtinId: String): String = "builtin-$builtinId"
}
