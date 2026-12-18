package org.umn.gearhub.util

import java.time.LocalDate

/**
 * Mirrors the server's confirm_rental_pickup date rule: picking up before the booked date moves the
 * rental start to today, unless another booking of the same gear already occupies those extra days.
 */
object PickupDatePolicy {
    fun effectivePickupDate(
        today: LocalDate,
        bookedPickup: LocalDate,
        otherBookings: List<ClosedRange<LocalDate>>
    ): LocalDate {
        if (!bookedPickup.isAfter(today)) return bookedPickup
        val blocked = otherBookings.any { it.start < bookedPickup && it.endInclusive >= today }
        return if (blocked) bookedPickup else today
    }
}
