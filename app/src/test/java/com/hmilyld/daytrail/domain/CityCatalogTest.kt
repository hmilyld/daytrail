package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CityCatalogTest {
    private fun unit(
        code: String,
        name: String,
        cityCode: String,
        cityName: String,
        provinceCode: String,
        provinceName: String,
        days: Int = 1,
    ) = CityUnit(
        unitCode = code,
        unitName = name,
        cityCode = cityCode,
        cityName = cityName,
        provinceCode = provinceCode,
        provinceName = provinceName,
        visitDays = days,
        stayCount = days * 2,
        lastMs = 0L,
    )

    private fun guangdongShenzhen(days: Int = 18) =
        unit("440300", "深圳市", "440300", "深圳市", "440000", "广东省", days)

    private fun guangdongGuangzhou(days: Int = 12) =
        unit("440100", "广州市", "440100", "广州市", "440000", "广东省", days)

    private fun jiangsuSuzhou(days: Int = 6) =
        unit("320500", "苏州市", "320500", "苏州市", "320000", "江苏省", days)

    private fun jiangsuKunshan(days: Int = 4) =
        unit("320583", "昆山市", "320500", "苏州市", "320000", "江苏省", days)

    @Test
    fun `district stays are grouped into the prefecture city`() {
        val groups = CityCatalog.group(listOf(guangdongShenzhen()))
        val city = groups.single().cities.single()

        assertEquals("深圳市", city.name)
        assertEquals(18, city.selfDays)
        assertTrue(city.counties.isEmpty())
    }

    @Test
    fun `county level city is a child of its prefecture, not merged into it`() {
        val groups = CityCatalog.group(listOf(jiangsuSuzhou(), jiangsuKunshan()))
        val city = groups.single().cities.single()

        assertEquals("苏州市", city.name)
        assertEquals(6, city.selfDays)
        assertEquals(listOf("昆山市"), city.counties.map { it.unitName })
    }

    @Test
    fun `municipality folds into a single row`() {
        val beijing =
            unit("110100", "北京市", "110100", "北京市", "110000", "北京市", days = 26)
        val groups = CityCatalog.group(listOf(beijing))

        val province = groups.single()
        assertEquals("北京市", province.name)
        assertEquals(26, province.selfDays)
        assertTrue(province.cities.isEmpty())
        assertTrue(province.counties.isEmpty())
    }

    @Test
    fun `direct administered county sits under the province without a fake city row`() {
        // 济源市：city 名在 regeo 里是「省直辖县级行政区划」，归一后等于省名。
        val jiyuan =
            unit("419001", "济源市", "419000", "河南省", "410000", "河南省", days = 3)
        val groups = CityCatalog.group(listOf(jiyuan))

        val province = groups.single()
        assertNull("没有市区天数时不能显示 0 天", province.selfDays)
        assertTrue(province.cities.isEmpty())
        assertEquals(listOf("济源市"), province.counties.map { it.unitName })
    }

    @Test
    fun `direct administered county stays at the province when other cities exist`() {
        // 河南同时有郑州与济源：济源那一组的市名同样是省名，不能画成
        // 「河南省 → 河南省」，必须直接挂在省下面。
        val zhengzhou =
            unit("410100", "郑州市", "410100", "郑州市", "410000", "河南省", days = 8)
        val jiyuan =
            unit("419001", "济源市", "419000", "河南省", "410000", "河南省", days = 3)
        val groups = CityCatalog.group(listOf(zhengzhou, jiyuan))

        val province = groups.single()
        assertEquals("河南省", province.name)
        assertNull(province.selfDays)
        assertEquals(listOf("郑州市"), province.cities.map { it.name })
        assertEquals(listOf("济源市"), province.counties.map { it.unitName })

        val rows = CityCatalog.rows(groups, emptySet())
        assertEquals(3, rows.size)
        assertEquals("河南省", (rows[0] as CityRow.Province).name)
        assertEquals("郑州市", (rows[1] as CityRow.City).name)
        assertEquals("济源市", (rows[2] as CityRow.County).name)
    }

    @Test
    fun `rows show cities and hide counties until expanded`() {
        val groups = CityCatalog.group(listOf(jiangsuSuzhou(), jiangsuKunshan()))

        val collapsed = CityCatalog.rows(groups, emptySet())
        assertEquals(2, collapsed.size)
        assertTrue(collapsed[1] is CityRow.City)

        val expanded = CityCatalog.rows(groups, setOf("320500"))
        assertEquals(3, expanded.size)
        assertEquals(
            "昆山市",
            (expanded.last() as CityRow.County).name,
        )
    }

    @Test
    fun `provinces are ordered by how many units they contain`() {
        val groups =
            CityCatalog.group(
                listOf(guangdongShenzhen(), guangdongGuangzhou(), jiangsuSuzhou()),
            )

        assertEquals("广东省", groups.first().name)
        assertEquals(2, groups.first().unitCount)
    }

    @Test
    fun `county suffix rules treat autonomous areas as county level`() {
        assertTrue(CityUnitRules.isCountyLevel("昆山市"))
        assertTrue(CityUnitRules.isCountyLevel("淳安县"))
        assertTrue(CityUnitRules.isCountyLevel("阿鲁科尔沁旗"))
        assertTrue(CityUnitRules.isCountyLevel("神农架林区"))
        assertTrue(CityUnitRules.isCountyLevel("六枝特区"))
        // 市辖区不是县级单位：它归所属地级市。
        assertTrue(!CityUnitRules.isCountyLevel("南山区"))
        assertTrue(!CityUnitRules.isCountyLevel(null))
    }

    @Test
    fun `city name falls back to the province when the provider leaves it blank`() {
        assertEquals("北京市", CityUnitRules.cityName(null, "北京市"))
        assertEquals("北京市", CityUnitRules.cityName("", "北京市"))
        // 省直辖县级市给的名字不能用，否则列表里会出现「省直辖县级行政区划」。
        assertEquals("河南省", CityUnitRules.cityName("省直辖县级行政区划", "河南省"))
        assertEquals("苏州市", CityUnitRules.cityName("苏州市", "江苏省"))
    }

    @Test
    fun `stays of the same day collapse into one row`() {
        val first = DayKey("2026-03-12")
        val second = DayKey("2026-03-11")
        val days =
            CityVisits.byDay(
                listOf(
                    CityVisit(first, 100, 200, "昆山市"),
                    CityVisit(first, 300, 400, "昆山市"),
                    CityVisit(first, 50, 60, "苏州市"),
                    CityVisit(second, 10, 20, "昆山市"),
                ),
            )

        assertEquals(2, days.size)
        assertEquals(first, days.first().dayKey)
        // 单位去重、保持出现顺序；起止取全天极值。
        assertEquals(listOf("昆山市", "苏州市"), days.first().units)
        assertEquals(50, days.first().startMs)
        assertEquals(400, days.first().endMs)
        assertEquals(3, days.first().stayCount)
        assertEquals(1, days.last().stayCount)
    }
}
