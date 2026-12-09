package org.umn.gearhub.util

import org.umn.gearhub.data.model.OwnerReview
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import java.time.temporal.ChronoUnit

/**
 * Owner income from rentals of their gear:
 * - [received]: completed rentals whose return has been confirmed/resolved (or legacy pre-review returns);
 * - [upcoming]: active/waiting rentals plus returned rentals still awaiting owner confirmation or dispute resolution.
 */
data class OwnerEarnings(val received: Int, val upcoming: Int, val completedCount: Int)

object OwnerEarningsCalculator {
    fun rentalIncome(rental: Rental, pricePerDay: Int): Int {
        val days = ChronoUnit.DAYS.between(rental.pickupDate, rental.returnDate).toInt().coerceAtLeast(1)
        return pricePerDay * days
    }

    fun isSettledForOwner(rental: Rental): Boolean =
        rental.status == RentalStatus.SELESAI &&
            rental.ownerReview != OwnerReview.PENDING &&
            rental.ownerReview != OwnerReview.DISPUTED

    fun summarize(rentals: List<Rental>, pricePerDayOf: (Rental) -> Int): OwnerEarnings {
        val settled = rentals.filter(::isSettledForOwner)
        val pending = rentals.filter { rental ->
            rental.status == RentalStatus.MENUNGGU ||
                rental.status == RentalStatus.BERLANGSUNG ||
                (rental.status == RentalStatus.SELESAI && !isSettledForOwner(rental))
        }
        return OwnerEarnings(
            received = settled.sumOf { rentalIncome(it, pricePerDayOf(it)) },
            upcoming = pending.sumOf { rentalIncome(it, pricePerDayOf(it)) },
            completedCount = settled.size
        )
    }
}
