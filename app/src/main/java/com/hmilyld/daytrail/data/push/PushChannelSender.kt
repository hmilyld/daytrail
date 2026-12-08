package com.hmilyld.daytrail.data.push

import com.hmilyld.daytrail.BuildConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 要发出去的内容。标题与正文已经渲染完成，这里不再碰模板。 */
data class PushPayload(
    val title: String,
    val body: String,
    val mapUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sentAtMs: Long = 0L,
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
        val headers =
            if (channel.headerName.isNotBlank() && channel.secret.isNotBlank()) {
                mapOf(channel.headerName to channel.secret)
            } else {
                emptyMap()
            }
        return PushRequest(
            url = channel.endpoint,
            headers = headers,
            body = json.toString(),
        )
    }

    private companion object {
        val ISO: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    }
}
