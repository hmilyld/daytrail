package com.hmilyld.daytrail.data.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrivingRouteClientTest {
    private val client = DrivingRouteClient(apiKey = "test-key")

    @Test
    fun `parses the v3 path`() {
        val text =
            """{"status":"1","info":"OK","infocode":"10000",
               "route":{"paths":[{"distance":"8234","duration":"1560"}]}}"""

        val route = client.parse(text)

        assertEquals(8234.0, route.distanceMeters, 0.001)
        assertEquals(1560L, route.durationSeconds)
    }

    @Test
    fun `parses duration nested under cost`() {
        // v5 把耗时挪进了 cost.duration，两种形状都要认
        val text =
            """{"status":"1","route":{"paths":[{"distance":"1200","cost":{"duration":"240"}}]}}"""

        val route = client.parse(text)

        assertEquals(1200.0, route.distanceMeters, 0.001)
        assertEquals(240L, route.durationSeconds)
    }

    @Test
    fun `failed status is an error`() {
        val text = """{"status":"0","info":"INVALID_USER_KEY","infocode":"10001"}"""

        assertTrue(runCatching { client.parse(text) }.isFailure)
    }

    @Test
    fun `empty paths is an error`() {
        val text = """{"status":"1","route":{"paths":[]}}"""

        assertTrue(runCatching { client.parse(text) }.isFailure)
    }

    @Test
    fun `missing duration is an error`() {
        val text = """{"status":"1","route":{"paths":[{"distance":"900"}]}}"""

        assertTrue(runCatching { client.parse(text) }.isFailure)
    }

    @Test
    fun `blank key means not configured`() {
        assertFalse(DrivingRouteClient(apiKey = "").configured)
        assertTrue(client.configured)
    }
}
