package org.umn.gearhub.ui.screens.payment

import android.app.Application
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
import org.umn.gearhub.data.repository.WalletRepository
import org.umn.gearhub.util.DateUtils
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.SaldoStore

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

    fun saldoChargeFor(methodId: Int): Int = PriceCalculator.saldoCharge(methodId, totalPrice)

    fun isMethodEnabled(methodId: Int): Boolean {
        PaymentMethodRepository.getById(methodId) ?: return false
        return userBalance >= saldoChargeFor(methodId)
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
    private val rentalRepository: RentalRepository,
    private val walletRepository: WalletRepository
) : AndroidViewModel(application) {

    private val saldo = SaldoStore(application)

    private val formState = MutableStateFlow(PaymentFormState())

    init {
        viewModelScope.launch { walletRepository.refreshBalance() }
    }

    val uiState: StateFlow<PaymentUiState> = combine(
        gearRepository.observeById(gearId),
        formState,
        walletRepository.balanceVersion
    ) { gear, form, _ ->
        PaymentUiState(
            gear = gear,
            pickupMillis = pickup,
            returnMillis = returnDate,
            userBalance = saldo.currentBalance(),
            selectedMethodId = form.selectedMethodId,
            isLoading = form.isLoading,
            isPaid = form.isPaid,
            errorMessage = form.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PaymentUiState(
            gear = null,
            pickupMillis = pickup,
            returnMillis = returnDate,
            userBalance = saldo.currentBalance()
        )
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
                saldo.debit(state.saldoChargeFor(state.selectedMethodId))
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
