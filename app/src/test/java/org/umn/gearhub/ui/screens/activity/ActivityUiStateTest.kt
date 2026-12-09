package org.umn.gearhub.ui.screens.activity

import org.junit.Assert.assertEquals
import org.junit.Test
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.util.PriceCalculator
import java.time.LocalDate

class ActivityUiStateTest {

    private val gear = Gear(
        id = 7,
        name = "Sony A7 III",
        category = GearCategory.KAMERA,
        pricePerDay = 100_000,
        rating = 0.0,
        reviewCount = 0,
        distanceKm = 0.0,
        ownerName = "Jane Doe",
        location = "Tangerang",
        description = emptyList(),
        specs = emptyList(),
        included = emptyList(),
        availableFrom = LocalDate.of(2026, 12, 1),
        availableUntil = LocalDate.of(2026, 12, 31)
    )
    private val rental = Rental(
        id = 1,
        gearId = 7,
        pickupDate = LocalDate.of(2026, 12, 10),
        returnDate = LocalDate.of(2026, 12, 13)
    )
    private val state = ActivityUiState(gearsById = mapOf(7 to gear))

    @Test
    fun ownerEarningIsRentalPriceOnly() {
        assertEquals(300_000, state.ownerEarningFor(rental))
    }

    @Test
    fun renterTotalAddsServiceFeeAndDeposit() {
        assertEquals(
            300_000 + PriceCalculator.SERVICE_FEE + PriceCalculator.DEPOSIT,
            state.totalFor(rental)
        )
    }
}
