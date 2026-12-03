package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import java.time.LocalDate

class BookingAvailabilityTest {

    private val today = LocalDate.of(2026, 12, 3)

    private val gear = Gear(
        id = 1,
        name = "Test Camera",
        category = GearCategory.KAMERA,
        pricePerDay = 100_000,
        rating = 4.8,
        reviewCount = 5,
        distanceKm = 2.0,
        ownerName = "Tester",
        location = "Gading Serpong",
        description = listOf("Good camera"),
        specs = listOf("24MP"),
        included = listOf("Body"),
        availableFrom = today,
        availableUntil = today.plusDays(20)
    )

    private val bookings = listOf(
        Booking(id = 1, gearId = 1, startDate = today.plusDays(5), endDate = today.plusDays(7))
    )

    @Test
    fun bookedDateIsNotAvailable() {
        assertFalse(BookingAvailability.isDateAvailable(gear, bookings, today.plusDays(6), today))
        assertTrue(BookingAvailability.isDateAvailable(gear, bookings, today.plusDays(2), today))
    }

    @Test
    fun pickupRequiresNextDayAlsoUnbooked() {
        assertFalse(BookingAvailability.isPickupSelectable(gear, bookings, today.plusDays(4), today))
        assertTrue(BookingAvailability.isPickupSelectable(gear, bookings, today.plusDays(3), today))
    }

    @Test
    fun returnLimitStopsDayBeforeNextBooking() {
        val limit = BookingAvailability.returnLimit(gear, bookings, today.plusDays(1))
        assertEquals(today.plusDays(4), limit?.maxDate)
        assertEquals(today.plusDays(5), limit?.blockedBy)
    }

    @Test
    fun returnLimitFallsBackToAvailableUntilWhenNoLaterBooking() {
        val limit = BookingAvailability.returnLimit(gear, bookings, today.plusDays(8))
        assertEquals(gear.availableUntil, limit?.maxDate)
        assertNull(limit?.blockedBy)
    }

    @Test
    fun conflictDetectionCatchesOverlappingRange() {
        assertTrue(BookingAvailability.hasConflict(bookings, 1, today.plusDays(4), today.plusDays(6)))
        assertFalse(BookingAvailability.hasConflict(bookings, 1, today.plusDays(1), today.plusDays(4)))
    }
}
