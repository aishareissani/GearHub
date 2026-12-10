package org.umn.gearhub.ui.screens.addgear

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.GPSLocation
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.repository.GearRepository
import java.time.LocalDate

data class AddGearUiState(
    val isPublishing: Boolean = false,
    val publishError: String? = null,
    val publishedGearId: Int? = null,
    val capturedLocation: GPSLocation? = null,
    val isCapturingLocation: Boolean = false,
    val locationError: String? = null
)

class AddGearViewModel(
    private val gearRepository: GearRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddGearUiState())
    val uiState: StateFlow<AddGearUiState> = _uiState.asStateFlow()

    fun startLocationCapture() {
        _uiState.update { it.copy(isCapturingLocation = true, locationError = null) }
    }

    fun onLocationCaptured(location: GPSLocation) {
        _uiState.update {
            it.copy(isCapturingLocation = false, capturedLocation = location, locationError = null)
        }
    }

    fun onLocationCaptureFailed(message: String) {
        _uiState.update { it.copy(isCapturingLocation = false, locationError = message) }
    }

    fun clearCapturedLocation() {
        _uiState.update { it.copy(capturedLocation = null, locationError = null) }
    }

    fun publishGear(
        name: String,
        category: GearCategory,
        pricePerDay: Int,
        ownerName: String,
        location: String,
        summary: String,
        specs: List<String>,
        included: List<String>,
        availableFrom: LocalDate,
        availableUntil: LocalDate,
        imageUris: List<Uri>
    ) {
        if (_uiState.value.isPublishing) return
        _uiState.update { it.copy(isPublishing = true, publishError = null) }
        val coordinates = _uiState.value.capturedLocation
        viewModelScope.launch {
            gearRepository.createGear(
                name = name,
                category = category,
                pricePerDay = pricePerDay,
                ownerName = ownerName,
                location = location,
                description = listOf(summary.trim()),
                specs = specs,
                included = included,
                availableFrom = availableFrom,
                availableUntil = availableUntil,
                imageUris = imageUris,
                latitude = coordinates?.latitude,
                longitude = coordinates?.longitude
            ).onSuccess { saved ->
                _uiState.update { it.copy(isPublishing = false, publishedGearId = saved.id) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isPublishing = false,
                        publishError = err.message ?: "Gagal menyimpan gear. Coba lagi."
                    )
                }
            }
        }
    }

    fun consumePublished() {
        _uiState.update { it.copy(publishedGearId = null) }
    }
}
