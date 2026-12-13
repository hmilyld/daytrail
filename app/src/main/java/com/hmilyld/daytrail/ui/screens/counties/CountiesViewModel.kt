package com.hmilyld.daytrail.ui.screens.counties

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.CountyCatalog
import com.hmilyld.daytrail.domain.CountyProvinceGroup
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** 去过的县。 */
@Immutable
data class CountiesUiState(
    val loading: Boolean = true,
    val groups: List<CountyProvinceGroup> = emptyList(),
    val countyCount: Int = 0,
)

/**
 * 到访县列表。
 *
 * 只有一条流：县是**派生数据**，由停留段 join 地点实时算出来，
 * 没有自己的表，也就不需要「什么时候重算」这类问题。
 */
class CountiesViewModel(
    repository: TrackRepository,
) : ViewModel() {
    val uiState: StateFlow<CountiesUiState> =
        repository
            .observeCountyVisits()
            .map { visits ->
                CountiesUiState(
                    loading = false,
                    groups = CountyCatalog.group(visits),
                    countyCount = visits.size,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = CountiesUiState(),
            )
}
