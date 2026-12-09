package com.hmilyld.daytrail.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PushUrlMaskTest {
    @Test
    fun `keeps host and drops the path`() {
        // Bark 的 device key 就在路径里，绝不能进日志
        assertEquals(
            "api.day.app",
            PushUrlMask.hostOf("https://api.day.app/AbCdEf123/标题"),
        )
    }

    @Test
    fun `keeps host and drops the query`() {
        assertEquals(
            "ntfy.sh",
            PushUrlMask.hostOf("https://ntfy.sh/topic-abc?auth=secret"),
        )
    }

    @Test
    fun `strips a numeric port`() {
        assertEquals("example.com", PushUrlMask.hostOf("https://example.com:8443/hook"))
    }

    @Test
    fun `keeps ipv6 brackets`() {
        // 不能把 [::1] 当成 host:port 截断
        assertEquals("[::1]", PushUrlMask.hostOf("https://[::1]/hook"))
    }

    @Test
    fun `strips user info`() {
        assertEquals("example.com", PushUrlMask.hostOf("https://user:pass@example.com/hook"))
    }

    @Test
    fun `tolerates a missing scheme`() {
        assertEquals("example.com", PushUrlMask.hostOf("example.com/hook"))
    }

    @Test
    fun `blank input returns empty`() {
        assertEquals("", PushUrlMask.hostOf("   "))
    }
}
