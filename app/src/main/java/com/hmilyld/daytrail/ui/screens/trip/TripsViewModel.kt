package com.hmilyld.daytrail.ui.screens.trip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.TripSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** 全部行程。数据由仓库按天与停留实时归并，不落库。 */
class TripsViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    val trips: StateFlow<List<TripSummary>> =
        repository
            .observeTrips()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )
}
