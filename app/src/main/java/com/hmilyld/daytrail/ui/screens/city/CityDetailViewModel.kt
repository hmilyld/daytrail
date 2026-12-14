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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** 城市详情：单位是地级市全域。 */
@Immutable
data class CityDetailUiState(
    val loading: Boolean = true,
    val cityName: String = "",
    val provinceName: String = "",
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
 */
class CityDetailViewModel(
    repository: TrackRepository,
    cityCode: String,
    private val fallbackName: String,
) : ViewModel() {
    val uiState: StateFlow<CityDetailUiState> =
        combine(
            repository.observeCityTotals(cityCode),
            repository.observeCityUnitsOf(cityCode),
            repository.observeCityPlaces(cityCode),
            repository.observeCityVisits(cityCode, RECENT_VISITS),
        ) { totals, units, places, visits ->
            CityDetailUiState(
                loading = false,
                cityName = units.firstOrNull()?.cityName?.ifBlank { fallbackName } ?: fallbackName,
                provinceName = units.firstOrNull()?.provinceName.orEmpty(),
                totals = totals,
                units = units,
                places = places,
                visits = CityVisits.byDay(visits),
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CityDetailUiState(),
        )

    private companion object {
        const val RECENT_VISITS = 20
    }
}
