package org.umn.gearhub.data.repository

import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.umn.gearhub.data.local.RentalDao
import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.WalletLedgerEntry
import org.umn.gearhub.data.remote.SupabaseRemoteDataSource
import org.umn.gearhub.util.PickupPinPolicy
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.SaldoStore

/**
 * Coordinates the server-authoritative append-only wallet ledger (`public.ledger_entries`) with
 * the local [SaldoStore] cache so Saldo GearHub stays consistent across devices and works offline.
 */
class WalletRepository(
    private val remoteDataSource: SupabaseRemoteDataSource,
    private val rentalDao: RentalDao,
    private val authRepository: AuthRepository,
    private val saldoStore: SaldoStore
) {
    private val refreshMutex = Mutex()

    val balanceVersion: StateFlow<Long> = SaldoStore.version

    fun cachedBalance(): Int = saldoStore.currentBalance()

    fun isServerLedgerActive(): Boolean = saldoStore.isServerLedgerActive()

    /**
     * Pickup PIN is enforced unless the backend explicitly reported the ledger/PIN migration missing,
     * so a fresh offline device still asks for the PIN instead of queueing a pickup the server rejects.
     */
    fun isPickupPinEnforced(): Boolean = !saldoStore.isServerLedgerKnownMissing()

    /**
     * Pulls the authoritative balance from `get_wallet_balance()` and adjusts for unsynced local
     * Saldo checkouts and unsynced local cancellations. Serialized with [refreshMutex] and re-reads
     * once if pending local state shifts mid-flight so stale pre-sync server balances never clobber
     * post-sync balances.
     */
    suspend fun refreshBalance(): Result<Int> = runCatching {
        if (authRepository.currentUserId() == null) return@runCatching saldoStore.currentBalance()
        refreshMutex.withLock {
            val beforeSnapshot = pendingBalanceAdjustment()
            var serverBalance = remoteDataSource.fetchWalletBalance()
            var afterSnapshot = pendingBalanceAdjustment()
            if (afterSnapshot != beforeSnapshot) {
                serverBalance = remoteDataSource.fetchWalletBalance()
                afterSnapshot = pendingBalanceAdjustment()
            }
            val effective = (serverBalance - afterSnapshot.pendingDebits + afterSnapshot.pendingCancelRefunds)
                .coerceAtLeast(0)
            saldoStore.syncFromServer(effective) ?: effective
        }
    }.onFailure { err ->
        if (PickupPinPolicy.isRpcNotDeployed(err.message)) saldoStore.markServerLedgerMissing()
    }

    suspend fun fetchLedgerEntries(limit: Long = 30L): Result<List<WalletLedgerEntry>> = runCatching {
        if (authRepository.currentUserId() == null) return@runCatching emptyList()
        remoteDataSource.fetchLedgerEntries(limit).map { it.toModel() }
    }

    private suspend fun pendingBalanceAdjustment(): PendingAdjustment {
        val pending = rentalDao.getPending()
        val debits = pending
            .filter { entity ->
                entity.serverId == null &&
                    !entity.deleted &&
                    entity.statusOverride != RentalStatus.DIBATALKAN.name
            }
            .sumOf { it.paidAmount ?: 0 }
        val cancelRefunds = pending
            .count { entity ->
                entity.serverId != null &&
                    !entity.deleted &&
                    (entity.paymentMethodId == PriceCalculator.SALDO_METHOD_ID || entity.paidAmount != null) &&
                    entity.statusOverride == RentalStatus.DIBATALKAN.name &&
                    entity.depositStatus == DepositStatus.REFUNDED.name
            } * PriceCalculator.DEPOSIT
        val fingerprint = pending.map { "${it.clientId}:${it.serverId}:${it.statusOverride}:${it.syncState}" }
        return PendingAdjustment(debits, cancelRefunds, fingerprint)
    }

    private data class PendingAdjustment(
        val pendingDebits: Int,
        val pendingCancelRefunds: Int,
        val fingerprint: List<String>
    )
}
