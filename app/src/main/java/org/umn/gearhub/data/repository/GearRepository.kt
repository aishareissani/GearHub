package org.umn.gearhub.data.repository

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.umn.gearhub.data.local.GearDao
import org.umn.gearhub.data.local.GearEntity
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.data.sync.DeleteAction
import org.umn.gearhub.data.sync.SyncConflictResolver
import org.umn.gearhub.data.sync.SyncScheduler
import java.time.LocalDate
import java.util.UUID

/**
 * Offline-first repository for Gears. Room is the single source of truth;
 * all local writes mark rows pending and enqueue background WorkManager sync.
 */
class GearRepository(
    private val gearDao: GearDao,
    private val mediaRepository: MediaRepository,
    private val authRepository: AuthRepository,
    private val syncScheduler: SyncScheduler
) {
    fun observeAll(): Flow<List<Gear>> =
        gearDao.observeActive().map { entities -> entities.map(GearEntity::toGear) }

    fun observeById(id: Int): Flow<Gear?> =
        gearDao.observeById(id).map { it?.toGear() }

    fun observeByOwner(ownerId: String?, ownerName: String): Flow<List<Gear>> =
        observeAll().map { gears ->
            gears.filter { gear ->
                (ownerId != null && gear.ownerId == ownerId) ||
                    gear.ownerName.equals(ownerName, ignoreCase = true)
            }
        }

    suspend fun getById(id: Int): Gear? = gearDao.getById(id)?.toGear()

    /**
     * Saves a new gear locally first (including staging picked images on disk),
     * then schedules automatic sync so it works seamlessly while offline.
     */
    suspend fun createGear(
        name: String,
        category: GearCategory,
        pricePerDay: Int,
        ownerName: String,
        location: String,
        description: List<String>,
        specs: List<String>,
        included: List<String>,
        availableFrom: LocalDate,
        availableUntil: LocalDate,
        imageUris: List<Uri>,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<Gear> = runCatching {
        val stagedPaths = mediaRepository.stageImagesLocally(imageUris, prefix = "gear")
        val clientId = UUID.randomUUID().toString()
        val nextNegativeId = minOf(0, gearDao.minLocalId() ?: 0) - 1
        val now = System.currentTimeMillis()
        val entity = GearEntity(
            clientId = clientId,
            localId = nextNegativeId,
            serverId = null,
            ownerId = authRepository.currentUserId(),
            name = name.trim(),
            category = category.name,
            pricePerDay = pricePerDay,
            rating = 0.0,
            reviewCount = 0,
            distanceKm = 0.5,
            ownerName = ownerName,
            location = location,
            description = description,
            specs = specs,
            included = included,
            availableFrom = availableFrom.toString(),
            availableUntil = availableUntil.toString(),
            images = stagedPaths,
            updatedAtMillis = now,
            syncState = SyncState.PENDING_UPSERT.name,
            deleted = false,
            latitude = latitude,
            longitude = longitude
        )
        gearDao.upsert(entity)
        syncScheduler.enqueueSync()
        entity.toGear()
    }

    /**
     * Updates an owned gear in Room and queues an upsert sync. Works while offline.
     */
    suspend fun updateGear(
        clientId: String,
        name: String,
        pricePerDay: Int,
        location: String,
        description: List<String>,
        availableFrom: LocalDate,
        availableUntil: LocalDate
    ): Result<Unit> = runCatching {
        val existing = gearDao.getByClientId(clientId)
            ?: throw IllegalStateException("Gear tidak ditemukan")
        val updated = existing.copy(
            name = name.trim(),
            pricePerDay = pricePerDay,
            location = location.trim(),
            latitude = if (location.trim() == existing.location) existing.latitude else null,
            longitude = if (location.trim() == existing.location) existing.longitude else null,
            description = description,
            availableFrom = availableFrom.toString(),
            availableUntil = availableUntil.toString(),
            updatedAtMillis = System.currentTimeMillis(),
            syncState = SyncState.PENDING_UPSERT.name,
            deleted = false
        )
        gearDao.upsert(updated)
        syncScheduler.enqueueSync()
    }

    /**
     * Deletes an owned gear locally (hard-deletes if never synced, otherwise soft-delete tombstone)
     * and enqueues background sync.
     */
    suspend fun deleteGear(clientId: String): Result<Unit> = runCatching {
        val existing = gearDao.getByClientId(clientId)
            ?: throw IllegalStateException("Gear tidak ditemukan")
        when (SyncConflictResolver.deleteAction(existing.serverId)) {
            DeleteAction.HARD_DELETE_LOCAL -> {
                gearDao.hardDeleteByClientId(clientId)
            }
            DeleteAction.MARK_TOMBSTONE -> {
                gearDao.upsert(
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
}
