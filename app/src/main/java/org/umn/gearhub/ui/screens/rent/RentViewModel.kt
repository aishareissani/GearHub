package org.umn.gearhub.ui.screens.rent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.repository.BookingRepository
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.util.BookingAvailability
import org.umn.gearhub.util.DateUtils
import org.umn.gearhub.util.RentValidator

data class RentUiState(
    val gear: Gear?,
    val bookings: List<Booking> = emptyList(),
    val todayMillis: Long,
    val pickupMillis: Long? = null,
    val returnMillis: Long? = null,
    val phone: String = "",
    val pickupTouched: Boolean = false,
    val returnTouched: Boolean = false,
    val phoneTouched: Boolean = false,
    val submitted: Boolean = false,
    val isLoading: Boolean = false
) {
    val pickupError: String?
        get() = RentValidator.validatePickup(pickupMillis, todayMillis)

    val returnError: String?
        get() = RentValidator.validateReturn(pickupMillis, returnMillis) ?: availabilityError

    val phoneError: String?
        get() = RentValidator.validatePhone(phone)

    private val availabilityError: String?
        get() {
            val currentGear = gear ?: return null
            val pickup = pickupMillis ?: return null
            val returnDate = returnMillis ?: return null
            val start = DateUtils.toLocalDate(pickup)
            val end = DateUtils.toLocalDate(returnDate)
            return when {
                !BookingAvailability.isWithinOwnerSchedule(currentGear, start, end) ->
                    "Di luar tanggal tersedia"
                !BookingAvailability.isReturnSelectable(currentGear, bookings, start, end) ->
                    "Rentang tanggal bertabrakan dengan sewa lain"
                else -> null
            }
        }

    val isValid: Boolean
        get() = pickupError == null && returnError == null && phoneError == null

    val durationDays: Int?
        get() {
            val pickup = pickupMillis ?: return null
            val returnDate = returnMillis ?: return null
            val days = ((returnDate - pickup) / DateUtils.DAY_MILLIS).toInt()
            return if (days >= 1) days else null
        }

    val totalPrice
        get() = gear?.let { g ->
            durationDays?.let { days -> g.pricePerDay * days + SERVICE_FEE + DEPOSIT }
        }

    companion object {
        const val SERVICE_FEE = 5_000
        const val DEPOSIT = 100_000
    }
}

private data class RentFormDraft(
    val pickupMillis: Long? = null,
    val returnMillis: Long? = null,
    val phone: String = "",
    val pickupTouched: Boolean = false,
    val returnTouched: Boolean = false,
    val phoneTouched: Boolean = false,
    val submitted: Boolean = false,
    val isLoading: Boolean = false
)

class RentViewModel(
    gearId: Int,
    gearRepository: GearRepository,
    bookingRepository: BookingRepository
) : ViewModel() {

    private val todayMillis = DateUtils.todayUtcMillis()
    private val draft = MutableStateFlow(RentFormDraft())

    val uiState: StateFlow<RentUiState> = combine(
        gearRepository.observeById(gearId),
        bookingRepository.observeAll(),
        draft
    ) { gear, bookings, form ->
        RentUiState(
            gear = gear,
            bookings = bookings,
            todayMillis = todayMillis,
            pickupMillis = form.pickupMillis,
            returnMillis = form.returnMillis,
            phone = form.phone,
            pickupTouched = form.pickupTouched,
            returnTouched = form.returnTouched,
            phoneTouched = form.phoneTouched,
            submitted = form.submitted,
            isLoading = form.isLoading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RentUiState(gear = null, todayMillis = todayMillis)
    )

    fun onPickupSelected(millis: Long) {
        val current = uiState.value
        draft.update { form ->
            val resetReturn = form.returnMillis?.let {
                it <= millis ||
                    (it - millis) / DateUtils.DAY_MILLIS > RentValidator.MAX_DAYS ||
                    !BookingAvailability.isReturnSelectable(
                        current.gear,
                        current.bookings,
                        DateUtils.toLocalDate(millis),
                        DateUtils.toLocalDate(it)
                    )
            } ?: false
            form.copy(
                pickupMillis = millis,
                pickupTouched = true,
                returnMillis = if (resetReturn) null else form.returnMillis,
                returnTouched = if (resetReturn) false else form.returnTouched
            )
        }
    }

    fun onReturnSelected(millis: Long) {
        draft.update { it.copy(returnMillis = millis, returnTouched = true) }
    }

    fun onPhoneChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(RentValidator.PHONE_MAX_LENGTH)
        draft.update { it.copy(phone = digitsOnly, phoneTouched = true) }
    }

    fun onSubmit() {
        val isValid = uiState.value.isValid
        draft.update { form ->
            if (form.isLoading) form
            else form.copy(submitted = true, isLoading = isValid)
        }
    }

    fun onLoadingFinished() {
        draft.update { it.copy(isLoading = false) }
    }
}
