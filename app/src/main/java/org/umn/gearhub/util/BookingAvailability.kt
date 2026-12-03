package org.umn.gearhub.util

import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import java.time.LocalDate

data class ReturnLimit(
    val maxDate: LocalDate,
    val blockedBy: LocalDate?
)

/**
 * Pure date-availability calculations driven by Room-backed [Gear] and [Booking] snapshots.
 */
object BookingAvailability {
    fun isBooked(bookings: List<Booking>, gearId: Int, date: LocalDate): Boolean =
        bookings.any {
            it.gearId == gearId && !date.isBefore(it.startDate) && !date.isAfter(it.endDate)
        }

    fun isWithinOwnerSchedule(gear: Gear?, start: LocalDate, end: LocalDate): Boolean {
        if (gear == null) return false
        return !start.isBefore(gear.availableFrom) && !end.isAfter(gear.availableUntil)
    }

    fun isDateAvailable(
        gear: Gear?,
        bookings: List<Booking>,
        date: LocalDate,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (gear == null) return false
        return !date.isBefore(today) &&
            isWithinOwnerSchedule(gear, date, date) &&
            !isBooked(bookings, gear.id, date)
    }

    fun isPickupSelectable(
        gear: Gear?,
        bookings: List<Booking>,
        date: LocalDate,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (gear == null) return false
        val next = date.plusDays(1)
        return isDateAvailable(gear, bookings, date, today) &&
            !next.isAfter(gear.availableUntil) &&
            !isBooked(bookings, gear.id, next)
    }

    fun returnLimit(gear: Gear?, bookings: List<Booking>, pickup: LocalDate): ReturnLimit? {
        if (gear == null) return null
        val nextStart = bookings
            .filter { it.gearId == gear.id && it.startDate.isAfter(pickup) }
            .minOfOrNull { it.startDate }
        val beforeNext = nextStart?.minusDays(1)
        return if (beforeNext != null && beforeNext.isBefore(gear.availableUntil)) {
            ReturnLimit(maxDate = beforeNext, blockedBy = nextStart)
        } else {
            ReturnLimit(maxDate = gear.availableUntil, blockedBy = null)
        }
    }

    fun isReturnSelectable(
        gear: Gear?,
        bookings: List<Booking>,
        pickup: LocalDate,
        date: LocalDate
    ): Boolean {
        val limit = returnLimit(gear, bookings, pickup) ?: return false
        return date.isAfter(pickup) && !date.isAfter(limit.maxDate)
    }

    fun hasConflict(bookings: List<Booking>, gearId: Int, pickup: LocalDate, returnDate: LocalDate): Boolean =
        bookings.any {
            it.gearId == gearId && !it.startDate.isAfter(returnDate) && !it.endDate.isBefore(pickup)
        }
}
