package org.umn.gearhub.ui.screens.payment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.umn.gearhub.data.dummy.DummyPayments
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.util.DateUtils
import org.umn.gearhub.util.PriceCalculator

data class PaymentUiState(
    val gear: Gear?,
    val pickupMillis: Long,
    val returnMillis: Long,
    val selectedMethodId: Int = DummyPayments.DEFAULT_ID,
    val isLoading: Boolean = false,
    val isPaid: Boolean = false,
    val errorMessage: String? = null
) {
    val totalPrice: Int
        get() = gear?.let { PriceCalculator.total(it.pricePerDay, pickupMillis, returnMillis) } ?: 0

    fun isMethodEnabled(methodId: Int): Boolean {
        val method = DummyPayments.getById(methodId) ?: return false
        return !method.isBalance || DummyPayments.BALANCE >= totalPrice
    }

    val canPay: Boolean
        get() = gear != null && isMethodEnabled(selectedMethodId) && !isLoading
}

private data class PaymentFormState(
    val selectedMethodId: Int = DummyPayments.DEFAULT_ID,
    val isLoading: Boolean = false,
    val isPaid: Boolean = false,
    val errorMessage: String? = null
)

class PaymentViewModel(
    private val gearId: Int,
    private val pickup: Long,
    private val returnDate: Long,
    gearRepository: GearRepository,
    private val rentalRepository: RentalRepository
) : ViewModel() {

    private val formState = MutableStateFlow(PaymentFormState())

    val uiState: StateFlow<PaymentUiState> = combine(
        gearRepository.observeById(gearId),
        formState
    ) { gear, form ->
        PaymentUiState(
            gear = gear,
            pickupMillis = pickup,
            returnMillis = returnDate,
            selectedMethodId = form.selectedMethodId,
            isLoading = form.isLoading,
            isPaid = form.isPaid,
            errorMessage = form.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PaymentUiState(gear = null, pickupMillis = pickup, returnMillis = returnDate)
    )

    fun onMethodSelected(methodId: Int) {
        val current = uiState.value
        formState.update { form ->
            if (form.isLoading || !current.isMethodEnabled(methodId)) form
            else form.copy(selectedMethodId = methodId, errorMessage = null)
        }
    }

    fun onPay() {
        val state = uiState.value
        if (!state.canPay || state.isPaid) return
        formState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val result = rentalRepository.createRental(
                gearId = gearId,
                pickup = DateUtils.toLocalDate(pickup),
                returnDate = DateUtils.toLocalDate(returnDate),
                methodId = state.selectedMethodId
            )
            formState.update {
                if (result.isSuccess) {
                    it.copy(isLoading = false, isPaid = true)
                } else {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message
                            ?: "Pembayaran gagal. Tanggal mungkin sudah dibooking, coba lagi."
                    )
                }
            }
        }
    }
}
