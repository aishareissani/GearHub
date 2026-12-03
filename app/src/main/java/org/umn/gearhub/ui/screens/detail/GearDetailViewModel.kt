package org.umn.gearhub.ui.screens.detail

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

data class GearDetailUiState(
    val gear: Gear? = null,
    val bookings: List<Booking> = emptyList(),
    val isLoading: Boolean = true
)

class GearDetailViewModel(
    gearId: Int,
    gearRepository: GearRepository,
    bookingRepository: BookingRepository
) : ViewModel() {
    val uiState: StateFlow<GearDetailUiState> = combine(
        gearRepository.observeById(gearId),
        bookingRepository.observeAll()
    ) { gear, bookings ->
        GearDetailUiState(
            gear = gear,
            bookings = bookings,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GearDetailUiState(isLoading = true)
    )
}
