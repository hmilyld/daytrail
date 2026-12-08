package com.hmilyld.daytrail.data.push

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/** 一次出站请求。字段全是纯数据，单测里可以断言而不联网。 */
data class PushRequest(
    val url: String,
    val method: String = "POST",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val contentType: String? = "application/json; charset=utf-8",
)

/** 失败原因。中文由 UI 层映射，数据层不写界面文案。 */
enum class PushFailureKind {
    NETWORK,
    TIMEOUT,
    HTTP_STATUS,
    INVALID_CONFIG,
}

sealed interface PushHttpResult {
    data class Success(
        val code: Int,
        val response: String,
    ) : PushHttpResult

    data class Failure(
        val kind: PushFailureKind,
        val code: Int? = null,
    ) : PushHttpResult
}

/** 出站端口的抽象。测试里换成假实现，就不会有真实网络请求。 */
interface PushTransport {
    suspend fun send(request: PushRequest): PushHttpResult
}

/**
 * 用 `HttpURLConnection` 实现，和项目里另外两个 Web 服务客户端保持一致。
 *
 * 不引 OkHttp：整个应用只有三处出站，多为一个依赖不值得。
 *
 * 只允许 https。`network_security_config.xml` 已经全局禁止明文，
 * 这里再挡一次是为了在配置阶段就给出「不支持 http」的明确反馈，
 * 而不是让用户对着一个「连接失败」猜半天。
 */
class HttpUrlConnectionTransport(
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) : PushTransport {
    override suspend fun send(request: PushRequest): PushHttpResult =
        withContext(Dispatchers.IO) {
            if (!request.url.startsWith("https://", ignoreCase = true)) {
                return@withContext PushHttpResult.Failure(PushFailureKind.INVALID_CONFIG)
            }
            try {
                val connection =
                    (URL(request.url).openConnection() as HttpURLConnection).apply {
                        requestMethod = request.method
                        connectTimeout = connectTimeoutMs
                        readTimeout = readTimeoutMs
                        request.contentType?.let { setRequestProperty("Content-Type", it) }
                        request.headers.forEach { (name, value) ->
                            setRequestProperty(name, value)
                        }
                        if (request.body != null) doOutput = true
                    }
                try {
                    request.body?.let { body ->
                        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    }
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        return@withContext PushHttpResult.Failure(
                            PushFailureKind.HTTP_STATUS,
                            code,
                        )
                    }
                    val text =
                        connection.inputStream
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            .orEmpty()
                    PushHttpResult.Success(code, text)
                } finally {
                    connection.disconnect()
                }
            } catch (timeout: SocketTimeoutException) {
                PushHttpResult.Failure(PushFailureKind.TIMEOUT)
            } catch (io: IOException) {
                // 不把异常消息往上带：某些实现会把它拼进完整 URL，
                // 而 URL 里就是密钥。见 PushUrlMask。
                PushHttpResult.Failure(PushFailureKind.NETWORK)
            } catch (invalid: IllegalArgumentException) {
                PushHttpResult.Failure(PushFailureKind.INVALID_CONFIG)
            }
        }

    companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 10_000
    }
}
