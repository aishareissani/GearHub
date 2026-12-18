package org.umn.gearhub.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Review
import org.umn.gearhub.data.repository.BookingRepository
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.ReviewRepository
import org.umn.gearhub.util.ReviewPolicy

data class GearReviewsState(
    val reviews: List<Review> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class GearDetailUiState(
    val gear: Gear? = null,
    val bookings: List<Booking> = emptyList(),
    val isLoading: Boolean = true,
    val reviews: GearReviewsState = GearReviewsState()
)

class GearDetailViewModel(
    gearId: Int,
    gearRepository: GearRepository,
    bookingRepository: BookingRepository,
    private val reviewRepository: ReviewRepository
) : ViewModel() {
    private val reviews = MutableStateFlow(GearReviewsState())

    val uiState: StateFlow<GearDetailUiState> = combine(
        gearRepository.observeById(gearId),
        bookingRepository.observeAll(),
        reviews
    ) { gear, bookings, reviewsState ->
        GearDetailUiState(
            gear = gear,
            bookings = bookings,
            isLoading = false,
            reviews = reviewsState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GearDetailUiState(isLoading = true)
    )

    init {
        viewModelScope.launch {
            val gear = gearRepository.observeById(gearId).filterNotNull().first()
            // A gear that never reached the server has no reviews, and its local id is not a server id.
            if (gear.isPendingSync && gear.reviewCount == 0) {
                reviews.value = GearReviewsState(isLoading = false)
                return@launch
            }
            reviewRepository.fetchGearReviews(gear.id)
                .onSuccess { reviews.value = GearReviewsState(reviews = it, isLoading = false) }
                .onFailure { err ->
                    reviews.value = GearReviewsState(isLoading = false, errorMessage = ReviewPolicy.userMessage(err))
                }
        }
    }
}
