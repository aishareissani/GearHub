package org.umn.gearhub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.umn.gearhub.data.local.BookingDao
import org.umn.gearhub.data.local.BookingEntity
import org.umn.gearhub.data.local.GearDao
import org.umn.gearhub.data.local.IncomingRentalDao
import org.umn.gearhub.data.local.IncomingRentalEntity
import org.umn.gearhub.data.local.RentalDao
import org.umn.gearhub.data.local.RentalEntity
import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.OwnerReview
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.data.remote.SupabaseRemoteDataSource
import org.umn.gearhub.data.sync.DeleteAction
import org.umn.gearhub.data.sync.SyncConflictResolver
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.BookingAvailability
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.util.PickupDatePolicy
import org.umn.gearhub.util.PickupPinPolicy
import org.umn.gearhub.util.PriceCalculator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Offline-first repository for Rentals. Room is the single source of truth;
 * creating, updating status (picked-up, returned, cancelled), and deleting rentals all work offline
 * and sync automatically once connectivity returns.
 */
class RentalRepository(
    private val rentalDao: RentalDao,
    private val bookingDao: BookingDao,
    private val gearDao: GearDao,
    private val incomingRentalDao: IncomingRentalDao,
    private val authRepository: AuthRepository,
    private val syncScheduler: SyncScheduler,
    private val remoteDataSource: SupabaseRemoteDataSource
) {
    /** Serializes deposit refunds so a rental is never refunded twice. */
    private val depositMutex = Mutex()

    fun observeAll(): Flow<List<Rental>> =
        rentalDao.observeActive().map { entities -> entities.map(RentalEntity::toRental) }

    fun observeById(id: Int): Flow<Rental?> =
        rentalDao.observeById(id).map { it?.toRental() }

    /** Cached rentals other users made on the signed-in user's gear; readable offline. */
    fun observeIncomingRentals(): Flow<List<Rental>> {
        val ownerId = authRepository.currentUserId() ?: return flowOf(emptyList())
        return incomingRentalDao.observeByOwner(ownerId)
            .map { entities -> entities.map(IncomingRentalEntity::toRental) }
    }

    /**
     * Fetches rentals other users made on the signed-in user's gear, including pickup PINs, and
     * replaces the local cache with them. On failure the cache keeps the last synced list.
     */
    suspend fun fetchIncomingRentals(): Result<List<Rental>> = runCatching {
        val ownerId = authRepository.currentUserId() ?: return@runCatching emptyList()
        fetchIncomingFromRemote(ownerId).also { rentals ->
            incomingRentalDao.replaceForOwner(ownerId, rentals.map { IncomingRentalEntity.from(ownerId, it) })
        }
    }

    private suspend fun fetchIncomingFromRemote(ownerId: String): List<Rental> {
        val rows = remoteDataSource.fetchIncomingRentals(ownerId)
        val waitingClientIds = rows.mapNotNull { (row, _) ->
            val status = RentalStatus.fromStringOrNull(row.status) ?: RentalStatus.MENUNGGU
            if (status == RentalStatus.MENUNGGU) row.resolvedClientId() else null
        }
        val handoffs = runCatching { remoteDataSource.fetchOwnerHandoffs(waitingClientIds) }
            .getOrDefault(emptyMap())
        return rows.map { (row, ownerView) ->
            val clientId = row.resolvedClientId()
            row.toRental().copy(
                depositStatus = DepositStatus.fromStringOrNull(row.depositStatus),
                depositRefundAmount = ownerView.depositRefundAmount,
                returnNotes = row.returnNotes,
                renterName = ownerView.renterName,
                ownerReview = OwnerReview.fromStringOrNull(ownerView.ownerReview),
                pickupPhotos = ownerView.pickupPhotos,
                returnPhotos = ownerView.returnPhotos,
                pickupCode = handoffs[clientId]?.pickupCode
            )
        }
    }

    /** Online-only: the owner approves or disputes a returned rental's deposit settlement. */
    suspend fun reviewReturn(clientId: String, approve: Boolean, note: String? = null): Result<Unit> = runCatching {
        remoteDataSource.reviewReturn(clientId, approve, note?.trim()?.takeIf { it.isNotEmpty() })
    }

    /** Online-only: the owner settles a disputed return with an agreed refund amount (0..100000). */
    suspend fun resolveReturnDispute(
        clientId: String,
        refundAmount: Int,
        note: String? = null
    ): Result<Unit> = runCatching {
        remoteDataSource.resolveReturnDispute(
            clientId = clientId,
            refundAmount = refundAmount.coerceIn(0, DepositPolicy.DEPOSIT),
            note = note?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    suspend fun createRental(
        gearId: Int,
        pickup: LocalDate,
        returnDate: LocalDate,
        methodId: Int
    ): Result<Rental> = runCatching {
        val bookings = bookingDao.getAll().map(BookingEntity::toBooking)
        if (BookingAvailability.hasConflict(bookings, gearId, pickup, returnDate)) {
            throw IllegalStateException("Gear sudah dibooking pada tanggal tersebut")
        }

        val gear = gearDao.getById(gearId)
        val renterId = authRepository.currentUserId()
        if (renterId != null && gear?.ownerId == renterId) {
            throw IllegalStateException("Kamu tidak bisa menyewa gear milikmu sendiri")
        }
        val clientId = UUID.randomUUID().toString()
        val nextNegativeId = minOf(0, rentalDao.minLocalId() ?: 0) - 1
        val now = System.currentTimeMillis()
        val bookedDays = ChronoUnit.DAYS.between(pickup, returnDate).toInt().coerceAtLeast(1)
        val paidAmount = gear?.let {
            PriceCalculator.saldoCharge(
                methodId,
                it.pricePerDay * bookedDays + PriceCalculator.SERVICE_FEE + PriceCalculator.DEPOSIT
            )
        }

        val entity = RentalEntity(
            clientId = clientId,
            localId = nextNegativeId,
            serverId = null,
            userId = renterId,
            gearId = gear?.stableId ?: gearId,
            gearClientId = gear?.clientId,
            pickupDate = pickup.toString(),
            returnDate = returnDate.toString(),
            paymentMethodId = methodId,
            paidAmount = paidAmount,
            // Every rental starts waiting for pickup; the pickup condition check moves it to BERLANGSUNG.
            statusOverride = RentalStatus.MENUNGGU.name,
            updatedAtMillis = now,
            syncState = SyncState.PENDING_UPSERT.name,
            deleted = false
        )
        rentalDao.upsert(entity)
        // Mirror booking locally immediately so offline availability calendar blocks the chosen range.
        bookingDao.upsert(
            BookingEntity(
                id = "rental-$clientId",
                serverId = null,
                gearId = entity.gearId,
                startDate = entity.pickupDate,
                endDate = entity.returnDate,
                sourceRentalClientId = clientId
            )
        )
        syncScheduler.enqueueSync()
        entity.toRental()
    }

    suspend fun markAsPickedUp(
        rentalId: Int,
        pendingPickupPhotos: List<String> = emptyList(),
        pickupCode: String? = null,
        verifyOnlineNow: Boolean = false
    ): Result<Unit> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        if (existing.toRental().status != RentalStatus.MENUNGGU) {
            throw IllegalStateException("Sewa ini tidak dalam status menunggu pengambilan")
        }
        val cleanCode = pickupCode?.let(PickupPinPolicy::sanitizeInput)?.takeIf { it.isNotEmpty() }
        val today = LocalDate.now()
        val currentPickup = LocalDate.parse(existing.pickupDate)
        val otherBookings = bookingDao.getAll()
            .filter { it.gearId == existing.gearId && it.sourceRentalClientId != existing.clientId }
            .map { LocalDate.parse(it.startDate)..LocalDate.parse(it.endDate) }
        val adjustedPickup = PickupDatePolicy.effectivePickupDate(today, currentPickup, otherBookings)

        var verifiedRemotely = false
        if (verifyOnlineNow && cleanCode != null && existing.serverId != null) {
            val rpcResult = runCatching {
                remoteDataSource.confirmPickup(existing.clientId, cleanCode, adjustedPickup.toString())
            }
            if (rpcResult.isSuccess) {
                verifiedRemotely = true
            } else {
                val err = rpcResult.exceptionOrNull()
                if (!PickupPinPolicy.isRpcNotDeployed(err?.message)) {
                    throw err ?: IllegalStateException("Gagal memverifikasi kode serah-terima")
                }
            }
        }

        val mergedPhotos = (existing.pendingPickupPhotos + pendingPickupPhotos).distinct()
        val nextSyncState = if (verifiedRemotely && mergedPhotos.isEmpty()) {
            SyncState.SYNCED.name
        } else {
            SyncState.PENDING_UPSERT.name
        }
        val updated = existing.copy(
            pickupDate = adjustedPickup.toString(),
            statusOverride = RentalStatus.BERLANGSUNG.name,
            pendingPickupPhotos = mergedPhotos,
            pendingPickupCode = if (verifiedRemotely) null else cleanCode,
            updatedAtMillis = System.currentTimeMillis(),
            syncState = nextSyncState
        )
        rentalDao.upsert(updated)
        if (adjustedPickup != currentPickup && existing.serverId == null) {
            bookingDao.upsert(
                BookingEntity(
                    id = "rental-${existing.clientId}",
                    serverId = null,
                    gearId = existing.gearId,
                    startDate = adjustedPickup.toString(),
                    endDate = existing.returnDate,
                    sourceRentalClientId = existing.clientId
                )
            )
        }
        if (nextSyncState != SyncState.SYNCED.name) {
            syncScheduler.enqueueSync()
        }
    }

    /** Attaches staged pickup photo paths after pickup succeeded (used when immediate upload failed). */
    suspend fun queuePendingPickupPhotos(rentalId: Int, localPaths: List<String>) {
        if (localPaths.isEmpty()) return
        val existing = rentalDao.getById(rentalId) ?: return
        rentalDao.upsert(
            existing.copy(
                pendingPickupPhotos = (existing.pendingPickupPhotos + localPaths).distinct(),
                syncState = SyncState.PENDING_UPSERT.name
            )
        )
        syncScheduler.enqueueSync()
    }

    suspend fun markAsReturned(
        rentalId: Int,
        depositStatus: String? = null,
        depositRefundAmount: Int? = null,
        returnNotes: String? = null,
        pendingReturnPhotos: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        if (existing.toRental().status != RentalStatus.BERLANGSUNG) {
            throw IllegalStateException("Sewa ini belum diambil atau sudah selesai")
        }
        val nextReview = when (depositStatus) {
            DepositStatus.DISPUTED.name -> OwnerReview.DISPUTED.name
            null -> existing.ownerReview
            else -> OwnerReview.PENDING.name
        }
        rentalDao.upsert(
            existing.copy(
                statusOverride = RentalStatus.SELESAI.name,
                depositStatus = depositStatus,
                depositRefundAmount = depositRefundAmount,
                returnNotes = returnNotes,
                ownerReview = nextReview,
                pendingReturnPhotos = (existing.pendingReturnPhotos + pendingReturnPhotos).distinct(),
                updatedAtMillis = System.currentTimeMillis(),
                syncState = SyncState.PENDING_UPSERT.name
            )
        )
        syncScheduler.enqueueSync()
    }

    suspend fun cancelRental(rentalId: Int): Result<String> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        val cancelledClientId = depositMutex.withLock {
            val current = rentalDao.getById(rentalId) ?: existing
            if (current.toRental().status != RentalStatus.MENUNGGU) {
                throw IllegalStateException("Sewa ini sudah tidak bisa dibatalkan")
            }
            cancelWithRefund(current, returnNotes = null)
            current.clientId
        }
        syncScheduler.enqueueSync()
        cancelledClientId
    }

    /**
     * Cancels rentals that were never picked up before their return date and refunds their deposit.
     * Returns the cancelled rentals' client IDs so callers can credit refunds idempotently.
     */
    suspend fun expireUnclaimed(today: LocalDate = LocalDate.now()): Result<List<String>> = runCatching {
        val cancelledClientIds = depositMutex.withLock {
            val expired = rentalDao.getAllIncludingDeleted().filter { entity ->
                !entity.deleted && DepositPolicy.isUnclaimedPastReturn(entity.toRental(), today)
            }
            // Each rental is written on its own; one that fails stays waiting and is retried next time,
            // so the returned IDs match exactly the deposits that need crediting.
            expired.mapNotNull { entity ->
                runCatching {
                    cancelWithRefund(
                        entity,
                        returnNotes = "Gear tidak diambil sampai tanggal kembali. Sewa dibatalkan otomatis dan deposit dikembalikan."
                    )
                    entity.clientId
                }.getOrNull()
            }
        }
        if (cancelledClientIds.isNotEmpty()) syncScheduler.enqueueSync()
        cancelledClientIds
    }

    private suspend fun cancelWithRefund(existing: RentalEntity, returnNotes: String?) {
        rentalDao.upsert(
            existing.copy(
                statusOverride = RentalStatus.DIBATALKAN.name,
                depositStatus = DepositStatus.REFUNDED.name,
                depositRefundAmount = DepositPolicy.DEPOSIT,
                returnNotes = returnNotes ?: existing.returnNotes,
                updatedAtMillis = System.currentTimeMillis(),
                syncState = SyncState.PENDING_UPSERT.name
            )
        )
        bookingDao.deleteByRentalClientId(existing.clientId)
    }

    suspend fun deleteRental(rentalId: Int): Result<Unit> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        val currentStatus = existing.toRental().status
        if (currentStatus != RentalStatus.MENUNGGU && currentStatus != RentalStatus.DIBATALKAN) {
            throw IllegalStateException("Sewa yang sedang berjalan atau sudah selesai tidak bisa dihapus")
        }
        bookingDao.deleteByRentalClientId(existing.clientId)
        when (SyncConflictResolver.deleteAction(existing.serverId)) {
            DeleteAction.HARD_DELETE_LOCAL -> {
                rentalDao.hardDeleteByClientId(existing.clientId)
            }
            DeleteAction.MARK_TOMBSTONE -> {
                rentalDao.upsert(
                    existing.copy(
                        deleted = true,
                        syncState = SyncState.PENDING_DELETE.name,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                syncScheduler.enqueueSync()
            }
        }
    }

    suspend fun clearLocalRentals() {
        rentalDao.clearAll()
        bookingDao.deleteAllLocalRentalBookings()
        incomingRentalDao.clearAll()
    }
}