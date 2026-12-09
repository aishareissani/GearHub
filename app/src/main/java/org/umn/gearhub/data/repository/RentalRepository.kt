package org.umn.gearhub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.umn.gearhub.data.local.BookingDao
import org.umn.gearhub.data.local.BookingEntity
import org.umn.gearhub.data.local.GearDao
import org.umn.gearhub.data.local.RentalDao
import org.umn.gearhub.data.local.RentalEntity
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.data.sync.DeleteAction
import org.umn.gearhub.data.sync.SyncConflictResolver
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.BookingAvailability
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
    private val syncScheduler: SyncScheduler
) {
    fun observeAll(): Flow<List<Rental>> =
        rentalDao.observeActive().map { entities -> entities.map(RentalEntity::toRental) }

    fun observeById(id: Int): Flow<Rental?> =
        rentalDao.observeById(id).map { it?.toRental() }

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
        val clientId = UUID.randomUUID().toString()
        val nextNegativeId = minOf(0, rentalDao.minLocalId() ?: 0) - 1
        val now = System.currentTimeMillis()
        val initialStatus = if (LocalDate.now().isBefore(pickup)) RentalStatus.MENUNGGU else RentalStatus.BERLANGSUNG

        val entity = RentalEntity(
            clientId = clientId,
            localId = nextNegativeId,
            serverId = null,
            userId = authRepository.currentUserId(),
            gearId = gear?.stableId ?: gearId,
            gearClientId = gear?.clientId,
            pickupDate = pickup.toString(),
            returnDate = returnDate.toString(),
            paymentMethodId = methodId,
            statusOverride = initialStatus.name,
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
        rentalDao.upsert(
            existing.copy(
                statusOverride = RentalStatus.DIBATALKAN.name,
                updatedAtMillis = System.currentTimeMillis(),
                syncState = SyncState.PENDING_UPSERT.name
            )
        )
        bookingDao.deleteByRentalClientId(existing.clientId)
        syncScheduler.enqueueSync()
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
