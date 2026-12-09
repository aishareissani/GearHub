package org.umn.gearhub.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GearEntity::class,
        RentalEntity::class,
        BookingEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(StringListConverters::class)
abstract class GearHubDatabase : RoomDatabase() {
    abstract fun gearDao(): GearDao
    abstract fun rentalDao(): RentalDao
    abstract fun bookingDao(): BookingDao

    companion object {
        private const val DB_NAME = "gearhub_offline.db"

        /**
         * Adds the deposit columns to rentals. Some version-1 databases were created after the columns
         * joined the entity, so each column is added only when it is missing.
         */
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existing = mutableSetOf<String>()
                db.query("PRAGMA table_info(rentals)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) existing += cursor.getString(nameIndex)
                }
                if ("depositStatus" !in existing) db.execSQL("ALTER TABLE rentals ADD COLUMN depositStatus TEXT")
                if ("returnNotes" !in existing) db.execSQL("ALTER TABLE rentals ADD COLUMN returnNotes TEXT")
            }
        }

        /**
         * Adds two-phase escrow review fields and offline condition photo queues to rentals.
         */
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existing = mutableSetOf<String>()
                db.query("PRAGMA table_info(rentals)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) existing += cursor.getString(nameIndex)
                }
                if ("ownerReview" !in existing) db.execSQL("ALTER TABLE rentals ADD COLUMN ownerReview TEXT")
                if ("depositRefundAmount" !in existing) db.execSQL("ALTER TABLE rentals ADD COLUMN depositRefundAmount INTEGER")
                if ("paidAmount" !in existing) db.execSQL("ALTER TABLE rentals ADD COLUMN paidAmount INTEGER")
                if ("pendingPickupPhotos" !in existing) {
                    db.execSQL("ALTER TABLE rentals ADD COLUMN pendingPickupPhotos TEXT NOT NULL DEFAULT '[]'")
                }
                if ("pendingReturnPhotos" !in existing) {
                    db.execSQL("ALTER TABLE rentals ADD COLUMN pendingReturnPhotos TEXT NOT NULL DEFAULT '[]'")
                }
            }
        }

        /**
         * Adds offline bilateral pickup PIN queue column to rentals.
         */
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existing = mutableSetOf<String>()
                db.query("PRAGMA table_info(rentals)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) existing += cursor.getString(nameIndex)
                }
                if ("pendingPickupCode" !in existing) {
                    db.execSQL("ALTER TABLE rentals ADD COLUMN pendingPickupCode TEXT")
                }
            }
        }

        fun create(context: Context): GearHubDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GearHubDatabase::class.java,
                DB_NAME
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
