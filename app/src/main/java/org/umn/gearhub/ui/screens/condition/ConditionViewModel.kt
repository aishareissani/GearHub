package org.umn.gearhub.ui.screens.condition

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.MediaRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.sync.SyncScheduler

data class ConditionUiState(
    val rental: Rental? = null,
    val gear: Gear? = null,
    val isUploading: Boolean = false,
    val isSuccess: Boolean = false,
    val uploadWarning: String? = null,
    val errorMessage: String? = null
)

class ConditionViewModel(
    private val rentalId: Int,
    private val rentalRepository: RentalRepository,
    gearRepository: GearRepository,
    private val mediaRepository: MediaRepository,
    private val syncScheduler: SyncScheduler
) : ViewModel() {

    private val isUploading = MutableStateFlow(false)
    private val isSuccess = MutableStateFlow(false)
    private val uploadWarning = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val rentalAndGear = combine(
        rentalRepository.observeById(rentalId),
        gearRepository.observeAll()
    ) { rental, gears ->
        val gear = rental?.let { r -> gears.find { it.id == r.gearId } }
        rental to gear
    }

    val uiState: StateFlow<ConditionUiState> = combine(
        rentalAndGear,
        isUploading,
        isSuccess,
        uploadWarning,
        errorMessage
    ) { (rental, gear), uploading, success, warning, error ->
        ConditionUiState(
            rental = rental,
            gear = gear,
            isUploading = uploading,
            isSuccess = success,
            uploadWarning = warning,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ConditionUiState()
    )

    fun confirmCondition(imageUris: List<Uri>) {
        if (isUploading.value) return
        viewModelScope.launch {
            isUploading.value = true
            errorMessage.value = null
            uploadWarning.value = null

            if (syncScheduler.isOnline.value) {
                mediaRepository.uploadConditionPhotos(rentalId, imageUris)
                    .onFailure {
                        uploadWarning.value = "Foto kondisi gagal diupload ke cloud karena jaringan; status sewa tetap disimpan lokal."
                    }
            } else {
                uploadWarning.value = "Mode offline: status sewa disimpan lokal dan akan disinkronkan saat online."
            }

            rentalRepository.markAsPickedUp(rentalId)
                .onSuccess {
                    isSuccess.value = true
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Gagal memperbarui status sewa"
                }

            isUploading.value = false
        }
    }
}
