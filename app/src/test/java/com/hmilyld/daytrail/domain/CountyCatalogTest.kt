package com.hmilyld.daytrail.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CountyCatalogTest {
    private fun visit(
        code: String,
        county: String,
        cityCode: String,
        city: String,
        provinceCode: String,
        province: String,
        days: Int = 1,
    ) = CountyVisit(
        countyCode = code,
        countyName = county,
        cityCode = cityCode,
        cityName = city,
        provinceCode = provinceCode,
        provinceName = province,
        visitDays = days,
        stayCount = days * 2,
        lastMs = 0L,
    )

    @Test
    fun `counties are grouped into city and province`() {
        val groups =
            CountyCatalog.group(
                listOf(
                    visit("310115", "浦东新区", "310100", "上海市", "310000", "上海市"),
                    visit("440304", "福田区", "440300", "深圳市", "440000", "广东省"),
                    visit("440305", "南山区", "440300", "深圳市", "440000", "广东省"),
                ),
            )

        assertEquals(2, groups.size)
        val guangdong = groups.first { it.code == "440000" }
        assertEquals(2, guangdong.countyCount)
        assertEquals(1, guangdong.cities.size)
        assertEquals(
            2,
            guangdong.cities
                .single()
                .counties.size,
        )
    }

    @Test
    fun `provinces are ordered by county count`() {
        val groups =
            CountyCatalog.group(
                listOf(
                    visit("310115", "浦东新区", "310100", "上海市", "310000", "上海市"),
                    visit("440304", "福田区", "440300", "深圳市", "440000", "广东省"),
                    visit("440305", "南山区", "440300", "深圳市", "440000", "广东省"),
                ),
            )

        assertEquals("440000", groups.first().code)
        assertEquals("310000", groups.last().code)
    }

    @Test
    fun `municipality without a city name falls back to the province name`() {
        val groups =
            CountyCatalog.group(
                listOf(
                    visit("110105", "朝阳区", "110100", "", "110000", "北京市"),
                ),
            )

        val city = groups.single().cities.single()
        assertEquals("北京市", city.name)
    }

    @Test
    fun `counties are grouped by city code not by name`() {
        val groups =
            CountyCatalog.group(
                listOf(
                    visit("440304", "福田区", "440300", "深圳市", "440000", "广东省"),
                    visit("350203", "思明区", "350200", "厦门市", "350000", "福建省"),
                ),
            )

        assertEquals(2, groups.size)
        assertTrue(groups.all { it.cities.size == 1 })
    }

    @Test
    fun `empty input produces no groups`() {
        assertTrue(CountyCatalog.group(emptyList()).isEmpty())
    }

    @Test
    fun `total county count is a plausible national figure`() {
        assertTrue(CountyCatalog.TOTAL_COUNTIES in 2_000..3_500)
    }

    @Test
    fun `rows flatten the hierarchy and fold duplicated city names`() {
        val groups =
            CountyCatalog.group(
                listOf(
                    visit("110105", "朝阳区", "110100", "", "110000", "北京市"),
                    visit("440304", "福田区", "440300", "深圳市", "440000", "广东省"),
                ),
            )
        val rows = CountyCatalog.rows(groups)

        // 广东在前（每个省一个县，按输入顺序稳定）；深圳单独占一行。
        assertEquals(2, rows.count { it is CountyRow.Province })
        assertEquals(1, rows.count { it is CountyRow.City })
        // 北京的市级名字与省名相同，被折叠掉。
        val countyRows = rows.filterIsInstance<CountyRow.County>()
        assertEquals(2, countyRows.size)
    }
}
