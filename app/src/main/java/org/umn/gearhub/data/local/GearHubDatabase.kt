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
    version = 2,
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

        fun create(context: Context): GearHubDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GearHubDatabase::class.java,
                DB_NAME
            ).addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
