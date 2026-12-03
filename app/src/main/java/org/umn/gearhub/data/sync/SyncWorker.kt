package org.umn.gearhub.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.umn.gearhub.GearHubApp
import org.umn.gearhub.data.local.GearEntity
import org.umn.gearhub.data.local.RentalEntity
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.data.remote.GearRow
import org.umn.gearhub.data.remote.RentalRow

/**
 * Background synchronization worker that reconciles the local Room database with Supabase.
 *
 * ### Sync Flow (Push-then-Pull)
 * 1. **Push pending gears** (`PENDING_UPSERT` / `PENDING_DELETE`):
 *    - Uploads any locally staged gear images to Supabase Storage (`gears` bucket) and replaces local
 *      paths with public HTTPS URLs.
 *    - Upserts rows using `onConflict = "client_id"` so retries never create duplicate server rows.
 *    - Remaps any local rentals/bookings pointing to an offline gear's negative `localId` once the
 *      server assigns its real positive `serverId`.
 *    - Pushes tombstones (`PENDING_DELETE`) via remote delete and purges the local tombstone after
 *      confirmation.
 * 2. **Push pending rentals** (when authenticated):
 *    - Resolves the referenced gear's `serverId` and upserts via `onConflict = "client_id"`.
 *    - Pushes rental status changes (picked-up, returned, cancelled) and deletes.
 * 3. **Pull remote -> Room**:
 *    - Fetches gears, bookings, and (if authenticated) the current user's rentals.
 *    - Merges remote rows into Room using **Last-Write-Wins (LWW)** by `updated_at`:
 *      - If the local row is `SYNCED`, the remote row is authoritative.
 *      - If the local row has unsynced edits (`PENDING_UPSERT` or `PENDING_DELETE`), the newer
 *        `updated_at` timestamp wins (ties favor remote so clients converge).
 *      - Local `SYNCED` rows missing from remote are removed; local `PENDING_DELETE` tombstones
 *        are preserved until pushed.
 *
 * ### Error Handling & Retries
 * Scheduled with `NetworkType.CONNECTED` and exponential backoff (`BackoffPolicy.EXPONENTIAL`).
 * Network or transient failures surface an Indonesian error message in [SyncManager] and return
 * [Result.retry] so WorkManager retries automatically.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? GearHubApp ?: return Result.failure()
        val container = app.container
        val syncManager = container.syncManager
        val db = container.database
        val gearDao = db.gearDao()
        val rentalDao = db.rentalDao()
        val bookingDao = db.bookingDao()
        val remote = container.remoteDataSource
        val media = container.mediaRepository
        val auth = container.authRepository

        syncManager.onSyncStarted()

        return try {
            val currentUserId = auth.currentUserId()

            pushPendingGears(gearDao, rentalDao, bookingDao, remote, media, currentUserId)
            if (currentUserId != null) {
                pushPendingRentals(gearDao, rentalDao, bookingDao, remote, currentUserId)
            }

            pullGears(gearDao, remote)
            pullBookings(bookingDao, remote)
            if (currentUserId != null) {
                pullRentals(rentalDao, gearDao, remote, currentUserId)
            }

            syncManager.onSyncSucceeded()
            Result.success()
        } catch (e: Exception) {
            val message = e.message?.takeIf { it.isNotBlank() } ?: "Gagal menyinkronkan data ke server"
            syncManager.onSyncFailed("Sinkronisasi tertunda: $message")
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private suspend fun pushPendingGears(
        gearDao: org.umn.gearhub.data.local.GearDao,
        rentalDao: org.umn.gearhub.data.local.RentalDao,
        bookingDao: org.umn.gearhub.data.local.BookingDao,
        remote: org.umn.gearhub.data.remote.SupabaseRemoteDataSource,
        media: org.umn.gearhub.data.repository.MediaRepository,
        currentUserId: String?
    ) {
        val pending = gearDao.getPending()
        for (entity in pending) {
            val state = SyncState.fromString(entity.syncState)
            when (SyncConflictResolver.planPush(state, entity.serverId, entity.deleted)) {
                PushOperation.UPSERT -> {
                    val uploadedImages = media.uploadLocalFilesOrKeepUrls(entity.images, bucket = "gears")
                    val row = GearRow.fromEntity(entity, uploadedImages, currentUserId)
                    val saved = remote.upsertGear(row)
                    val newServerId = saved.id ?: entity.serverId
                    val updatedEntity = entity.copy(
                        serverId = newServerId,
                        images = saved.images.ifEmpty { uploadedImages },
                        ownerId = saved.ownerId ?: entity.ownerId ?: currentUserId,
                        updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(saved.updatedAt)
                            .takeIf { it > 0L } ?: entity.updatedAtMillis,
                        syncState = SyncState.SYNCED.name
                    )
                    gearDao.upsert(updatedEntity)
                    if (newServerId != null && entity.localId != newServerId) {
                        rentalDao.remapGearId(entity.clientId, newServerId)
                        bookingDao.remapGearId(entity.localId, newServerId)
                    }
                }
                PushOperation.DELETE_REMOTE -> {
                    remote.deleteGear(entity.clientId)
                    gearDao.hardDeleteByClientId(entity.clientId)
                }
                PushOperation.PURGE_LOCAL_ONLY -> {
                    gearDao.hardDeleteByClientId(entity.clientId)
                }
                PushOperation.SKIP -> Unit
            }
        }
    }

    private suspend fun pushPendingRentals(
        gearDao: org.umn.gearhub.data.local.GearDao,
        rentalDao: org.umn.gearhub.data.local.RentalDao,
        bookingDao: org.umn.gearhub.data.local.BookingDao,
        remote: org.umn.gearhub.data.remote.SupabaseRemoteDataSource,
        currentUserId: String
    ) {
        val pending = rentalDao.getPending()
        for (entity in pending) {
            val state = SyncState.fromString(entity.syncState)
            when (SyncConflictResolver.planPush(state, entity.serverId, entity.deleted)) {
                PushOperation.UPSERT -> {
                    val gearServerId = resolveGearServerId(entity, gearDao) ?: continue
                    val row = RentalRow.fromEntity(entity, gearServerId, currentUserId)
                    val saved = remote.upsertRental(row)
                    val updatedEntity = entity.copy(
                        serverId = saved.id ?: entity.serverId,
                        gearId = gearServerId,
                        userId = saved.userId ?: entity.userId ?: currentUserId,
                        statusOverride = saved.status ?: entity.statusOverride,
                        updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(saved.updatedAt)
                            .takeIf { it > 0L } ?: entity.updatedAtMillis,
                        syncState = SyncState.SYNCED.name
                    )
                    rentalDao.upsert(updatedEntity)
                    // Server trigger now owns the booking row; drop the temporary local booking mirror.
                    bookingDao.deleteByRentalClientId(entity.clientId)
                }
                PushOperation.DELETE_REMOTE -> {
                    remote.deleteRental(entity.clientId)
                    bookingDao.deleteByRentalClientId(entity.clientId)
                    rentalDao.hardDeleteByClientId(entity.clientId)
                }
                PushOperation.PURGE_LOCAL_ONLY -> {
                    bookingDao.deleteByRentalClientId(entity.clientId)
                    rentalDao.hardDeleteByClientId(entity.clientId)
                }
                PushOperation.SKIP -> Unit
            }
        }
    }

    private suspend fun resolveGearServerId(
        rental: RentalEntity,
        gearDao: org.umn.gearhub.data.local.GearDao
    ): Int? {
        if (rental.gearId > 0) return rental.gearId
        val gearByClient = rental.gearClientId?.let { gearDao.getByClientId(it) }
        if (gearByClient?.serverId != null) return gearByClient.serverId
        return gearDao.getById(rental.gearId)?.serverId
    }

    private suspend fun pullGears(
        gearDao: org.umn.gearhub.data.local.GearDao,
        remote: org.umn.gearhub.data.remote.SupabaseRemoteDataSource
    ) {
        val remoteRows = remote.fetchGears()
        val localByClientId = gearDao.getAllIncludingDeleted().associateBy { it.clientId }
        val toUpsert = mutableListOf<GearEntity>()
        val activeRemoteIds = mutableListOf<String>()

        for (row in remoteRows) {
            val clientId = row.resolvedClientId()
            activeRemoteIds.add(clientId)
            val local = localByClientId[clientId]
            val remoteMillis = SyncConflictResolver.parseIsoInstantMillis(row.updatedAt)

            if (local == null) {
                if (!row.deleted) {
                    toUpsert.add(row.toEntity())
                }
            } else {
                val winner = SyncConflictResolver.resolveLww(
                    localUpdatedAtMillis = local.updatedAtMillis,
                    remoteUpdatedAtMillis = remoteMillis,
                    localSyncState = SyncState.fromString(local.syncState)
                )
                if (winner == MergeWinner.REMOTE) {
                    if (row.deleted) {
                        gearDao.hardDeleteByClientId(clientId)
                    } else {
                        toUpsert.add(row.toEntity(existingLocalId = local.localId))
                    }
                }
            }
        }

        if (toUpsert.isNotEmpty()) {
            gearDao.upsertAll(toUpsert)
        }
        if (activeRemoteIds.isEmpty()) {
            gearDao.deleteAllSynced()
        } else {
            gearDao.deleteSyncedNotIn(activeRemoteIds)
        }
    }

    private suspend fun pullBookings(
        bookingDao: org.umn.gearhub.data.local.BookingDao,
        remote: org.umn.gearhub.data.remote.SupabaseRemoteDataSource
    ) {
        val remoteBookings = remote.fetchBookings().map { it.toEntity() }
        bookingDao.deleteAllServerBookings()
        if (remoteBookings.isNotEmpty()) {
            bookingDao.upsertAll(remoteBookings)
        }
    }

    private suspend fun pullRentals(
        rentalDao: org.umn.gearhub.data.local.RentalDao,
        gearDao: org.umn.gearhub.data.local.GearDao,
        remote: org.umn.gearhub.data.remote.SupabaseRemoteDataSource,
        currentUserId: String
    ) {
        val remoteRows = remote.fetchRentals(currentUserId)
        val localByClientId = rentalDao.getAllIncludingDeleted().associateBy { it.clientId }
        val toUpsert = mutableListOf<RentalEntity>()
        val activeRemoteIds = mutableListOf<String>()

        for (row in remoteRows) {
            val clientId = row.resolvedClientId()
            activeRemoteIds.add(clientId)
            val local = localByClientId[clientId]
            val remoteMillis = SyncConflictResolver.parseIsoInstantMillis(row.updatedAt)

            if (local == null) {
                if (!row.deleted) {
                    val gearClientId = gearDao.getById(row.gearId)?.clientId
                    toUpsert.add(row.toEntity(gearClientId = gearClientId))
                }
            } else {
                val winner = SyncConflictResolver.resolveLww(
                    localUpdatedAtMillis = local.updatedAtMillis,
                    remoteUpdatedAtMillis = remoteMillis,
                    localSyncState = SyncState.fromString(local.syncState)
                )
                if (winner == MergeWinner.REMOTE) {
                    if (row.deleted) {
                        rentalDao.hardDeleteByClientId(clientId)
                    } else {
                        toUpsert.add(
                            row.toEntity(
                                existingLocalId = local.localId,
                                gearClientId = local.gearClientId
                            )
                        )
                    }
                }
            }
        }

        if (toUpsert.isNotEmpty()) {
            rentalDao.upsertAll(toUpsert)
        }
        if (activeRemoteIds.isEmpty()) {
            rentalDao.deleteAllSynced()
        } else {
            rentalDao.deleteSyncedNotIn(activeRemoteIds)
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}
