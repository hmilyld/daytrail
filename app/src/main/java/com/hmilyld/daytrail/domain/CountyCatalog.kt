package com.hmilyld.daytrail.domain

/**
 * 一个县的到访统计。
 *
 * 数据来自「该县里的地点 + 这些地点的停留段」，不是边界计算：
 * 没有县界就枚举不出「途经」，只有停留过的县才会出现。
 */
data class CountyVisit(
    val countyCode: String,
    val countyName: String,
    val cityCode: String?,
    val cityName: String,
    val provinceCode: String?,
    val provinceName: String,
    val visitDays: Int,
    val stayCount: Int,
    val lastMs: Long,
)

/** 一个市下面的县。 */
data class CountyCityGroup(
    val code: String,
    val name: String,
    val counties: List<CountyVisit>,
)

/** 一个省下面的市。 */
data class CountyProvinceGroup(
    val code: String,
    val name: String,
    val cities: List<CountyCityGroup>,
    val countyCount: Int,
)

/**
 * 列表里的一行。界面只负责画，顺序与层级折叠都在 [CountyCatalog.rows] 里定好。
 *
 * 直辖市的高德返回常常不给 `city`，市的名称会回退成省名；两层同名时
 * 折叠掉市这一行，用户不会看到「北京市 / 北京市 / 朝阳区」。
 */
sealed interface CountyRow {
    data class Province(
        val name: String,
        val countyCount: Int,
    ) : CountyRow

    data class City(
        val name: String,
    ) : CountyRow

    data class County(
        val visit: CountyVisit,
    ) : CountyRow
}

object CountyCatalog {
    /**
     * 全国县级行政区数量。
     *
     * 口径是民政部行政区划代码表（一年一版）。分母写死是有意的：
     * 每次打开都去算一遍既不可能也没有意义，而这个数字必须能被解释，
     * 所以版本与来源写在 `docs/overview.md` 里。
     */
    const val TOTAL_COUNTIES = 2_844

    /**
     * 分组：省 → 市 → 县。
     *
     * 层级完全由 adcode 推，不需要行政区划码表。名称可能为空——
     * 界面负责兜底文案，这里只做分组与顺序，不写中文。
     */

    fun group(visits: List<CountyVisit>): List<CountyProvinceGroup> {
        val provinces = LinkedHashMap<String, Pair<String, MutableList<CountyVisit>>>()
        visits.forEach { visit ->
            val key = visit.provinceCode.orEmpty()
            val entry = provinces.getOrPut(key) { visit.provinceName to mutableListOf() }
            entry.second += visit
        }

        return provinces
            .map { (provinceCode, province) ->
                val provinceName = province.first
                val cities = LinkedHashMap<String, Pair<String, MutableList<CountyVisit>>>()
                province.second.forEach { visit ->
                    val key = visit.cityCode.orEmpty()
                    val cityName = visit.cityName.ifBlank { provinceName }
                    val entry = cities.getOrPut(key) { cityName to mutableListOf() }
                    entry.second += visit
                }
                CountyProvinceGroup(
                    code = provinceCode,
                    name = provinceName,
                    cities =
                        cities.map { (cityCode, city) ->
                            CountyCityGroup(
                                code = cityCode,
                                name = city.first,
                                counties = city.second,
                            )
                        },
                    countyCount = province.second.size,
                )
            }.sortedByDescending { it.countyCount }
    }

    /** 展平成列表项：省一行、市一行、每个县一行。 */
    fun rows(groups: List<CountyProvinceGroup>): List<CountyRow> {
        val rows = mutableListOf<CountyRow>()
        groups.forEach { province ->
            rows += CountyRow.Province(name = province.name, countyCount = province.countyCount)
            province.cities.forEach { city ->
                if (city.name != province.name) {
                    rows += CountyRow.City(name = city.name)
                }
                city.counties.forEach { visit -> rows += CountyRow.County(visit) }
            }
        }
        return rows
    }
}
