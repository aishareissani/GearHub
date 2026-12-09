package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Test
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import java.time.LocalDate

class OwnerEarningsCalculatorTest {

    private fun rental(id: Int, status: RentalStatus, days: Long) = Rental(
        id = id,
        gearId = 1,
        pickupDate = LocalDate.of(2026, 12, 1),
        returnDate = LocalDate.of(2026, 12, 1).plusDays(days),
        statusOverride = status
    )

    @Test
    fun splitsReceivedAndUpcomingAndSkipsCancelled() {
        val rentals = listOf(
            rental(1, RentalStatus.SELESAI, days = 2),
            rental(2, RentalStatus.SELESAI, days = 1),
            rental(3, RentalStatus.BERLANGSUNG, days = 3),
            rental(4, RentalStatus.MENUNGGU, days = 1),
            rental(5, RentalStatus.DIBATALKAN, days = 5)
        )

        val earnings = OwnerEarningsCalculator.summarize(rentals) { 50_000 }

        assertEquals(OwnerEarnings(received = 150_000, upcoming = 200_000, completedCount = 2), earnings)
    }
}
