package org.umn.gearhub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.umn.gearhub.data.local.BookingDao
import org.umn.gearhub.data.local.BookingEntity
import org.umn.gearhub.data.local.GearDao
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
import java.time.LocalDate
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

    /** Online-only: rentals other users made on the signed-in user's gear. */
    suspend fun fetchIncomingRentals(): Result<List<Rental>> = runCatching {
        val ownerId = authRepository.currentUserId() ?: return@runCatching emptyList()
        remoteDataSource.fetchIncomingRentals(ownerId).map { (row, ownerView) ->
            row.toRental().copy(
                depositStatus = DepositStatus.fromStringOrNull(row.depositStatus),
                returnNotes = row.returnNotes,
                renterName = ownerView.renterName,
                ownerReview = OwnerReview.fromStringOrNull(ownerView.ownerReview)
            )
        }
    }

    /** Online-only: the owner approves or disputes a returned rental's deposit settlement. */
    suspend fun reviewReturn(clientId: String, approve: Boolean, note: String? = null): Result<Unit> = runCatching {
        remoteDataSource.reviewReturn(clientId, approve, note?.trim()?.takeIf { it.isNotEmpty() })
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

    suspend fun markAsPickedUp(rentalId: Int): Result<Unit> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        val today = LocalDate.now()
        val currentPickup = LocalDate.parse(existing.pickupDate)
        val adjustedPickup = if (currentPickup.isAfter(today)) today else currentPickup
        rentalDao.upsert(
            existing.copy(
                pickupDate = adjustedPickup.toString(),
                statusOverride = RentalStatus.BERLANGSUNG.name,
                updatedAtMillis = System.currentTimeMillis(),
                syncState = SyncState.PENDING_UPSERT.name
            )
        )
        syncScheduler.enqueueSync()
    }

    suspend fun markAsReturned(rentalId: Int, depositStatus: String? = null, returnNotes: String? = null): Result<Unit> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        rentalDao.upsert(
            existing.copy(
                statusOverride = RentalStatus.SELESAI.name,
                depositStatus = depositStatus,
                returnNotes = returnNotes,
                updatedAtMillis = System.currentTimeMillis(),
                syncState = SyncState.PENDING_UPSERT.name
            )
        )
        syncScheduler.enqueueSync()
    }

    suspend fun cancelRental(rentalId: Int): Result<Unit> = runCatching {
        val existing = rentalDao.getById(rentalId)
            ?: throw IllegalStateException("Data sewa tidak ditemukan")
        depositMutex.withLock {
            val current = rentalDao.getById(rentalId) ?: existing
            if (current.toRental().status != RentalStatus.MENUNGGU) {
                throw IllegalStateException("Sewa ini sudah tidak bisa dibatalkan")
            }
            cancelWithRefund(current, returnNotes = null)
        }
        syncScheduler.enqueueSync()
    }

    /**
     * Cancels rentals that were never picked up before their return date and refunds their deposit.
     * Returns how many rentals were cancelled.
     */
    suspend fun expireUnclaimed(today: LocalDate = LocalDate.now()): Result<Int> = runCatching {
        val cancelled = depositMutex.withLock {
            val expired = rentalDao.getAllIncludingDeleted().filter { entity ->
                !entity.deleted && DepositPolicy.isUnclaimedPastReturn(entity.toRental(), today)
            }
            // Each rental is written on its own; one that fails stays waiting and is retried next time,
            // so the returned count matches exactly the deposits that need crediting.
            expired.count { entity ->
                runCatching {
                    cancelWithRefund(
                        entity,
                        returnNotes = "Gear tidak diambil sampai tanggal kembali. Sewa dibatalkan otomatis dan deposit dikembalikan."
                    )
                }.isSuccess
            }
        }
        if (cancelled > 0) syncScheduler.enqueueSync()
        cancelled
    }

    private suspend fun cancelWithRefund(existing: RentalEntity, returnNotes: String?) {
        rentalDao.upsert(
            existing.copy(
                statusOverride = RentalStatus.DIBATALKAN.name,
                depositStatus = DepositStatus.REFUNDED.name,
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
    }
}