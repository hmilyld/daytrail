package com.hmilyld.daytrail.domain

import java.net.URLEncoder

/**
 * 模板渲染。
 *
 * 规则只有四条，都为了「缺数据时不出现半句话」：
 * - 未知变量渲染成空串
 * - **整行只有一个变量、而这个变量没有值**时，整行删掉（不留空行）
 * - 每行去掉尾部空白（占位符消失后容易留下空格）
 * - 连续空行压成一个空行，再整体 trim
 */
object PushTemplate {
    private val PLACEHOLDER = Regex("""\{([^{}]*)\}""")

    /** 整行只有一个占位符。预设文案里的 `{行程}` 就是这种形状。 */
    private val SOLE_PLACEHOLDER = Regex("""^\s*\{([^{}]*)\}\s*$""")

    /** 三个以上换行（含只含空白的行）压成一个空行。 */
    private val BLANK_RUN = Regex("""\n[ \t]*\n(?:[ \t]*\n)+""")

    fun render(
        template: String,
        values: Map<String, String>,
    ): String {
        val kept =
            template.lines().filterNot { line ->
                val name = SOLE_PLACEHOLDER.matchEntire(line)?.groupValues?.get(1)
                name != null && values[name].isNullOrBlank()
            }
        val replaced =
            PLACEHOLDER.replace(kept.joinToString("\n")) { match ->
                values[match.groupValues[1]].orEmpty()
            }
        val trimmed = replaced.lines().joinToString("\n") { it.trimEnd() }
        return BLANK_RUN.replace(trimmed, "\n\n").trim()
    }

    /**
     * 模板里出现的、但不在 [allowed] 里的变量名。
     *
     * 编辑器据此提示「这个变量不存在」，而不是让用户发出一个空的占位符。
     * 消息模板传 `PushVariables.all`，自定义请求的请求体传 `PushVariables.requestAll`。
     */
    fun unknownVariables(
        template: String,
        allowed: List<String> = PushVariables.all,
    ): List<String> =
        PLACEHOLDER
            .findAll(template)
            .map { it.groupValues[1] }
            .filterNot { it in allowed }
            .distinct()
            .toList()

    /**
     * 渲染进 URL 的模板：替换值做 URL 编码。
     *
     * 地址里带中文（`?place={地点}`）时，不编码会得到一条非法 URL；
     * 整条模板再编码又会把 `?`、`&` 一起编掉，所以只能逐值编码。
     */
    fun renderEncoded(
        template: String,
        values: Map<String, String>,
    ): String =
        PLACEHOLDER.replace(template) { match ->
            val raw = values[match.groupValues[1]].orEmpty()
            if (raw.isEmpty()) "" else URLEncoder.encode(raw, Charsets.UTF_8.name())
        }
}
