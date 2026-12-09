package org.umn.gearhub.data.sync

import android.content.Context
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.umn.gearhub.GearHubApp
import org.umn.gearhub.data.local.GearEntity
import org.umn.gearhub.data.local.RentalEntity
import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.OwnerReview
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.data.remote.GearRow
import org.umn.gearhub.data.remote.RentalRow
import org.umn.gearhub.data.repository.ConditionPhotoStage
import org.umn.gearhub.util.DepositNotifier
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.util.PickupPinPolicy
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.SaldoStore
import org.umn.gearhub.util.formatRupiah
import java.time.LocalDate
import java.time.temporal.ChronoUnit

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
            val saldoStore = container.saldoStore
            val walletRepository = container.walletRepository
            var hadPendingPhotoFailure = false

            pushPendingGears(gearDao, rentalDao, bookingDao, remote, media, currentUserId)
            if (currentUserId != null) {
                hadPendingPhotoFailure = pushPendingRentals(db, gearDao, rentalDao, bookingDao, remote, media, saldoStore, currentUserId)
            }

            pullGears(gearDao, remote)
            pullBookings(bookingDao, remote)
            if (currentUserId != null) {
                pullRentals(rentalDao, gearDao, remote, saldoStore, currentUserId)
                walletRepository.refreshBalance()
            }

            if (hadPendingPhotoFailure) {
                syncManager.onSyncFailed("Foto kondisi gagal diunggah; akan dicoba ulang otomatis")
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            } else {
                syncManager.onSyncSucceeded()
                Result.success()
            }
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
        db: org.umn.gearhub.data.local.GearHubDatabase,
        gearDao: org.umn.gearhub.data.local.GearDao,
        rentalDao: org.umn.gearhub.data.local.RentalDao,
        bookingDao: org.umn.gearhub.data.local.BookingDao,
        remote: org.umn.gearhub.data.remote.SupabaseRemoteDataSource,
        media: org.umn.gearhub.data.repository.MediaRepository,
        saldoStore: SaldoStore,
        currentUserId: String
    ): Boolean {
        var hadPhotoUploadFailure = false
        val pending = rentalDao.getPending()
        for (entity in pending) {
            val state = SyncState.fromString(entity.syncState)
            when (SyncConflictResolver.planPush(state, entity.serverId, entity.deleted)) {
                PushOperation.UPSERT -> {
                    val gearServerId = resolveGearServerId(entity, gearDao) ?: continue

                    // If an offline pickup queued a 6-digit handoff PIN for an already-synced rental,
                    // verify it via confirm_rental_pickup RPC before running the normal upsert.
                    var pinVerifiedThisRun = false
                    val queuedPin = entity.pendingPickupCode
                    if (entity.serverId != null && !queuedPin.isNullOrBlank()) {
                        val pinResult = runCatching {
                            remote.confirmPickup(entity.clientId, queuedPin, entity.pickupDate)
                        }
                        if (pinResult.isSuccess) {
                            pinVerifiedThisRun = true
                        } else {
                            val pinErr = pinResult.exceptionOrNull()
                            if (PickupPinPolicy.isWrongPinError(pinErr?.message)) {
                                revertWrongOfflinePickupPin(db, entity, gearDao, rentalDao)
                                continue
                            }
                            if (SyncConflictResolver.isPermanentRentalRejection(pinErr?.message)) {
                                // Rental is no longer MENUNGGU on server (e.g., cancelled/expired); clear local PIN and let pullRentals reconcile.
                                db.withTransaction {
                                    val latest = rentalDao.getByClientId(entity.clientId)
                                    if (latest != null && latest.updatedAtMillis == entity.updatedAtMillis) {
                                        rentalDao.upsert(
                                            latest.copy(
                                                pendingPickupCode = null,
                                                pendingPickupPhotos = emptyList(),
                                                syncState = SyncState.SYNCED.name
                                            )
                                        )
                                    }
                                }
                                continue
                            }
                            if (!PickupPinPolicy.isRpcNotDeployed(pinErr?.message)) {
                                throw pinErr ?: IllegalStateException("Gagal memverifikasi kode serah-terima")
                            }
                            pinVerifiedThisRun = true
                        }
                    }

                    val row = RentalRow.fromEntity(entity, gearServerId, currentUserId)
                    val upsertResult = runCatching { remote.upsertRental(row) }
                    if (upsertResult.isFailure) {
                        val err = upsertResult.exceptionOrNull()
                        if (entity.serverId == null && SyncConflictResolver.isPermanentRentalRejection(err?.message)) {
                            compensateRejectedOfflineBooking(entity, gearDao, rentalDao, bookingDao, saldoStore, err?.message)
                            continue
                        }
                        if (entity.serverId != null &&
                            (SyncConflictResolver.isPermanentRentalRejection(err?.message) ||
                                PickupPinPolicy.isWrongPinError(err?.message))
                        ) {
                            // Server rejected an illegal/stale local edit; let pullRentals reconcile authoritative state.
                            db.withTransaction {
                                val latest = rentalDao.getByClientId(entity.clientId)
                                if (latest != null && latest.updatedAtMillis == entity.updatedAtMillis) {
                                    rentalDao.upsert(
                                        latest.copy(
                                            pendingPickupCode = null,
                                            syncState = SyncState.SYNCED.name
                                        )
                                    )
                                }
                            }
                            continue
                        }
                        throw err ?: IllegalStateException("Gagal menyinkronkan data sewa")
                    }

                    val (saved, serverMeta) = upsertResult.getOrThrow()
                    val pickupUploaded = uploadPendingPhotos(
                        clientId = entity.clientId,
                        stage = ConditionPhotoStage.PICKUP,
                        paths = entity.pendingPickupPhotos,
                        media = media
                    )
                    val returnUploaded = uploadPendingPhotos(
                        clientId = entity.clientId,
                        stage = ConditionPhotoStage.RETURN,
                        paths = entity.pendingReturnPhotos,
                        media = media
                    )
                    if (!pickupUploaded || !returnUploaded) {
                        hadPhotoUploadFailure = true
                    }
                    val uploadedPickupSet = if (pickupUploaded) entity.pendingPickupPhotos.toSet() else emptySet()
                    val uploadedReturnSet = if (returnUploaded) entity.pendingReturnPhotos.toSet() else emptySet()

                    var reconciledPair: Pair<RentalEntity, RentalEntity>? = null
                    db.withTransaction {
                        val latest = rentalDao.getByClientId(entity.clientId) ?: return@withTransaction
                        val remainingPickup = latest.pendingPickupPhotos.filterNot { it in uploadedPickupSet }
                        val remainingReturn = latest.pendingReturnPhotos.filterNot { it in uploadedReturnSet }
                        val remainingPin = if (pinVerifiedThisRun && latest.pendingPickupCode == queuedPin) {
                            null
                        } else {
                            latest.pendingPickupCode
                        }
                        val hasConcurrentLocalEdit = latest.updatedAtMillis > entity.updatedAtMillis
                        val nextSyncState = if (!hasConcurrentLocalEdit &&
                            remainingPickup.isEmpty() &&
                            remainingReturn.isEmpty() &&
                            remainingPin == null
                        ) {
                            SyncState.SYNCED.name
                        } else {
                            SyncState.PENDING_UPSERT.name
                        }
                        val updatedEntity = if (hasConcurrentLocalEdit) {
                            latest.copy(
                                serverId = saved.id ?: latest.serverId,
                                gearId = gearServerId,
                                userId = saved.userId ?: latest.userId ?: currentUserId,
                                ownerReview = serverMeta.ownerReview ?: latest.ownerReview,
                                depositRefundAmount = serverMeta.depositRefundAmount ?: latest.depositRefundAmount,
                                pendingPickupPhotos = remainingPickup,
                                pendingReturnPhotos = remainingReturn,
                                pendingPickupCode = remainingPin,
                                syncState = nextSyncState
                            )
                        } else {
                            latest.copy(
                                serverId = saved.id ?: latest.serverId,
                                gearId = gearServerId,
                                userId = saved.userId ?: latest.userId ?: currentUserId,
                                statusOverride = saved.status ?: latest.statusOverride,
                                depositStatus = saved.depositStatus ?: latest.depositStatus,
                                depositRefundAmount = serverMeta.depositRefundAmount ?: latest.depositRefundAmount,
                                returnNotes = saved.returnNotes ?: latest.returnNotes,
                                ownerReview = serverMeta.ownerReview ?: latest.ownerReview,
                                pendingPickupPhotos = remainingPickup,
                                pendingReturnPhotos = remainingReturn,
                                pendingPickupCode = remainingPin,
                                updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(saved.updatedAt)
                                    .takeIf { it > 0L } ?: latest.updatedAtMillis,
                                syncState = nextSyncState
                            )
                        }
                        rentalDao.upsert(updatedEntity)
                        // Server trigger now owns the booking row; drop the temporary local booking mirror.
                        bookingDao.deleteByRentalClientId(entity.clientId)
                        reconciledPair = updatedEntity to latest
                    }
                    reconciledPair?.let { (updated, before) ->
                        reconcileRenterSettlement(updated, before, gearDao, saldoStore)
                    }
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
        return hadPhotoUploadFailure
    }

    private suspend fun revertWrongOfflinePickupPin(
        db: org.umn.gearhub.data.local.GearHubDatabase,
        entity: RentalEntity,
        gearDao: org.umn.gearhub.data.local.GearDao,
        rentalDao: org.umn.gearhub.data.local.RentalDao
    ) {
        val gearName = gearDao.getById(entity.gearId)?.name ?: "gear"
        db.withTransaction {
            val latest = rentalDao.getByClientId(entity.clientId) ?: return@withTransaction
            if (latest.updatedAtMillis != entity.updatedAtMillis) return@withTransaction
            rentalDao.upsert(
                latest.copy(
                    statusOverride = RentalStatus.MENUNGGU.name,
                    depositStatus = null,
                    depositRefundAmount = null,
                    returnNotes = null,
                    ownerReview = null,
                    pendingPickupCode = null,
                    pendingPickupPhotos = emptyList(),
                    pendingReturnPhotos = emptyList(),
                    syncState = SyncState.SYNCED.name
                )
            )
        }
        DepositNotifier.notify(
            applicationContext,
            entity.stableId,
            "Kode serah-terima tidak cocok",
            "Kode 6 digit untuk $gearName ditolak server. Ulangi cek kondisi pengambilan dengan kode dari pemilik."
        )
    }

    private suspend fun uploadPendingPhotos(
        clientId: String,
        stage: ConditionPhotoStage,
        paths: List<String>,
        media: org.umn.gearhub.data.repository.MediaRepository
    ): Boolean {
        if (paths.isEmpty()) return true
        return media.uploadStagedConditionPhotos(clientId, stage, paths).isSuccess
    }

    /**
     * Compensating transaction when an offline-created rental is permanently rejected by the server
     * (for example, another renter booked the overlapping dates first). Cancels the local row,
     * removes the optimistic local booking, and refunds the exact Saldo GearHub amount debited.
     */
    private suspend fun compensateRejectedOfflineBooking(
        entity: RentalEntity,
        gearDao: org.umn.gearhub.data.local.GearDao,
        rentalDao: org.umn.gearhub.data.local.RentalDao,
        bookingDao: org.umn.gearhub.data.local.BookingDao,
        saldoStore: SaldoStore,
        reason: String?
    ) {
        val refundTotal = entity.paidAmount ?: if (entity.paymentMethodId == 1) {
            run {
                val gear = gearDao.getById(entity.gearId)
                val days = ChronoUnit.DAYS.between(
                    LocalDate.parse(entity.pickupDate),
                    LocalDate.parse(entity.returnDate)
                ).toInt().coerceAtLeast(1)
                (gear?.pricePerDay ?: 0) * days + PriceCalculator.SERVICE_FEE + PriceCalculator.DEPOSIT
            }
        } else {
            0
        }
        val cleanReason = reason?.takeIf { it.isNotBlank() } ?: "Tanggal sudah dibooking pengguna lain"
        val note = buildString {
            append("Booking offline dibatalkan otomatis: $cleanReason.")
            if (refundTotal > 0) append(" Dana ${formatRupiah(refundTotal)} dikembalikan ke Saldo GearHub.")
        }
        rentalDao.upsert(
            entity.copy(
                statusOverride = RentalStatus.DIBATALKAN.name,
                depositStatus = DepositStatus.REFUNDED.name,
                depositRefundAmount = PriceCalculator.DEPOSIT,
                returnNotes = note,
                pendingPickupPhotos = emptyList(),
                pendingReturnPhotos = emptyList(),
                updatedAtMillis = System.currentTimeMillis(),
                syncState = SyncState.SYNCED.name
            )
        )
        bookingDao.deleteByRentalClientId(entity.clientId)
        if (refundTotal > 0) {
            saldoStore.creditOnce("booking_rejected_${entity.clientId}", refundTotal)
        }
        DepositNotifier.notify(
            applicationContext,
            entity.stableId,
            "Booking offline dibatalkan",
            note
        )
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
        saldoStore: SaldoStore,
        currentUserId: String
    ) {
        val remoteRows = remote.fetchRentals(currentUserId)
        val localByClientId = rentalDao.getAllIncludingDeleted().associateBy { it.clientId }
        val toUpsert = mutableListOf<RentalEntity>()
        val activeRemoteIds = mutableListOf<String>()

        for ((row, serverMeta) in remoteRows) {
            val clientId = row.resolvedClientId()
            activeRemoteIds.add(clientId)
            val local = localByClientId[clientId]
            val remoteMillis = SyncConflictResolver.parseIsoInstantMillis(row.updatedAt)

            val mergedEntity: RentalEntity? = if (local == null) {
                if (!row.deleted) {
                    val gearClientId = gearDao.getById(row.gearId)?.clientId
                    row.toEntity(
                        gearClientId = gearClientId,
                        ownerReview = serverMeta.ownerReview,
                        depositRefundAmount = serverMeta.depositRefundAmount,
                        paidAmount = serverMeta.saldoDepositOrNull()
                    )
                } else null
            } else {
                val winner = SyncConflictResolver.resolveLww(
                    localUpdatedAtMillis = local.updatedAtMillis,
                    remoteUpdatedAtMillis = remoteMillis,
                    localSyncState = SyncState.fromString(local.syncState)
                )
                if (winner == MergeWinner.REMOTE) {
                    if (row.deleted) {
                        rentalDao.hardDeleteByClientId(clientId)
                        null
                    } else {
                        val hasQueuedWork = local.pendingPickupPhotos.isNotEmpty() ||
                            local.pendingReturnPhotos.isNotEmpty() ||
                            !local.pendingPickupCode.isNullOrBlank()
                        row.toEntity(
                            existingLocalId = local.localId,
                            gearClientId = local.gearClientId,
                            ownerReview = serverMeta.ownerReview,
                            depositRefundAmount = serverMeta.depositRefundAmount ?: local.depositRefundAmount,
                            paidAmount = local.paidAmount ?: serverMeta.saldoDepositOrNull(),
                            pendingPickupPhotos = local.pendingPickupPhotos,
                            pendingReturnPhotos = local.pendingReturnPhotos,
                            pendingPickupCode = local.pendingPickupCode,
                            syncState = if (hasQueuedWork) SyncState.PENDING_UPSERT else SyncState.SYNCED
                        )
                    }
                } else null
            }

            if (mergedEntity != null) {
                toUpsert.add(mergedEntity)
                reconcileRenterSettlement(mergedEntity, local, gearDao, saldoStore)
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

    /**
     * Releases escrow deposit refunds to the renter's wallet idempotently once the server marks the
     * return APPROVED or RESOLVED (or cancels an unclaimed rental), and notifies on owner disputes.
     */
    private suspend fun reconcileRenterSettlement(
        merged: RentalEntity,
        previous: RentalEntity?,
        gearDao: org.umn.gearhub.data.local.GearDao,
        saldoStore: SaldoStore
    ) {
        val rental = merged.toRental()
        val gearName = gearDao.getById(rental.gearId)?.name ?: "gear"

        if (rental.status == RentalStatus.SELESAI &&
            previous != null &&
            DepositPolicy.isNewlyReleasedReturn(OwnerReview.fromStringOrNull(previous.ownerReview), rental.ownerReview)
        ) {
            val refund = DepositPolicy.releasableRefundAmount(rental)
            if (refund > 0) {
                val key = "deposit_refund_${rental.clientId}"
                val shouldNotify = if (saldoStore.isServerLedgerActive()) {
                    saldoStore.markSettledOnce(key)
                } else {
                    saldoStore.creditOnce(key, refund) != null
                }
                if (shouldNotify) {
                    val title = if (rental.ownerReview == OwnerReview.RESOLVED) {
                        "Sengketa selesai · deposit dicairkan"
                    } else {
                        "Pengembalian dikonfirmasi pemilik"
                    }
                    DepositNotifier.notify(
                        applicationContext,
                        rental.id,
                        title,
                        "Deposit ${formatRupiah(refund)} untuk $gearName sudah masuk ke Saldo GearHub."
                    )
                }
            }
        } else if (rental.ownerReview == OwnerReview.DISPUTED &&
            previous?.ownerReview != OwnerReview.DISPUTED.name
        ) {
            DepositNotifier.notify(
                applicationContext,
                rental.id,
                "Pengembalian disanggah pemilik",
                "Pemilik menyanggah laporan pengembalian $gearName. Cek rincian deposit di Aktivitas."
            )
        } else if (rental.status == RentalStatus.DIBATALKAN &&
            rental.depositStatus == DepositStatus.REFUNDED &&
            DepositPolicy.isDepositFromSaldo(rental) &&
            previous != null &&
            previous.statusOverride != RentalStatus.DIBATALKAN.name
        ) {
            val key = "cancel_refund_${rental.clientId}"
            val shouldNotify = if (saldoStore.isServerLedgerActive()) {
                saldoStore.markSettledOnce(key)
            } else {
                saldoStore.creditOnce(key, PriceCalculator.DEPOSIT) != null
            }
            if (shouldNotify) {
                DepositNotifier.notify(
                    applicationContext,
                    rental.id,
                    "Sewa dibatalkan otomatis",
                    "Deposit ${formatRupiah(PriceCalculator.DEPOSIT)} untuk $gearName dikembalikan ke Saldo GearHub."
                )
            }
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}
