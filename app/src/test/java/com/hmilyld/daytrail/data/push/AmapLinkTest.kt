package com.hmilyld.daytrail.data.push

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmapLinkTest {
    private val point = GeoPoint(31.2304, 121.4737)

    @Test
    fun `link carries gcj02 position and coordinate system`() {
        val url = AmapLink.marker(point, "公司")

        assertTrue(url.startsWith("https://uri.amap.com/marker?"))
        // 经度在前、纬度在后，六位小数
        assertTrue(url.contains("position=121.473700,31.230400"))
        // 库内已经是 GCJ-02，链接必须声明为高德坐标，否则会再偏一次
        assertTrue(url.contains("coordinate=gaode"))
    }

    @Test
    fun `place name is url encoded`() {
        val url = AmapLink.marker(point, "公司")

        assertTrue(url.contains("name=%E5%85%AC%E5%8F%B8"))
    }

    @Test
    fun `unnamed point omits the name parameter`() {
        val url = AmapLink.marker(point, null)

        assertFalse(url.contains("&name="))
    }
}
