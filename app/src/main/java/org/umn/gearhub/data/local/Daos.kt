package org.umn.gearhub.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface GearDao {
    @Query("SELECT * FROM gears WHERE deleted = 0 ORDER BY CASE WHEN serverId IS NULL THEN 1 ELSE 0 END, serverId ASC, localId DESC")
    fun observeActive(): Flow<List<GearEntity>>

    @Query("SELECT * FROM gears WHERE (localId = :id OR serverId = :id) AND deleted = 0 LIMIT 1")
    fun observeById(id: Int): Flow<GearEntity?>

    @Query("SELECT * FROM gears WHERE (localId = :id OR serverId = :id) AND deleted = 0 LIMIT 1")
    suspend fun getById(id: Int): GearEntity?

    @Query("SELECT * FROM gears WHERE clientId = :clientId LIMIT 1")
    suspend fun getByClientId(clientId: String): GearEntity?

    @Query("SELECT * FROM gears")
    suspend fun getAllIncludingDeleted(): List<GearEntity>

    @Query("SELECT * FROM gears WHERE syncState != 'SYNCED' ORDER BY updatedAtMillis ASC")
    suspend fun getPending(): List<GearEntity>

    @Query("SELECT COUNT(*) FROM gears WHERE syncState != 'SYNCED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT MIN(localId) FROM gears")
    suspend fun minLocalId(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GearEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<GearEntity>)

    @Query("DELETE FROM gears WHERE clientId = :clientId")
    suspend fun hardDeleteByClientId(clientId: String)

    @Query("DELETE FROM gears WHERE syncState = 'SYNCED' AND clientId NOT IN (:remoteClientIds)")
    suspend fun deleteSyncedNotIn(remoteClientIds: List<String>)

    @Query("DELETE FROM gears WHERE syncState = 'SYNCED'")
    suspend fun deleteAllSynced()
}

@Dao
interface RentalDao {
    @Query("SELECT * FROM rentals WHERE deleted = 0 ORDER BY pickupDate DESC, updatedAtMillis DESC")
    fun observeActive(): Flow<List<RentalEntity>>

    @Query("SELECT * FROM rentals WHERE (localId = :id OR serverId = :id) AND deleted = 0 LIMIT 1")
    fun observeById(id: Int): Flow<RentalEntity?>

    @Query("SELECT * FROM rentals WHERE (localId = :id OR serverId = :id) AND deleted = 0 LIMIT 1")
    suspend fun getById(id: Int): RentalEntity?

    @Query("SELECT * FROM rentals WHERE clientId = :clientId LIMIT 1")
    suspend fun getByClientId(clientId: String): RentalEntity?

    @Query("SELECT * FROM rentals")
    suspend fun getAllIncludingDeleted(): List<RentalEntity>

    @Query("SELECT * FROM rentals WHERE syncState != 'SYNCED' ORDER BY updatedAtMillis ASC")
    suspend fun getPending(): List<RentalEntity>

    @Query("SELECT COUNT(*) FROM rentals WHERE syncState != 'SYNCED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT MIN(localId) FROM rentals")
    suspend fun minLocalId(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RentalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RentalEntity>)

    @Query("UPDATE rentals SET gearId = :newGearId WHERE gearClientId = :gearClientId")
    suspend fun remapGearId(gearClientId: String, newGearId: Int)

    @Query("DELETE FROM rentals WHERE clientId = :clientId")
    suspend fun hardDeleteByClientId(clientId: String)

    @Query("DELETE FROM rentals WHERE syncState = 'SYNCED' AND serverId IS NOT NULL AND clientId NOT IN (:remoteClientIds)")
    suspend fun deleteSyncedNotIn(remoteClientIds: List<String>)

    @Query("DELETE FROM rentals WHERE syncState = 'SYNCED' AND serverId IS NOT NULL")
    suspend fun deleteAllSynced()

    @Query("DELETE FROM rentals")
    suspend fun clearAll()
}

@Dao
interface BookingDao {
    @Query("SELECT * FROM bookings")
    fun observeAll(): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings")
    suspend fun getAll(): List<BookingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BookingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<BookingEntity>)

    @Query("DELETE FROM bookings WHERE sourceRentalClientId IS NULL")
    suspend fun deleteAllServerBookings()

    @Query("DELETE FROM bookings WHERE sourceRentalClientId = :rentalClientId")
    suspend fun deleteByRentalClientId(rentalClientId: String)

    @Query("DELETE FROM bookings WHERE sourceRentalClientId IS NOT NULL")
    suspend fun deleteAllLocalRentalBookings()

    @Query("UPDATE bookings SET gearId = :newGearId WHERE gearId = :oldGearId")
    suspend fun remapGearId(oldGearId: Int, newGearId: Int)
}

@Dao
abstract class IncomingRentalDao {
    @Query("SELECT * FROM incoming_rentals WHERE ownerId = :ownerId ORDER BY pickupDate DESC")
    abstract fun observeByOwner(ownerId: String): Flow<List<IncomingRentalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertAll(entities: List<IncomingRentalEntity>)

    @Query("DELETE FROM incoming_rentals WHERE ownerId = :ownerId")
    protected abstract suspend fun deleteByOwner(ownerId: String)

    @Query("DELETE FROM incoming_rentals")
    abstract suspend fun clearAll()

    /** Swaps the owner's cached rentals for the server's latest list in one transaction. */
    @Transaction
    open suspend fun replaceForOwner(ownerId: String, entities: List<IncomingRentalEntity>) {
        deleteByOwner(ownerId)
        insertAll(entities)
    }
}
