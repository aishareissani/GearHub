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
        BookingEntity::class,
        IncomingRentalEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(StringListConverters::class)
abstract class GearHubDatabase : RoomDatabase() {
    abstract fun gearDao(): GearDao
    abstract fun rentalDao(): RentalDao
    abstract fun bookingDao(): BookingDao
    abstract fun incomingRentalDao(): IncomingRentalDao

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

        /**
         * Persists the owner's GPS position on gears so distance uses the real pickup point.
         */
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existing = mutableSetOf<String>()
                db.query("PRAGMA table_info(gears)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) existing += cursor.getString(nameIndex)
                }
                if ("latitude" !in existing) db.execSQL("ALTER TABLE gears ADD COLUMN latitude REAL")
                if ("longitude" !in existing) db.execSQL("ALTER TABLE gears ADD COLUMN longitude REAL")
            }
        }

        /**
         * Adds the read-only cache of rentals other users made on the owner's gear, so the owner's
         * "Gear disewa" tab still shows the last synced list offline.
         */
        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `incoming_rentals` (" +
                        "`clientId` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `id` INTEGER NOT NULL, " +
                        "`gearId` INTEGER NOT NULL, `pickupDate` TEXT NOT NULL, `returnDate` TEXT NOT NULL, " +
                        "`paymentMethodId` INTEGER NOT NULL, `status` TEXT, `updatedAtMillis` INTEGER NOT NULL, " +
                        "`depositStatus` TEXT, `depositRefundAmount` INTEGER, `returnNotes` TEXT, " +
                        "`renterName` TEXT, `ownerReview` TEXT, `pickupPhotos` TEXT NOT NULL, " +
                        "`returnPhotos` TEXT NOT NULL, `pickupCode` TEXT, PRIMARY KEY(`clientId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_incoming_rentals_ownerId` ON `incoming_rentals` (`ownerId`)"
                )
            }
        }

        fun create(context: Context): GearHubDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GearHubDatabase::class.java,
                DB_NAME
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
