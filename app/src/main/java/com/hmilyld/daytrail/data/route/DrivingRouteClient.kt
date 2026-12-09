package com.hmilyld.daytrail.data.route

import com.hmilyld.daytrail.BuildConfig
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.domain.RouteEstimate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * 高德「驾车路径规划」Web 服务客户端。
 *
 * 为什么需要它：推送里的「距离家 6.2 km，约 18 分钟到」如果用直线距离，
 * 城市里通常只有实际路程的一半到七成，ETA 更是没法看。这里换成路网距离
 * 与高德给的耗时。
 *
 * 只在**用户点快捷通知**时调用一次，不缓存也不轮询：一次发送一个请求，
 * 个人认证的每日配额够用。
 *
 * 用 v3 的 `direction/driving`：和逆地理编码同一个版本、同一把 Web 服务 Key。
 */
class DrivingRouteClient(
    private val url: String = ENDPOINT,
    private val apiKey: String = BuildConfig.AMAP_WEB_KEY,
) {
    /** 没配置 Key 时调用方应直接用直线估算，而不是请求出去再失败。 */
    val configured: Boolean get() = apiKey.isNotBlank()

    suspend fun route(
        origin: GeoPoint,
        destination: GeoPoint,
    ): Result<RouteEstimate> =
        withContext(Dispatchers.IO) {
            if (!configured) {
                return@withContext Result.failure(IllegalStateException("没有配置高德 Web 服务 Key"))
            }
            if (!origin.isValid || !destination.isValid) {
                return@withContext Result.failure(IllegalArgumentException("坐标无效"))
            }

            runCatching {
                // 坐标放请求体、只有 Key 留在查询串：GET 会把「Key + 精确坐标」
                // 整条写进 URL，系统代理与企业 MDM 都能原样看到（同 ReverseGeocodeClient）。
                val body =
                    "origin=${origin.format()}&destination=${destination.format()}" +
                        "&extensions=base&strategy=0"
                val connection =
                    (URL("$url?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty(
                            "Content-Type",
                            "application/x-www-form-urlencoded; charset=utf-8",
                        )
                    }
                try {
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    val text =
                        (if (code in 200..299) connection.inputStream else connection.errorStream)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            .orEmpty()
                    if (code !in 200..299) error("路径规划返回 HTTP $code")
                    parse(text)
                } finally {
                    connection.disconnect()
                }
            }
        }

    /**
     * 解析响应。抽出来是为了能离线单测——报文里的数字都是**字符串**，
     * 而且 v5 把耗时挪进了 `cost.duration`，两种形状都要认。
     */
    internal fun parse(text: String): RouteEstimate {
        val response = json.decodeFromString<ResponseDto>(text)
        if (response.status != "1") {
            error("路径规划失败：${response.info.ifBlank { response.infocode }}")
        }
        val path = response.route?.paths?.firstOrNull() ?: error("没有可用路线")
        val distance = path.distance.toDoubleOrNull() ?: error("缺少距离")
        val duration =
            (path.duration.ifBlank { path.cost?.duration.orEmpty() }).toLongOrNull()
                ?: error("缺少时长")
        return RouteEstimate(distanceMeters = distance, durationSeconds = duration)
    }

    private fun GeoPoint.format(): String =
        String.format(Locale.US, "%.6f,%.6f", longitude, latitude)

    // ---- 报文 ----

    @Serializable
    private data class ResponseDto(
        val status: String = "",
        val info: String = "",
        val infocode: String = "",
        val route: RouteDto? = null,
    )

    @Serializable
    private data class RouteDto(
        val paths: List<PathDto> = emptyList(),
    )

    @Serializable
    private data class PathDto(
        val distance: String = "",
        val duration: String = "",
        /** v5 把耗时放在这里。 */
        val cost: CostDto? = null,
    )

    @Serializable
    private data class CostDto(
        val duration: String = "",
    )

    private companion object {
        const val ENDPOINT = "https://restapi.amap.com/v3/direction/driving"
        const val CONNECT_TIMEOUT_MS = 5_000
        const val READ_TIMEOUT_MS = 5_000

        val json = Json { ignoreUnknownKeys = true }
    }
}
