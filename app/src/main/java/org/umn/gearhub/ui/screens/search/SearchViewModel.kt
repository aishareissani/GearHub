package org.umn.gearhub.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.repository.BookingRepository
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.data.sync.SyncScheduler

data class SearchUiState(
    val gears: List<Gear> = emptyList(),
    val bookings: List<Booking> = emptyList(),
    val syncState: SyncIndicatorState = SyncIndicatorState.Offline,
    val isLoading: Boolean = false
)

class SearchViewModel(
    gearRepository: GearRepository,
    bookingRepository: BookingRepository,
    syncScheduler: SyncScheduler
) : ViewModel() {
    val uiState: StateFlow<SearchUiState> = combine(
        gearRepository.observeAll(),
        bookingRepository.observeAll(),
        syncScheduler.syncIndicatorState
    ) { gears, bookings, sync ->
        SearchUiState(gears = gears, bookings = bookings, syncState = sync)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(syncState = syncScheduler.syncIndicatorState.value, isLoading = true)
    )
}
