package com.hmilyld.daytrail.ui.screens.trip

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.TripSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 行程列表状态。
 *
 * [loading] 不能省：行程要按全部天与停留归并，数据量大时要跑一会儿；
 * 直接用空列表做初始值，用户会先看到「还没有行程」再看到列表（历史页同理）。
 */
@Immutable
data class TripsUiState(
    val trips: List<TripSummary> = emptyList(),
    val loading: Boolean = true,
)

/** 全部行程。数据由仓库按天与停留实时归并，不落库。 */
class TripsViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    val uiState: StateFlow<TripsUiState> =
        repository
            .observeTrips()
            .map { TripsUiState(trips = it, loading = false) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = TripsUiState(),
            )
}
