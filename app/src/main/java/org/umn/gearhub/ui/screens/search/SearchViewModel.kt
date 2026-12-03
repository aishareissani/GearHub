package org.umn.gearhub.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.data.sync.SyncScheduler

data class SearchUiState(
    val gears: List<Gear> = emptyList(),
    val syncState: SyncIndicatorState = SyncIndicatorState.Offline,
    val isLoading: Boolean = false
)

class SearchViewModel(
    gearRepository: GearRepository,
    syncScheduler: SyncScheduler
) : ViewModel() {
    val uiState: StateFlow<SearchUiState> = combine(
        gearRepository.observeAll(),
        syncScheduler.syncIndicatorState
    ) { gears, sync ->
        SearchUiState(gears = gears, syncState = sync)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(syncState = syncScheduler.syncIndicatorState.value, isLoading = true)
    )
}
