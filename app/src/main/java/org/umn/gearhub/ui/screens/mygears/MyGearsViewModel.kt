package org.umn.gearhub.ui.screens.mygears

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.data.sync.SyncScheduler
import java.time.LocalDate

data class MyGearsUiState(
    val gears: List<Gear> = emptyList(),
    val syncState: SyncIndicatorState = SyncIndicatorState.Offline,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

class MyGearsViewModel(
    ownerId: String?,
    ownerName: String,
    private val gearRepository: GearRepository,
    syncScheduler: SyncScheduler
) : ViewModel() {

    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<MyGearsUiState> = combine(
        gearRepository.observeByOwner(ownerId, ownerName),
        syncScheduler.syncIndicatorState,
        feedbackMessage,
        errorMessage
    ) { gears, sync, feedback, error ->
        MyGearsUiState(
            gears = gears,
            syncState = sync,
            feedbackMessage = feedback,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MyGearsUiState(syncState = syncScheduler.syncIndicatorState.value)
    )

    fun updateGear(
        clientId: String,
        name: String,
        pricePerDay: Int,
        location: String,
        summary: String,
        availableFrom: LocalDate,
        availableUntil: LocalDate
    ) {
        viewModelScope.launch {
            errorMessage.value = null
            gearRepository.updateGear(
                clientId = clientId,
                name = name,
                pricePerDay = pricePerDay,
                location = location,
                description = if (summary.isBlank()) emptyList() else listOf(summary.trim()),
                availableFrom = availableFrom,
                availableUntil = availableUntil
            ).onSuccess {
                feedbackMessage.value = "Perubahan gear disimpan (sinkronisasi otomatis)"
            }.onFailure { err ->
                errorMessage.value = err.message ?: "Gagal memperbarui gear"
            }
        }
    }

    fun deleteGear(clientId: String) {
        viewModelScope.launch {
            errorMessage.value = null
            gearRepository.deleteGear(clientId)
                .onSuccess {
                    feedbackMessage.value = "Gear dihapus (sinkronisasi otomatis)"
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Gagal menghapus gear"
                }
        }
    }

    fun clearMessages() {
        feedbackMessage.value = null
        errorMessage.value = null
    }
}
