package com.hmilyld.daytrail.data.push

import com.hmilyld.daytrail.BuildConfig
import com.hmilyld.daytrail.domain.PushTemplate
import com.hmilyld.daytrail.domain.PushValueEncoding
import com.hmilyld.daytrail.domain.PushVariables
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 要发出去的内容。标题与正文已经渲染完成，这里不再碰模板。 */
data class PushPayload(
    val title: String,
    val body: String,
    val mapUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sentAtMs: Long = 0L,
    /**
     * 自定义请求体模板用的变量。
     *
     * 走 dispatcher 而不是在发送时才去查库：不同通道的模板要用同一份变量，
     * 而取值（位置、距离、ETA）在打开面板时就已经算好了。
     */
    val values: Map<String, String> = emptyMap(),
)

sealed interface PushOutcome {
    data object Sent : PushOutcome

    data class Failed(
        val kind: PushFailureKind,
        val code: Int? = null,
    ) : PushOutcome
}

/**
 * 把 [PushPayload] 拼成各家的请求格式。
 *
 * 三种通道的差异只有「字段名」和「点开通知跳哪里」：
 * - Bark 用 `url` 字段承载跳转
 * - ntfy 用 JSON 发布（非 ASCII 标题塞 header 会变成乱码），`click` 承载跳转
 * - 通用 Webhook 把结构化数据一起给出去，方便用户自己接自动化
 *
 * 拼请求是纯函数（[requestFor]），所以能在单测里逐个字段断言。
 */
class PushChannelSender(
    private val transport: PushTransport = HttpUrlConnectionTransport(),
    private val appVersion: String = BuildConfig.VERSION_NAME,
) {
    suspend fun send(
        channel: PushChannel,
        payload: PushPayload,
    ): PushOutcome {
        val request =
            requestFor(channel, payload)
                ?: return PushOutcome.Failed(PushFailureKind.INVALID_CONFIG)
        return when (val result = transport.send(request)) {
            is PushHttpResult.Success -> PushOutcome.Sent
            is PushHttpResult.Failure -> PushOutcome.Failed(result.kind, result.code)
        }
    }

    internal fun requestFor(
        channel: PushChannel,
        payload: PushPayload,
    ): PushRequest? =
        when (channel.kind) {
            PushChannelKind.BARK -> barkRequest(channel, payload)
            PushChannelKind.NTFY -> ntfyRequest(channel, payload)
            PushChannelKind.WEBHOOK -> webhookRequest(channel, payload)
        }

    private fun barkRequest(
        channel: PushChannel,
        payload: PushPayload,
    ): PushRequest? {
        if (channel.endpoint.isBlank() || channel.secret.isBlank()) return null
        val json =
            buildJsonObject {
                put("device_key", channel.secret)
                put("title", payload.title)
                put("body", payload.body)
                // 分组名用应用标识，不用中文：这条文案会显示在别人手机上，
                // 但不是本应用的界面文案，不该走 strings.xml。
                put("group", "DayTrail")
                payload.mapUrl?.let { put("url", it) }
            }
        return PushRequest(
            url = channel.endpoint.trimEnd('/') + "/push",
            body = json.toString(),
        )
    }

    private fun ntfyRequest(
        channel: PushChannel,
        payload: PushPayload,
    ): PushRequest? {
        if (channel.endpoint.isBlank() || channel.topic.isBlank()) return null
        val json =
            buildJsonObject {
                put("topic", channel.topic)
                put("title", payload.title)
                put("message", payload.body)
                payload.mapUrl?.let { put("click", it) }
            }
        val headers =
            buildMap {
                if (channel.secret.isNotBlank()) {
                    put("Authorization", "Bearer ${channel.secret}")
                }
            }
        return PushRequest(
            url = channel.endpoint.trimEnd('/'),
            headers = headers,
            body = json.toString(),
        )
    }

    private fun webhookRequest(
        channel: PushChannel,
        payload: PushPayload,
    ): PushRequest? {
        if (channel.endpoint.isBlank()) return null
        val method =
            channel.method
                .trim()
                .uppercase(Locale.US)
                .ifBlank { "POST" }
        // 地址里可以带变量（`?place={地点}`）。没有占位符时原样返回。
        val url = PushTemplate.renderEncoded(channel.endpoint, payload.values)
        val body =
            when {
                method == "GET" || method == "HEAD" -> null
                channel.bodyTemplate.isNotBlank() ->
                    PushTemplate.renderBody(
                        channel.bodyTemplate,
                        payload.values,
                        encodingFor(channel.contentType),
                    )
                else -> defaultWebhookBody(payload)
            }
        val headers =
            if (channel.headerName.isNotBlank() && channel.secret.isNotBlank()) {
                mapOf(channel.headerName to channel.secret)
            } else {
                emptyMap()
            }
        return PushRequest(
            url = url,
            method = method,
            headers = headers,
            body = body,
            contentType = if (body == null) null else channel.contentType.ifBlank { JSON },
        )
    }

    /**
     * 没有自定义模板时的内置请求体。
     *
     * 老配置（`bodyTemplate` 为空）走这里，形状与 0.9.0 之前完全一致，
     * 不需要用户重新配一次；lat/lon 仍然是**数字**，`sentAt` 仍然是 ISO 时间。
     */
    private fun defaultWebhookBody(payload: PushPayload): String {
        val sentAt =
            ISO.format(
                Instant.ofEpochMilli(payload.sentAtMs).atZone(ZoneId.systemDefault()),
            )
        val json =
            buildJsonObject {
                put("app", "DayTrail")
                put("version", appVersion)
                put("title", payload.title)
                put("body", payload.body)
                put("sentAt", sentAt)
                payload.mapUrl?.let { put("mapUrl", it) }
                payload.latitude?.let { put("lat", it) }
                payload.longitude?.let { put("lon", it) }
            }
        return json.toString()
    }

    /**
     * 按 Content-Type 决定替换值怎么转义。
     *
     * JSON 必须转义：正文是多行的，原样插进字符串字面量会让整段 JSON 非法，
     * 服务端只会回一个 400。
     */
    private fun encodingFor(contentType: String): PushValueEncoding =
        when {
            contentType.contains("json", ignoreCase = true) -> PushValueEncoding.JSON_STRING
            contentType.contains("x-www-form-urlencoded", ignoreCase = true) ->
                PushValueEncoding.URL
            else -> PushValueEncoding.RAW
        }

    companion object {
        private const val JSON = "application/json; charset=utf-8"

        /**
         * 自定义请求的默认请求体模板。新建通道时预填，也说明变量怎么用。
         *
         * 经纬度用引号包住：没有位置时 `{纬度}` 渲染成空串，不引号会得到一段
         * 非法 JSON；当字符串至少在缺定位时仍然是合法请求。
         */
        val DEFAULT_WEBHOOK_BODY: String =
            buildString {
                appendLine("{")
                appendLine("  \"title\": \"{${PushVariables.TITLE}}\",")
                appendLine("  \"content\": \"{${PushVariables.BODY}}\",")
                appendLine("  \"lat\": \"{${PushVariables.LATITUDE}}\",")
                appendLine("  \"lon\": \"{${PushVariables.LONGITUDE}}\",")
                appendLine("  \"mapUrl\": \"{${PushVariables.MAP}}\",")
                appendLine("  \"time\": \"{${PushVariables.TIME}}\"")
                append("}")
            }

        private val ISO: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    }
}
