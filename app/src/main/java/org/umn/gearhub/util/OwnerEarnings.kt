package org.umn.gearhub.util

import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import java.time.temporal.ChronoUnit

/** Owner income from rentals of their gear: [received] from returned rentals, [upcoming] from ones still running or waiting. */
data class OwnerEarnings(val received: Int, val upcoming: Int, val completedCount: Int)

object OwnerEarningsCalculator {
    fun rentalIncome(rental: Rental, pricePerDay: Int): Int {
        val days = ChronoUnit.DAYS.between(rental.pickupDate, rental.returnDate).toInt().coerceAtLeast(1)
        return pricePerDay * days
    }

    fun summarize(rentals: List<Rental>, pricePerDayOf: (Rental) -> Int): OwnerEarnings {
        val completed = rentals.filter { it.status == RentalStatus.SELESAI }
        val running = rentals.filter { it.status == RentalStatus.MENUNGGU || it.status == RentalStatus.BERLANGSUNG }
        return OwnerEarnings(
            received = completed.sumOf { rentalIncome(it, pricePerDayOf(it)) },
            upcoming = running.sumOf { rentalIncome(it, pricePerDayOf(it)) },
            completedCount = completed.size
        )
    }
}
