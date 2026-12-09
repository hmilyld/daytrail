package com.hmilyld.daytrail.domain

import java.util.Locale

/**
 * 渲染模板需要的全部输入。
 *
 * 所有字段都是**已经格式化好的文案或原始数值**，不含时间戳：
 * 时间在 [PushMessageBuilder] 里就转成本地时间字符串，
 * 这样渲染这一层可以完全脱离时区与时钟做单测。
 */
data class PushContext(
    val placeLabel: String? = null,
    val homeLabel: String? = null,
    val distanceLabel: String? = null,
    val etaMinutes: Int? = null,
    val arriveLabel: String? = null,
    val nowLabel: String = "",
    val fixTimeLabel: String? = null,
    val mapUrl: String? = null,
    /** 六位小数的纬度。没有位置时为空。 */
    val latitudeLabel: String? = null,
    /** 六位小数的经度。没有位置时为空。 */
    val longitudeLabel: String? = null,
)

/**
 * 「行程」那一句要用的文案。
 *
 * 从 `strings.xml` 取，由 data 层注入（同 `PlaceExportTexts` 的做法）：
 * 领域层不写界面中文，又能保留单测。
 */
data class PushTexts(
    /** 已经很近：`就在家附近`。 */
    val tripNear: String,
    /** 有分钟数：`距离%1$s%2$s，约 %3$d 分钟到`。第一个参数是「家 」这样的前缀。 */
    val tripWithEta: String,
    /** 没有分钟数（太远或没有速度）：`距离%1$s%2$s`。 */
    val tripWithoutEta: String,
    /** 到达时刻后缀：`（%1$s 到）`。 */
    val etaSuffix: String,
)

/** 渲染结果。标题与正文都已经没有占位符。 */
data class ComposedPush(
    val title: String,
    val body: String,
)

/**
 * 把模板渲染成最终文案。
 *
 * 拆成「整句变量」而不是「词级变量」是有原因的：
 * 预设文案里「距离{家}{距离}，约 {分钟} 分钟到」在缺家或没有速度时
 * 会留下一句残句。这里把整句做成 `{行程}`，缺数据时整句消失。
 */
object PushComposer {
    fun compose(
        titleTemplate: String,
        bodyTemplate: String,
        context: PushContext,
        texts: PushTexts,
    ): ComposedPush {
        val values = values(context, texts)
        return ComposedPush(
            title = PushTemplate.render(titleTemplate, values),
            body = PushTemplate.render(bodyTemplate, values),
        )
    }

    /** 变量名 → 最终文本。未知变量不在表里，渲染时自然变成空串。 */
    fun values(
        context: PushContext,
        texts: PushTexts,
    ): Map<String, String> =
        mapOf(
            PushVariables.PLACE to context.placeLabel.orEmpty(),
            PushVariables.HOME to context.homeLabel.orEmpty(),
            PushVariables.DISTANCE to context.distanceLabel.orEmpty(),
            PushVariables.MINUTES to context.etaMinutes?.toString().orEmpty(),
            PushVariables.ARRIVE to context.arriveLabel.orEmpty(),
            PushVariables.TIME to context.nowLabel,
            PushVariables.FIX_TIME to context.fixTimeLabel.orEmpty(),
            PushVariables.TRIP to trip(context, texts),
            PushVariables.MAP to context.mapUrl.orEmpty(),
            PushVariables.LATITUDE to context.latitudeLabel.orEmpty(),
            PushVariables.LONGITUDE to context.longitudeLabel.orEmpty(),
        )

    /**
     * 自定义请求的**请求体**可用的变量：消息变量 + 已渲染的标题与正文。
     *
     * 请求体模板可以写成 `{"t":"{标题}","c":"{正文}","lat":{纬度}}`，
     * 这样「消息说什么」和「请求长什么样」各管一层。
     */
    fun requestValues(
        context: PushContext,
        texts: PushTexts,
        message: ComposedPush,
    ): Map<String, String> =
        values(context, texts) +
            mapOf(
                PushVariables.TITLE to message.title,
                PushVariables.BODY to message.body,
            )

    /** 一次性把请求体模板渲染成最终字符串。 */
    fun renderRequest(
        template: String,
        context: PushContext,
        texts: PushTexts,
        message: ComposedPush,
    ): String = PushTemplate.render(template, requestValues(context, texts, message))

    private fun trip(
        context: PushContext,
        texts: PushTexts,
    ): String {
        val distance = context.distanceLabel ?: return ""
        val homePrefix =
            context.homeLabel
                ?.takeIf { it.isNotBlank() }
                ?.let { "$it " }
                .orEmpty()
        val eta = context.etaMinutes ?: return format(texts.tripWithoutEta, homePrefix, distance)
        if (eta <= 0) return texts.tripNear

        val base = format(texts.tripWithEta, homePrefix, distance, eta)
        val arrive = context.arriveLabel ?: return base
        return base + format(texts.etaSuffix, arrive)
    }

    private fun format(
        template: String,
        vararg args: Any,
    ): String = String.format(Locale.getDefault(), template, *args)
}
