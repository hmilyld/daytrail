package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey

/**
 * 一个到访单位。
 *
 * 单位取「停留落在哪一级」：市辖区归它所属的地级市，县 / 县级市 / 旗 / 林区 / 特区
 * 自成一体。这样「去过哪些城市」既能包含深圳，也能包含昆山，而不会出现
 * 「去过的县」这种把行政区划层级直接当产品单位的说法。
 */
data class CityUnit(
    val unitCode: String,
    val unitName: String,
    val cityCode: String,
    val cityName: String,
    val provinceCode: String,
    val provinceName: String,
    val visitDays: Int,
    val stayCount: Int,
    val lastMs: Long,
) {
    /** 这一行代表的是地级市本身（停留发生在它的市辖区里）。 */
    val belongsToCityItself: Boolean get() = unitCode == cityCode
}

/** 一个地级市的全域汇总。 */
data class CityTotals(
    val visitDays: Int,
    val stayCount: Int,
    /** 没有任何停顿时为 null。 */
    val lastMs: Long?,
)

/** 城市详情地图上的一个地点标记。 */
data class CityPlace(
    val id: Long,
    val label: String?,
    val latitude: Double,
    val longitude: Double,
)

/** 城市详情里的一条到访。 */
data class CityVisit(
    val dayKey: DayKey,
    val startMs: Long,
    val endMs: Long,
    /** 这一条发生在哪个单位：县级单位名，或市辖区所属的市名。 */
    val unitName: String,
)

/** 列表里的一行。顺序与层级由 [CityCatalog.rows] 定好，界面只负责画。 */
sealed interface CityRow {
    data class Province(
        val name: String,
        /** 直辖市把市区的天数直接挂在这一层。 */
        val selfDays: Int?,
        val unitCount: Int,
    ) : CityRow

    data class City(
        val code: String,
        val name: String,
        val selfDays: Int,
        val countyCount: Int,
        val expandable: Boolean,
    ) : CityRow

    data class County(
        val cityCode: String,
        val cityName: String,
        val name: String,
        val visitDays: Int,
        val stayCount: Int,
    ) : CityRow
}

/** 省下面的地级市。 */
data class CityCityNode(
    val code: String,
    val name: String,
    val selfDays: Int,
    val counties: List<CityUnit>,
)

/**
 * 一个省下面看到的东西。
 *
 * 直辖市只有 [selfDays]；省直辖县级市只有 [counties]；普通省份是 [cities] 加上
 * [selfDays] 为 null 的省行。
 */
data class CityProvinceNode(
    val code: String,
    val name: String,
    val selfDays: Int?,
    val cities: List<CityCityNode>,
    val counties: List<CityUnit>,
    val unitCount: Int,
)

/**
 * 到访单位的名称规则。
 *
 * 与 `TrackDaos` 里那段 CASE 必须保持一致：SQL 决定「按哪一级聚合」，
 * 这里决定「这一行叫什么」。两边都只看名称后缀，因为库里没有行政区划码表。
 */
object CityUnitRules {
    /** 这些后缀代表县级单位；「区」不在其中——市辖区归它所属的地级市。 */
    private val COUNTY_SUFFIXES = listOf("市", "县", "旗", "林区", "特区")

    fun isCountyLevel(district: String?): Boolean =
        district?.let { name -> COUNTY_SUFFIXES.any { name.endsWith(it) } } == true

    /**
     * 市名：高德对直辖市与省直辖县级市给的名字不能用（空，或「省直辖县级行政区划」），
     * 这时退回省名，界面才不会出现「省直辖县级行政区划」这种条目。
     */
    fun cityName(
        city: String?,
        province: String?,
    ): String =
        city?.takeIf { it.isNotBlank() && !it.contains("省直辖") }
            ?: province.orEmpty()

    /** 列表与详情里显示的单位名。 */
    fun unitName(
        district: String?,
        city: String?,
        province: String?,
    ): String {
        if (isCountyLevel(district)) return district.orEmpty()
        val cityName = cityName(city, province)
        return cityName.ifBlank { district.orEmpty() }
    }
}

/** 城市详情里的一天。同一天多次停留合成一行。 */
data class CityVisitDay(
    val dayKey: DayKey,
    /** 这一天停留过的单位，去重后保持出现顺序。 */
    val units: List<String>,
    val startMs: Long,
    val endMs: Long,
    val stayCount: Int,
)

object CityVisits {
    /**
     * 按天聚合，最新的在前。
     *
     * 城市详情里一天常有「公司 → 家」两次停留，逐条列出来只是把同一件事
     * 说两遍；合成一行后日期、地点范围与整天的起止时间才读得出来。
     */
    fun byDay(visits: List<CityVisit>): List<CityVisitDay> =
        visits
            .groupBy { it.dayKey }
            .map { (day, rows) ->
                CityVisitDay(
                    dayKey = day,
                    units = rows.map { it.unitName }.filter { it.isNotBlank() }.distinct(),
                    startMs = rows.minOf { it.startMs },
                    endMs = rows.maxOf { it.endMs },
                    stayCount = rows.size,
                )
            }.sortedByDescending { it.dayKey.value }
}

/**
 * 到访城市的整理规则。
 *
 * 三点必须照做：
 * - 单位由名称后缀判定（见 `TrackDaos.observeCityUnits` 的 CASE），这里只做分组；
 * - **直辖市折叠**：省名与市名相同时不画「北京市 → 北京市」，市区天数并进省行；
 * - **省直辖县级市不画成城市**：河南的济源、湖北的仙桃、海南的琼海都挂在省行下面，
 *   即使同一个省里还有郑州 / 武汉 / 海口。判据是「这一组的市名 == 省名」，
 *   不是「全省所有城市都同名」——后者在省里还有普通城市时会漏判。
 * - **市行只算市区**：昆山的天数不并进苏州，否则列表里两行会互相矛盾。
 *
 * 名称可能为空（高德对直辖市不给 `city`），所有回退都在这里做完，界面不写兜底逻辑。
 */
object CityCatalog {
    fun group(units: List<CityUnit>): List<CityProvinceNode> {
        val byProvince = LinkedHashMap<String, MutableList<CityUnit>>()
        units.forEach { unit ->
            byProvince.getOrPut(unit.provinceCode) { mutableListOf() } += unit
        }

        return byProvince
            .map { (provinceCode, provinceUnits) -> buildProvince(provinceCode, provinceUnits) }
            .sortedByDescending { province -> province.unitCount }
    }

    /**
     * 一个省：先按地级市分组，再把「不是一座城市」的组挂到省这一层。
     *
     * 「不是一座城市」= 归一后的市名等于省名：
     * - 直辖市：整组都是市辖区，组里的市区天数并进省行，省下没有县行；
     * - 省直辖县级市：组里全是县级单位，全部作为县行挂在省下面。
     *
     * 这两件事在同一个省里可以同时存在（湖北有武汉，也有仙桃 / 神农架），
     * 所以判据必须逐组做，不能要求全省同名。
     */
    private fun buildProvince(
        provinceCode: String,
        units: List<CityUnit>,
    ): CityProvinceNode {
        val provinceName = units.first().provinceName
        val byCity = LinkedHashMap<String, MutableList<CityUnit>>()
        units.forEach { unit ->
            byCity.getOrPut(unit.cityCode) { mutableListOf() } += unit
        }

        val groups = byCity.values.toList()
        val direct = groups.filter { group -> group.first().cityName == provinceName }
        val cities =
            groups
                .filterNot { group -> group.first().cityName == provinceName }
                .map { group -> buildCity(group.first().cityCode, group) }
                .sortedByDescending { city ->
                    city.selfDays + city.counties.sumOf { county -> county.visitDays }
                }
        val directSelfDays =
            direct.sumOf { group ->
                group.filter { unit -> unit.belongsToCityItself }.sumOf { unit -> unit.visitDays }
            }
        val counties =
            direct
                .flatMap { group -> group.filterNot { unit -> unit.belongsToCityItself } }
                .sortedByDescending { unit -> unit.visitDays }

        return CityProvinceNode(
            code = provinceCode,
            name = provinceName,
            selfDays = directSelfDays.takeIf { it > 0 },
            cities = cities,
            counties = counties,
            unitCount = units.size,
        )
    }

    private fun buildCity(
        cityCode: String,
        units: List<CityUnit>,
    ): CityCityNode {
        val selfDays =
            units.filter { unit -> unit.belongsToCityItself }.sumOf { unit -> unit.visitDays }
        val counties =
            units
                .filterNot { unit -> unit.belongsToCityItself }
                .sortedByDescending { unit -> unit.visitDays }
        return CityCityNode(
            code = cityCode,
            name = units.first().cityName,
            selfDays = selfDays,
            counties = counties,
        )
    }

    /**
     * 展平成列表项。
     *
     * 省默认展开，地级市默认收起：23 座城市里县行只占少数，全展开会把列表拉得很长。
     * [expandedCities] 存的是地级市的 code。
     */
    fun rows(
        provinces: List<CityProvinceNode>,
        expandedCities: Set<String>,
    ): List<CityRow> {
        val rows = mutableListOf<CityRow>()
        provinces.forEach { province ->
            rows +=
                CityRow.Province(
                    name = province.name,
                    selfDays = province.selfDays,
                    unitCount = province.unitCount,
                )
            province.cities.forEach { city ->
                rows +=
                    CityRow.City(
                        code = city.code,
                        name = city.name,
                        selfDays = city.selfDays,
                        countyCount = city.counties.size,
                        expandable = city.counties.isNotEmpty(),
                    )
                if (city.code in expandedCities) {
                    city.counties.forEach { county ->
                        rows +=
                            CityRow.County(
                                cityCode = city.code,
                                cityName = city.name,
                                name = county.unitName,
                                visitDays = county.visitDays,
                                stayCount = county.stayCount,
                            )
                    }
                }
            }
            province.counties.forEach { county ->
                rows +=
                    CityRow.County(
                        cityCode = county.cityCode,
                        cityName = county.cityName,
                        name = county.unitName,
                        visitDays = county.visitDays,
                        stayCount = county.stayCount,
                    )
            }
        }
        return rows
    }
}
