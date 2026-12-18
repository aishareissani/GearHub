package org.umn.gearhub.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.repository.ReviewRepository
import org.umn.gearhub.data.repository.WalletRepository
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.OwnerEarnings
import org.umn.gearhub.util.OwnerEarningsCalculator
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.ReviewPolicy
import org.umn.gearhub.util.SaldoStore
import org.umn.gearhub.util.SeenIncomingRentalsStore
import org.umn.gearhub.util.countUnseenIncoming
import org.umn.gearhub.util.formatRupiah
import java.time.temporal.ChronoUnit

data class ActivityUiState(
    val rentals: List<Rental> = emptyList(),
    val gearsById: Map<Int, Gear> = emptyMap(),
    val syncState: SyncIndicatorState = SyncIndicatorState.Offline,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
    val isLoading: Boolean = false,
    val incomingRentals: List<Rental> = emptyList(),
    val incomingError: String? = null,
    val newIncomingCount: Int = 0,
    /** Rentals the signed-in user already reviewed; null until the server answered, so no button shows offline. */
    val reviewedRentalIds: Set<String>? = null
) {
    fun canReview(rental: Rental): Boolean {
        val reviewed = reviewedRentalIds ?: return false
        return ReviewPolicy.canReview(rental, alreadyReviewed = rental.clientId in reviewed)
    }

    /** What the owner earns: rental price only, without the renter's service fee and deposit. */
    fun ownerEarningFor(rental: Rental): Int =
        OwnerEarningsCalculator.rentalIncome(rental, gearsById[rental.gearId]?.pricePerDay ?: 0)

    val ownerEarnings: OwnerEarnings
        get() = OwnerEarningsCalculator.summarize(incomingRentals) { gearsById[it.gearId]?.pricePerDay ?: 0 }

    fun totalFor(rental: Rental): Int {
        val price = gearsById[rental.gearId]?.pricePerDay ?: 0
        val days = ChronoUnit.DAYS.between(rental.pickupDate, rental.returnDate).toInt().coerceAtLeast(1)
        return price * days + PriceCalculator.SERVICE_FEE + PriceCalculator.DEPOSIT
    }
}

class ActivityViewModel(
    private val rentalRepository: RentalRepository,
    private val gearRepository: GearRepository,
    private val syncScheduler: SyncScheduler,
    private val saldo: SaldoStore,
    private val seenIncoming: SeenIncomingRentalsStore,
    private val walletRepository: WalletRepository,
    private val reviewRepository: ReviewRepository
) : ViewModel() {

    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val incomingRentals = MutableStateFlow<List<Rental>>(emptyList())
    private val incomingError = MutableStateFlow<String?>(null)
    private val seenIncomingIds = MutableStateFlow(seenIncoming.seen())
    private val reviewedRentalIds = MutableStateFlow<Set<String>?>(null)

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
    }.combine(combine(incomingRentals, incomingError, seenIncomingIds, ::Triple)) { state, (incoming, incomingErr, seen) ->
        state.copy(
            incomingRentals = incoming,
            incomingError = incomingErr,
            newIncomingCount = countUnseenIncoming(incoming.map { it.clientId }, seen)
        )
    }.combine(reviewedRentalIds) { state, reviewed ->
        state.copy(reviewedRentalIds = reviewed)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActivityUiState(syncState = syncScheduler.syncIndicatorState.value, isLoading = true)
    )

    init {
        viewModelScope.launch {
            rentalRepository.observeIncomingRentals().collect { incomingRentals.value = it }
        }
        loadIncomingRentals()
        loadReviewedRentals()
        viewModelScope.launch {
            rentalRepository.expireUnclaimed()
                .onSuccess { cancelledIds ->
                    val serverLedger = walletRepository.isServerLedgerActive()
                    val saldoFundedIds = rentalRepository.observeAll().first()
                        .filter { it.clientId in cancelledIds && DepositPolicy.isDepositFromSaldo(it) }
                        .map { it.clientId }
                    val creditedCount = saldoFundedIds.count { clientId ->
                        val key = "cancel_refund_$clientId"
                        if (serverLedger) saldo.markSettledOnce(key)
                        else saldo.creditOnce(key, PriceCalculator.DEPOSIT) != null
                    }
                    if (serverLedger && cancelledIds.isNotEmpty()) {
                        walletRepository.refreshBalance()
                    }
                    if (creditedCount > 0) {
                        feedbackMessage.value = "$creditedCount sewa tidak diambil sampai tanggal kembali dan dibatalkan otomatis. " +
                            "Deposit ${formatRupiah(creditedCount * PriceCalculator.DEPOSIT)} dikembalikan ke Saldo GearHub."
                    }
                }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal memeriksa sewa yang kedaluwarsa" }
        }
    }

    fun refresh() {
        syncScheduler.enqueueSync()
        loadIncomingRentals()
        loadReviewedRentals()
    }

    fun submitReview(rentalClientId: String, rating: Int, body: String) {
        viewModelScope.launch {
            errorMessage.value = null
            reviewRepository.submitReview(rentalClientId, rating, body)
                .onSuccess {
                    reviewedRentalIds.value = reviewedRentalIds.value.orEmpty() + rentalClientId
                    feedbackMessage.value = "Terima kasih, ulasan kamu sudah terkirim."
                }
                .onFailure { err ->
                    errorMessage.value = ReviewPolicy.userMessage(err)
                    loadReviewedRentals()
                }
        }
    }

    private fun loadReviewedRentals() {
        viewModelScope.launch {
            reviewRepository.fetchReviewedRentalIds()
                .onSuccess { reviewedRentalIds.value = it }
        }
    }

    /** Called while the owner views the "Disewakan" tab, clearing its new-rental badge. */
    fun markIncomingSeen() {
        val ids = incomingRentals.value.map { it.clientId }
        if (ids.all { it in seenIncomingIds.value }) return
        seenIncoming.markSeen(ids)
        seenIncomingIds.value = seenIncoming.seen()
    }

    fun reviewReturn(clientId: String, approve: Boolean, note: String? = null) {
        viewModelScope.launch {
            errorMessage.value = null
            rentalRepository.reviewReturn(clientId, approve, note)
                .onSuccess {
                    feedbackMessage.value = if (approve) {
                        "Pengembalian dikonfirmasi. Deposit penyewa dan pendapatan kamu diselesaikan."
                    } else {
                        "Laporan pengembalian disanggah. Deposit ditandai sengketa."
                    }
                    loadIncomingRentals()
                }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal mengonfirmasi pengembalian" }
        }
    }

    fun resolveReturnDispute(clientId: String, refundAmount: Int, note: String? = null) {
        viewModelScope.launch {
            errorMessage.value = null
            rentalRepository.resolveReturnDispute(clientId, refundAmount, note)
                .onSuccess {
                    feedbackMessage.value = "Sengketa selesai. Pengembalian deposit ${formatRupiah(refundAmount)} dicatat."
                    loadIncomingRentals()
                }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal menyelesaikan sengketa" }
        }
    }

    private fun loadIncomingRentals() {
        viewModelScope.launch {
            rentalRepository.fetchIncomingRentals()
                .onSuccess { rentals ->
                    incomingError.value = null
                    settleOwnerPayouts(rentals)
                }
                .onFailure { incomingError.value = "Offline: menampilkan data terakhir yang tersinkron. Tarik ke bawah saat online untuk memperbarui." }
        }
    }

    /**
     * Refreshes the owner's balance from the server wallet ledger when available; falls back to
     * idempotent local Saldo crediting on builds where the ledger migration is not yet applied.
     */
    private suspend fun settleOwnerPayouts(rentals: List<Rental>) {
        if (walletRepository.refreshBalance().isSuccess || walletRepository.isServerLedgerActive()) return
        val settled = rentals.filter(OwnerEarningsCalculator::isSettledForOwner)
        if (settled.isEmpty()) return
        val gearsById = gearRepository.observeAll().first().associateBy { it.id }
        for (rental in settled) {
            val pricePerDay = gearsById[rental.gearId]?.pricePerDay ?: continue
            val income = OwnerEarningsCalculator.rentalIncome(rental, pricePerDay)
            saldo.creditOnce("owner_payout_${rental.clientId}", income)
        }
    }

    fun cancelRental(rentalId: Int) {
        val depositFromSaldo = uiState.value.rentals.firstOrNull { it.id == rentalId }
            ?.let(DepositPolicy::isDepositFromSaldo) ?: true
        viewModelScope.launch {
            errorMessage.value = null
            rentalRepository.cancelRental(rentalId)
                .onSuccess { clientId ->
                    val key = "cancel_refund_$clientId"
                    if (!depositFromSaldo) {
                        feedbackMessage.value = "Sewa dibatalkan."
                        return@onSuccess
                    }
                    if (walletRepository.isServerLedgerActive()) {
                        saldo.markSettledOnce(key)
                        walletRepository.refreshBalance()
                    } else {
                        saldo.creditOnce(key, PriceCalculator.DEPOSIT)
                    }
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