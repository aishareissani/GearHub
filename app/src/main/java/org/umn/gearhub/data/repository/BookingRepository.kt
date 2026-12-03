package org.umn.gearhub.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.umn.gearhub.data.local.BookingDao
import org.umn.gearhub.data.local.BookingEntity
import org.umn.gearhub.data.model.Booking

/**
 * Offline-first repository for calendar Bookings backed by Room.
 */
class BookingRepository(
    private val bookingDao: BookingDao
) {
    fun observeAll(): Flow<List<Booking>> =
        bookingDao.observeAll().map { entities -> entities.map(BookingEntity::toBooking) }

    suspend fun getAll(): List<Booking> =
        bookingDao.getAll().map(BookingEntity::toBooking)
}
