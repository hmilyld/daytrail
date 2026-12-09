package com.hmilyld.daytrail.data.push

import com.hmilyld.daytrail.domain.PushUrlMask
import kotlinx.serialization.Serializable

/** 推送通道的类型。序列化用 name，不用 ordinal（同项目其他枚举）。 */
@Serializable
enum class PushChannelKind {
    /** Bark：iOS 上最省事，URL 里带 device key。 */
    BARK,

    /** ntfy：开源、可自建，Android/iOS/网页都能收。 */
    NTFY,

    /** 通用 Webhook：POST 一段 JSON 到用户自己的地址。 */
    WEBHOOK,
}

/**
 * 一个接收方。
 *
 * **`secret` 是整个应用里最敏感的几个字段之一**（Bark device key、ntfy token、
 * Webhook 的鉴权头）。它只存在于 DataStore 的 `daytrail_push` 文件里：
 * - 不在数据库里 → 备份 zip 只拷 `daytrail.db`，所以它不会跟着备份出门
 * - `toString` 被重写 → 不会因为某个 `Log.d(this)` 被顺手打出来
 */
@Serializable
data class PushChannel(
    val id: String,
    val name: String,
    val kind: PushChannelKind,
    /** Bark/ntfy 的服务地址（如 `https://api.day.app`），自定义请求的完整地址。 */
    val endpoint: String = "",
    /** Bark device key / ntfy access token / 自定义请求的鉴权头值。 */
    val secret: String = "",
    /** ntfy 的 topic。公共实例上知道 topic 就能订阅，所以要长随机串。 */
    val topic: String = "",
    /** 自定义请求的鉴权头名，例如 `Authorization`。留空表示不加头。 */
    val headerName: String = "",
    /** 自定义请求的 HTTP 方法。GET 没有请求体。 */
    val method: String = "POST",
    /** 自定义请求的 Content-Type。 */
    val contentType: String = "application/json; charset=utf-8",
    /**
     * 自定义请求的**请求体模板**。
     *
     * 空表示用内置的默认 JSON（老配置就是这种情况）。
     * 可用变量见 `PushVariables.requestAll`：消息变量 + `{标题}` + `{正文}`。
     */
    val bodyTemplate: String = "",
    val enabled: Boolean = true,
) {
    /** 必填项是否齐了。没齐的通道不会出现在发送面板里。 */
    val complete: Boolean
        get() =
            endpoint.startsWith("https://", ignoreCase = true) &&
                when (kind) {
                    PushChannelKind.BARK -> secret.isNotBlank()
                    PushChannelKind.NTFY -> topic.isNotBlank()
                    PushChannelKind.WEBHOOK -> true
                }

    /** 日志里只出现这个，永远不要打印 [secret] 或完整 [endpoint]。 */
    val safeName: String
        get() = "$name(${PushUrlMask.hostOf(endpoint)})"

    override fun toString(): String = "PushChannel(id=$id, name=$name, kind=$kind, $safeName)"
}

/** 一条快捷消息模板。`builtinId` 非空表示来自内置预设，用于「恢复默认」。 */
@Serializable
data class PushTemplate(
    val id: String,
    val title: String,
    val body: String,
    val builtinId: String? = null,
)

/**
 * 最近一次发送。
 *
 * 正文里含坐标，所以只留最近若干条，且只在本机 DataStore 里。
 */
@Serializable
data class PushRecord(
    val atMs: Long,
    val title: String,
    val body: String,
    val channelName: String,
    val ok: Boolean,
    /** 失败原因，已经脱敏（只有 host 与 HTTP 码）。 */
    val detail: String = "",
)

/**
 * 推送的全部配置。
 *
 * 所有字段都有默认值 + `ignoreUnknownKeys`：以后加字段时，
 * 老配置仍然能读出来，不会因为一份旧 JSON 把设置写坏
 * （同 `BackupEnumParsing` 的处理方式）。
 */
@Serializable
data class PushConfig(
    val channels: List<PushChannel> = emptyList(),
    val templates: List<PushTemplate> = emptyList(),
    /** 点一下直接发，还是先看一眼前面。默认直接发，符合「一键」的初衷。 */
    val confirmBeforeSend: Boolean = false,
    /** 用户已经看过「会把位置发到 App 之外」的确认弹窗。 */
    val consentAcknowledged: Boolean = false,
    /** 内置模板已播种过。用户删光模板后不要自己再长回来。 */
    val seeded: Boolean = false,
    val recent: List<PushRecord> = emptyList(),
) {
    /** 至少有一个可用通道时才在界面上露出推送入口。 */
    val hasUsableChannel: Boolean
        get() = channels.any { it.enabled && it.complete }
}
