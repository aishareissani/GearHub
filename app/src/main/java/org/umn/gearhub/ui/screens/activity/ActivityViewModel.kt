package org.umn.gearhub.ui.screens.activity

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
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.SaldoStore
import org.umn.gearhub.util.formatRupiah
import java.time.temporal.ChronoUnit

data class ActivityUiState(
    val rentals: List<Rental> = emptyList(),
    val gearsById: Map<Int, Gear> = emptyMap(),
    val syncState: SyncIndicatorState = SyncIndicatorState.Offline,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
    val isLoading: Boolean = false
) {
    fun totalFor(rental: Rental): Int {
        val price = gearsById[rental.gearId]?.pricePerDay ?: 0
        val days = ChronoUnit.DAYS.between(rental.pickupDate, rental.returnDate).toInt().coerceAtLeast(1)
        return price * days + PriceCalculator.SERVICE_FEE + PriceCalculator.DEPOSIT
    }
}

class ActivityViewModel(
    private val rentalRepository: RentalRepository,
    gearRepository: GearRepository,
    syncScheduler: SyncScheduler,
    private val saldo: SaldoStore
) : ViewModel() {

    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ActivityUiState> = combine(
        rentalRepository.observeAll(),
        gearRepository.observeAll(),
        syncScheduler.syncIndicatorState,
        feedbackMessage,
        errorMessage
    ) { rentals, gears, sync, feedback, error ->
        ActivityUiState(
            rentals = rentals,
            gearsById = gears.associateBy { it.id },
            syncState = sync,
            feedbackMessage = feedback,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActivityUiState(syncState = syncScheduler.syncIndicatorState.value, isLoading = true)
    )

    init {
        viewModelScope.launch {
            rentalRepository.expireUnclaimed()
                .onSuccess { count ->
                    if (count > 0) {
                        saldo.credit(count * PriceCalculator.DEPOSIT)
                        feedbackMessage.value = "$count sewa tidak diambil sampai tanggal kembali dan dibatalkan otomatis. " +
                            "Deposit ${formatRupiah(count * PriceCalculator.DEPOSIT)} dikembalikan ke Saldo GearHub."
                    }
                }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal memeriksa sewa yang kedaluwarsa" }
        }
    }

    fun cancelRental(rentalId: Int) {
        viewModelScope.launch {
            errorMessage.value = null
            rentalRepository.cancelRental(rentalId)
                .onSuccess {
                    saldo.credit(PriceCalculator.DEPOSIT)
                    feedbackMessage.value = "Sewa dibatalkan. Deposit ${formatRupiah(PriceCalculator.DEPOSIT)} dikembalikan ke Saldo GearHub."
                }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal membatalkan sewa" }
        }
    }

    fun markAsReturned(rentalId: Int) {
        viewModelScope.launch {
            errorMessage.value = null
            rentalRepository.markAsReturned(rentalId)
                .onSuccess { feedbackMessage.value = "Pengembalian dicatat (sinkron otomatis)" }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal memperbarui status sewa" }
        }
    }

    fun clearMessages() {
        feedbackMessage.value = null
        errorMessage.value = null
    }
}