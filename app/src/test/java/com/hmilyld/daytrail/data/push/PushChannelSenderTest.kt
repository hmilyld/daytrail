package com.hmilyld.daytrail.data.push

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushChannelSenderTest {
    private val payload =
        PushPayload(
            title = "我出发了",
            body = "距离家 6.2 km，约 18 分钟到",
            mapUrl = "https://uri.amap.com/marker?position=121.47,31.23",
            latitude = 31.2304,
            longitude = 121.4737,
            sentAtMs = 1_700_000_000_000L,
        )

    private fun channel(
        kind: PushChannelKind,
        endpoint: String,
        secret: String = "",
        topic: String = "",
        headerName: String = "",
        method: String = "POST",
        bodyTemplate: String = "",
        contentType: String = "application/json; charset=utf-8",
    ): PushChannel =
        PushChannel(
            id = "1",
            name = "爱人",
            kind = kind,
            endpoint = endpoint,
            secret = secret,
            topic = topic,
            headerName = headerName,
            method = method,
            bodyTemplate = bodyTemplate,
            contentType = contentType,
        )

    private fun body(request: PushRequest): Map<String, String> =
        Json
            .parseToJsonElement(request.body.orEmpty())
            .jsonObject
            .mapValues { it.value.jsonPrimitive.content }

    @Test
    fun `bark posts to push with device key`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(PushChannelKind.BARK, "https://api.day.app/", secret = "deviceKey"),
                payload,
            )!!

        assertEquals("https://api.day.app/push", request.url)
        val json = body(request)
        assertEquals("deviceKey", json["device_key"])
        assertEquals("我出发了", json["title"])
        // 点击通知直接打开地图，比把链接塞进正文更好点
        assertEquals(payload.mapUrl, json["url"])
    }

    @Test
    fun `bark without a key is not sent`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")

        assertNull(
            sender.requestFor(
                channel(PushChannelKind.BARK, "https://api.day.app"),
                payload,
            ),
        )
    }

    @Test
    fun `ntfy publishes json to the server root`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(PushChannelKind.NTFY, "https://ntfy.sh/", topic = "topic-abc"),
                payload,
            )!!

        assertEquals("https://ntfy.sh", request.url)
        val json = body(request)
        assertEquals("topic-abc", json["topic"])
        assertEquals("我出发了", json["title"])
        assertEquals(payload.body, json["message"])
        // 中文标题不能塞 header，只能走 JSON
        assertFalse(request.headers.containsKey("Authorization"))
    }

    @Test
    fun `ntfy sends a bearer token when configured`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(
                    PushChannelKind.NTFY,
                    "https://ntfy.sh",
                    secret = "tk",
                    topic = "topic-abc",
                ),
                payload,
            )!!

        assertEquals("Bearer tk", request.headers["Authorization"])
    }

    @Test
    fun `ntfy without a topic is not sent`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")

        assertNull(
            sender.requestFor(channel(PushChannelKind.NTFY, "https://ntfy.sh"), payload),
        )
    }

    @Test
    fun `webhook carries structured location`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(PushChannelKind.WEBHOOK, "https://example.com/hook"),
                payload,
            )!!

        assertEquals("https://example.com/hook", request.url)
        val json = body(request)
        assertEquals("31.2304", json["lat"])
        assertEquals("121.4737", json["lon"])
        assertEquals(payload.mapUrl, json["mapUrl"])
        assertTrue(request.headers.isEmpty())
    }

    @Test
    fun `webhook can carry a custom auth header`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(
                    PushChannelKind.WEBHOOK,
                    "https://example.com/hook",
                    secret = "token",
                    headerName = "X-Token",
                ),
                payload,
            )!!

        assertEquals("token", request.headers["X-Token"])
    }

    @Test
    fun `custom request body is rendered from the template`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(
                    PushChannelKind.WEBHOOK,
                    "https://example.com/hook",
                    bodyTemplate = """{"t":"{标题}","c":"{正文}","lat":"{纬度}"}""",
                ),
                payload.copy(
                    values =
                        mapOf(
                            "标题" to "我出发了",
                            "正文" to "正文内容",
                            "纬度" to "31.230400",
                        ),
                ),
            )!!

        assertEquals("""{"t":"我出发了","c":"正文内容","lat":"31.230400"}""", request.body)
    }

    @Test
    fun `custom request method and content type are applied`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(
                    PushChannelKind.WEBHOOK,
                    "https://example.com/hook",
                    method = "PUT",
                    bodyTemplate = "a={正文}",
                ),
                payload,
            )!!

        assertEquals("PUT", request.method)
        assertEquals("application/json; charset=utf-8", request.contentType)
    }

    @Test
    fun `GET sends no body`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(PushChannelKind.WEBHOOK, "https://example.com/hook", method = "GET"),
                payload,
            )!!

        assertNull(request.body)
        assertNull(request.contentType)
    }

    @Test
    fun `variables in the url are url encoded`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(PushChannelKind.WEBHOOK, "https://x.com/hook?p={地点}"),
                payload.copy(values = mapOf("地点" to "公司 大楼")),
            )!!

        // 空格编码成 +，中文按 UTF-8 百分号编码
        assertEquals("https://x.com/hook?p=%E5%85%AC%E5%8F%B8+%E5%A4%A7%E6%A5%BC", request.url)
    }

    @Test
    fun `json body escapes quotes and newlines`() {
        // 正文是多行的：不转义就会把 JSON 撑破，服务端只能回 400
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(
                    PushChannelKind.WEBHOOK,
                    "https://example.com/hook",
                    bodyTemplate = """{"c":"{正文}"}""",
                ),
                payload.copy(values = mapOf("正文" to "第一行\n第二行 \"引号\"")),
            )!!

        assertEquals("""{"c":"第一行\n第二行 \"引号\""}""", request.body)
    }

    @Test
    fun `form body url encodes values`() {
        val sender = PushChannelSender(FakeTransport(), "1.0")
        val request =
            sender.requestFor(
                channel(
                    PushChannelKind.WEBHOOK,
                    "https://example.com/hook",
                    bodyTemplate = "c={正文}&t=1",
                    contentType = "application/x-www-form-urlencoded",
                ),
                payload.copy(values = mapOf("正文" to "公司 大楼")),
            )!!

        assertEquals("c=%E5%85%AC%E5%8F%B8+%E5%A4%A7%E6%A5%BC&t=1", request.body)
    }

    @Test
    fun `successful response maps to sent`() =
        runTest {
            val sender = PushChannelSender(FakeTransport(), "1.0")

            val outcome =
                sender.send(channel(PushChannelKind.WEBHOOK, "https://example.com/hook"), payload)

            assertEquals(PushOutcome.Sent, outcome)
        }

    @Test
    fun `http status is reported with its code`() =
        runTest {
            val failure = PushHttpResult.Failure(PushFailureKind.HTTP_STATUS, 403)
            val sender = PushChannelSender(FakeTransport(failure), "1.0")

            val outcome =
                sender.send(
                    channel(PushChannelKind.BARK, "https://api.day.app", secret = "k"),
                    payload,
                )

            assertEquals(PushOutcome.Failed(PushFailureKind.HTTP_STATUS, 403), outcome)
        }

    @Test
    fun `incomplete config never leaves the device`() =
        runTest {
            val transport = FakeTransport()
            val sender = PushChannelSender(transport, "1.0")

            val outcome = sender.send(channel(PushChannelKind.BARK, "https://api.day.app"), payload)

            assertEquals(PushOutcome.Failed(PushFailureKind.INVALID_CONFIG), outcome)
            assertNull(transport.last)
        }

    @Test
    fun `plain http is rejected before opening a connection`() =
        runTest {
            val result = HttpUrlConnectionTransport().send(PushRequest(url = "http://example.com"))

            assertEquals(
                PushFailureKind.INVALID_CONFIG,
                (result as PushHttpResult.Failure).kind,
            )
        }

    private class FakeTransport(
        private val result: PushHttpResult = PushHttpResult.Success(200, "{}"),
    ) : PushTransport {
        var last: PushRequest? = null

        override suspend fun send(request: PushRequest): PushHttpResult {
            last = request
            return result
        }
    }
}
