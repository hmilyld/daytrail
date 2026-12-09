package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CityLookupTest {
    @Test
    fun `recognises major city centres`() {
        assertEquals("上海", CityLookup.nearest(GeoPoint(31.2304, 121.4737)))
        assertEquals("杭州", CityLookup.nearest(GeoPoint(30.2741, 120.1551)))
        assertEquals("北京", CityLookup.nearest(GeoPoint(39.9042, 116.4074)))
    }

    @Test
    fun `returns null far away from any known city`() {
        assertNull(CityLookup.nearest(GeoPoint(0.0, 0.0)))
    }
}
