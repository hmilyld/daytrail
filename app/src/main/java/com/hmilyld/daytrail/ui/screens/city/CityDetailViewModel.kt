package com.hmilyld.daytrail.ui.screens.city

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.CityPlace
import com.hmilyld.daytrail.domain.CityTotals
import com.hmilyld.daytrail.domain.CityUnit
import com.hmilyld.daytrail.domain.CityVisitDay
import com.hmilyld.daytrail.domain.CityVisits
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** 城市详情：单位是地级市全域。 */
@Immutable
data class CityDetailUiState(
    val loading: Boolean = true,
    val cityName: String = "",
    val provinceName: String = "",
    /**
     * 这一页是「省直辖县级市」的集合，不是一座地级市。
     *
     * 河南的济源、湖北的仙桃 / 神农架、海南的琼海都落在省级直管代码里，
     * 这些单位没有所属地级市，标题不能显示成省名（见 `CityCatalog`）。
     */
    val directAdministrative: Boolean = false,
    val totals: CityTotals = CityTotals(visitDays = 0, stayCount = 0, lastMs = null),
    /** 全域拆到各区县；直辖市与省直辖的条目也在里面。 */
    val units: List<CityUnit> = emptyList(),
    val places: List<CityPlace> = emptyList(),
    /** 最近到访：一天一行，不是一段停留一行。 */
    val visits: List<CityVisitDay> = emptyList(),
)

/**
 * 城市详情。
 *
 * 与列表的口径不同：这里的数字是**地市全域**（含下辖县），一天在两个区县
 * 都有停留时只算一天——`observeCityTotals` 用 `COUNT(DISTINCT day_key)` 保证这一点。
 *
 * 省直辖县级市（济源、仙桃…）没有所属地级市，这一页就是该省直管单位的集合：
 * 标题用「省直辖」，副标题只写省名，数据仍按 `city_code` 聚合。
 *
 * **参数走 [load]，不放进构造函数**：`NavDisplay` 里 `viewModel()` 的容器是宿主
 * Activity、默认 key 是类名，构造函数里的参数只对第一次打开生效，之后点任何城市
 * 都会复用第一个实例（见 AGENTS 4.9.1）。`DayDetailScreen` 用的是同一套写法。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CityDetailViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    private val target = MutableStateFlow<Target?>(null)

    val uiState: StateFlow<CityDetailUiState> =
        target
            .filterNotNull()
            .flatMapLatest { current ->
                combine(
                    repository.observeCityTotals(current.code),
                    repository.observeCityUnitsOf(current.code),
                    repository.observeCityPlaces(current.code),
                    repository.observeCityVisits(current.code, RECENT_VISITS),
                ) { totals, units, places, visits ->
                    // 省直辖：整页都是县级单位，市名归一后就是省名。此时不能把
                    // 「河南省」既当标题又当副标题，标题用「省直辖」，副标题只写省。
                    val direct =
                        units.isNotEmpty() &&
                            units.none { it.belongsToCityItself } &&
                            units.first().cityName == units.first().provinceName
                    CityDetailUiState(
                        loading = false,
                        cityName =
                            if (direct) {
                                ""
                            } else {
                                units.firstOrNull()?.cityName?.ifBlank { current.name }
                                    ?: current.name
                            },
                        directAdministrative = direct,
                        provinceName = units.firstOrNull()?.provinceName.orEmpty(),
                        totals = totals,
                        units = units,
                        places = places,
                        visits = CityVisits.byDay(visits),
                    )
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = CityDetailUiState(),
            )

    fun load(
        cityCode: String,
        cityName: String,
    ) {
        if (target.value?.code == cityCode) return
        target.value = Target(cityCode, cityName)
    }

    private data class Target(
        val code: String,
        val name: String,
    )

    private companion object {
        const val RECENT_VISITS = 20
    }
}
