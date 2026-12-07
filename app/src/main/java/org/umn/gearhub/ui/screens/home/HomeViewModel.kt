package org.umn.gearhub.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.data.sync.SyncScheduler

data class HomeUiState(
    val gears: List<Gear> = emptyList(),
    val rentals: List<Rental> = emptyList(),
    val syncState: SyncIndicatorState = SyncIndicatorState.Offline,
    val isLoading: Boolean = false
)

class HomeViewModel(
    gearRepository: GearRepository,
    rentalRepository: RentalRepository,
    private val syncScheduler: SyncScheduler
) : ViewModel() {
    val uiState: StateFlow<HomeUiState> = combine(
        gearRepository.observeAll(),
        rentalRepository.observeAll(),
        syncScheduler.syncIndicatorState
    ) { gears, rentals, sync ->
        HomeUiState(
            gears = gears,
            rentals = rentals,
            syncState = sync
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(syncState = syncScheduler.syncIndicatorState.value, isLoading = true)
    )

    fun triggerSync() {
        syncScheduler.enqueueSync()
    }
}
