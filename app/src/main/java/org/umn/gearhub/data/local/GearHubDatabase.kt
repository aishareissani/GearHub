package org.umn.gearhub.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        GearEntity::class,
        RentalEntity::class,
        BookingEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(StringListConverters::class)
abstract class GearHubDatabase : RoomDatabase() {
    abstract fun gearDao(): GearDao
    abstract fun rentalDao(): RentalDao
    abstract fun bookingDao(): BookingDao

    companion object {
        private const val DB_NAME = "gearhub_offline.db"

        fun create(context: Context): GearHubDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GearHubDatabase::class.java,
                DB_NAME
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }
}
