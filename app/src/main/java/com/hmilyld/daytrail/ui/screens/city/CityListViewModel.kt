package com.hmilyld.daytrail.ui.screens.city

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.CityCatalog
import com.hmilyld.daytrail.domain.CityProvinceNode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** 去过的城市。 */
@Immutable
data class CityListUiState(
    val loading: Boolean = true,
    val provinces: List<CityProvinceNode> = emptyList(),
    val unitCount: Int = 0,
    /** 展开的地级市 code。默认全收起：县行只占少数，全展开会把列表拉得很长。 */
    val expandedCities: Set<String> = emptySet(),
    /** 还没有行政区归属的地点：不参与统计，列表必须说明这一点。 */
    val missingRegionCount: Int = 0,
)

/**
 * 到访城市列表。
 *
 * 城市是**派生数据**：由停留段 join 地点实时算出来，没有自己的表，
 * 也就没有「什么时候重算」的问题。`place` 也一起订阅——地点补归属之后
 * 单位集合与「还有几个地点没归属」的提示必须同时变。
 */
class CityListViewModel(
    repository: TrackRepository,
) : ViewModel() {
    private val expanded = MutableStateFlow<Set<String>>(emptySet())

    val uiState: StateFlow<CityListUiState> =
        combine(
            repository.observeCityUnits(),
            repository.observePlaces(),
            expanded,
        ) { units, places, expandedCities ->
            CityListUiState(
                loading = false,
                provinces = CityCatalog.group(units),
                unitCount = units.size,
                expandedCities = expandedCities,
                missingRegionCount = places.count { it.place.countyCode == null },
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CityListUiState(),
        )

    fun toggleCity(code: String) {
        val current = expanded.value
        expanded.value = if (code in current) current - code else current + code
    }
}
