package org.umn.gearhub.ui.screens.payment

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.PaymentMethodRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.util.DateUtils
import org.umn.gearhub.util.PriceCalculator

data class PaymentUiState(
    val gear: Gear?,
    val pickupMillis: Long,
    val returnMillis: Long,
    val userBalance: Int,
    val selectedMethodId: Int = PaymentMethodRepository.DEFAULT_ID,
    val isLoading: Boolean = false,
    val isPaid: Boolean = false,
    val errorMessage: String? = null
) {
    val totalPrice: Int
        get() = gear?.let { PriceCalculator.total(it.pricePerDay, pickupMillis, returnMillis) } ?: 0

    fun isMethodEnabled(methodId: Int): Boolean {
        val method = PaymentMethodRepository.getById(methodId) ?: return false
        return !method.isBalance || userBalance >= totalPrice
    }

    val canPay: Boolean
        get() = gear != null && isMethodEnabled(selectedMethodId) && !isLoading
}

private data class PaymentFormState(
    val selectedMethodId: Int = PaymentMethodRepository.DEFAULT_ID,
    val isLoading: Boolean = false,
    val isPaid: Boolean = false,
    val errorMessage: String? = null
)

class PaymentViewModel(
    application: Application,
    private val gearId: Int,
    private val pickup: Long,
    private val returnDate: Long,
    gearRepository: GearRepository,
    private val rentalRepository: RentalRepository
) : AndroidViewModel(application) {

    private val prefs = application.applicationContext.getSharedPreferences("gearhub_user_prefs", Context.MODE_PRIVATE)

    private val userBalance: Int
        get() {
            val email = prefs.getString("user_email", null) ?: return 250_000
            return prefs.getInt("balance_$email", 250_000)
        }

    private val formState = MutableStateFlow(PaymentFormState())

    val uiState: StateFlow<PaymentUiState> = combine(
        gearRepository.observeById(gearId),
        formState
    ) { gear, form ->
        PaymentUiState(
            gear = gear,
            pickupMillis = pickup,
            returnMillis = returnDate,
            userBalance = userBalance,
            selectedMethodId = form.selectedMethodId,
            isLoading = form.isLoading,
            isPaid = form.isPaid,
            errorMessage = form.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PaymentUiState(gear = null, pickupMillis = pickup, returnMillis = returnDate, userBalance = 250_000)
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
            if (result.isSuccess) {
                if (state.selectedMethodId == 1) {
                    val email = prefs.getString("user_email", null)
                    if (email != null) {
                        val currentBal = prefs.getInt("balance_$email", 250_000)
                        val newBal = (currentBal - state.totalPrice).coerceAtLeast(0)
                        prefs.edit().putInt("balance_$email", newBal).apply()
                    }
                }
                formState.update { it.copy(isLoading = false, isPaid = true) }
            } else {
                formState.update {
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
