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

class GearSearchFilterTest {

    // 2026-12-03 is a Thursday
    private val thursday = LocalDate.of(2026, 12, 3)

    private val sonyA7 = Gear(
        id = 1,
        name = "Sony A7 IV",
        category = GearCategory.KAMERA,
        pricePerDay = 300_000,
        rating = 4.9,
        reviewCount = 24,
        distanceKm = 3.2,
        ownerName = "Raka Pratama",
        location = "Gading Serpong",
        description = listOf("Kamera mirrorless full-frame untuk produksi video dan foto"),
        specs = listOf("Sensor: Full-Frame 33MP", "Video: 4K 60fps 10-bit", "Mount: E-Mount"),
        included = listOf("Body Kamera", "2x Baterai NP-FZ100", "Charger"),
        availableFrom = thursday,
        availableUntil = thursday.plusDays(14)
    )

    private val canonLens = Gear(
        id = 2,
        name = "Canon RF 24-70mm f/2.8L",
        category = GearCategory.LENSA,
        pricePerDay = 150_000,
        rating = 4.6,
        reviewCount = 12,
        distanceKm = 1.1,
        ownerName = "Nadia Putri",
        location = "BSD City",
        description = listOf("Lensa zoom serbaguna tajam di bukaan f/2.8"),
        specs = listOf("Mount: RF-Mount", "Aperture: f/2.8", "Stabilizer: IS 5-stop"),
        included = listOf("Lensa", "Lens Hood", "Pouch"),
        availableFrom = thursday,
        availableUntil = thursday.plusDays(14)
    )

    private val rodeMic = Gear(
        id = 3,
        name = "Rode Wireless Pro",
        category = GearCategory.AUDIO,
        pricePerDay = 90_000,
        rating = 4.2,
        reviewCount = 8,
        distanceKm = 2.0,
        ownerName = "Dimas Arya",
        location = "Karawaci",
        description = listOf("Mic wireless dual-channel dengan 32-bit float"),
        specs = listOf("Audio: 32-bit Float", "Range: 260m"),
        included = listOf("2x Transmitter", "1x Receiver", "2x Lav Mic", "Charging Case"),
        availableFrom = thursday,
        availableUntil = thursday.plusDays(10)
    )

    private val aputureLight = Gear(
        id = 4,
        name = "Aputure Amaran 200x",
        category = GearCategory.LIGHTING,
        pricePerDay = 150_000,
        rating = 4.6,
        reviewCount = 30,
        distanceKm = 5.4,
        ownerName = "Clara Wijaya",
        location = "Alam Sutera",
        description = listOf("LED bi-color terang untuk studio maupun lokasi"),
        specs = listOf("Output: 200W Bi-Color", "Mount: Bowens"),
        included = listOf("Lamp Head", "Softbox 60cm", "Light Stand"),
        availableFrom = thursday.plusDays(2), // Available starting Saturday
        availableUntil = thursday.plusDays(20)
    )

    private val allGears = listOf(sonyA7, canonLens, rodeMic, aputureLight)

    // Sony A7 IV is booked over the weekend (Sat Dec 5 - Sun Dec 6)
    // Rode Wireless Pro is booked today (Thu Dec 3)
    private val bookings = listOf(
        Booking(id = 10, gearId = 1, startDate = LocalDate.of(2026, 12, 5), endDate = LocalDate.of(2026, 12, 6)),
        Booking(id = 11, gearId = 3, startDate = thursday, endDate = thursday)
    )

    @Test
    fun multiFieldQueryMatchesSpecsIncludedLocationOwnerAndCrossFieldTokens() {
        assertTrue(GearSearchEngine.matchesQuery(sonyA7, "4k 60fps"))
        assertTrue(GearSearchEngine.matchesQuery(rodeMic, "lav mic"))
        assertTrue(GearSearchEngine.matchesQuery(canonLens, "bsd"))
        assertTrue(GearSearchEngine.matchesQuery(aputureLight, "clara bowens"))
        assertTrue(GearSearchEngine.matchesQuery(sonyA7, "sony baterai"))
        assertFalse(GearSearchEngine.matchesQuery(sonyA7, "sony bowens"))
    }

    @Test
    fun matchHintIsNullWhenNameAlreadyMatchesAndPopulatedForSpecOrIncludedMatches() {
        assertNull(GearSearchEngine.findMatchHint(sonyA7, "Sony A7"))
        assertEquals("Spek: Video: 4K 60fps 10-bit", GearSearchEngine.findMatchHint(sonyA7, "4k"))
        assertEquals("Termasuk: Softbox 60cm", GearSearchEngine.findMatchHint(aputureLight, "softbox"))
        assertEquals("Lokasi: BSD City", GearSearchEngine.findMatchHint(canonLens, "bsd"))
        assertEquals("Pemilik: Dimas Arya", GearSearchEngine.findMatchHint(rodeMic, "dimas"))
    }

    @Test
    fun sortModesOrderDeterministicallyWithTieBreakers() {
        val nearest = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = emptyList(),
            criteria = GearSearchCriteria(sortBy = GearSortOption.NEAREST),
            today = thursday
        ).map { it.gear.id }
        assertEquals(listOf(2, 3, 1, 4), nearest)

        val cheapest = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = emptyList(),
            criteria = GearSearchCriteria(sortBy = GearSortOption.CHEAPEST),
            today = thursday
        ).map { it.gear.id }
        // rode (90k), canon (150k, 1.1km), aputure (150k, 5.4km), sony (300k)
        assertEquals(listOf(3, 2, 4, 1), cheapest)

        val expensive = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = emptyList(),
            criteria = GearSearchCriteria(sortBy = GearSortOption.MOST_EXPENSIVE),
            today = thursday
        ).map { it.gear.id }
        assertEquals(listOf(1, 2, 4, 3), expensive)

        val highestRated = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = emptyList(),
            criteria = GearSearchCriteria(sortBy = GearSortOption.HIGHEST_RATED),
            today = thursday
        ).map { it.gear.id }
        // sony (4.9), aputure (4.6, 30 reviews), canon (4.6, 12 reviews), rode (4.2)
        assertEquals(listOf(1, 4, 2, 3), highestRated)
    }

    @Test
    fun priceAndRatingFiltersApplyInclusiveBounds() {
        val filtered = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = emptyList(),
            criteria = GearSearchCriteria(maxPricePerDay = 150_000, minRating = 4.6),
            today = thursday
        ).map { it.gear.id }
        assertEquals(listOf(2, 4), filtered)
    }

    @Test
    fun availabilityFilterRespectsBookingsAndOwnerSchedule() {
        // Today (Thu Dec 3): rodeMic is booked, aputureLight starts Sat Dec 5
        val todayIds = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = bookings,
            criteria = GearSearchCriteria(availability = GearAvailabilityFilter.TODAY),
            today = thursday
        ).map { it.gear.id }
        assertEquals(listOf(2, 1), todayIds)

        // This weekend (Sat Dec 5 - Sun Dec 6): sonyA7 is booked; canon, rode, aputure are free
        val weekendIds = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = bookings,
            criteria = GearSearchCriteria(availability = GearAvailabilityFilter.THIS_WEEKEND),
            today = thursday
        ).map { it.gear.id }
        assertEquals(listOf(2, 3, 4), weekendIds)

        // Next 3 days (Thu Dec 3 - Sat Dec 5): sonyA7 conflicts Sat, rodeMic conflicts Thu, aputure starts Sat
        val next3Ids = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = bookings,
            criteria = GearSearchCriteria(availability = GearAvailabilityFilter.NEXT_3_DAYS),
            today = thursday
        ).map { it.gear.id }
        assertEquals(listOf(2), next3Ids)
    }

    @Test
    fun weekendDateRangeHandlesSaturdayAndSundayCorrectly() {
        val saturday = LocalDate.of(2026, 12, 5)
        val sunday = LocalDate.of(2026, 12, 6)
        val criteria = GearSearchCriteria(availability = GearAvailabilityFilter.THIS_WEEKEND)

        assertEquals(saturday to sunday, GearSearchEngine.dateRangeFor(criteria, thursday))
        assertEquals(saturday to sunday, GearSearchEngine.dateRangeFor(criteria, saturday))
        assertEquals(sunday to sunday, GearSearchEngine.dateRangeFor(criteria, sunday))
    }

    @Test
    fun customDateRangeFiltersConflictsAndSingleDaySelection() {
        val criteria = GearSearchCriteria(
            availability = GearAvailabilityFilter.CUSTOM,
            customStartDate = LocalDate.of(2026, 12, 5),
            customEndDate = null
        )
        val ids = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = bookings,
            criteria = criteria,
            today = thursday
        ).map { it.gear.id }
        // Sony A7 is booked on Dec 5; the other 3 are available
        assertEquals(listOf(2, 3, 4), ids)
    }

    @Test
    fun criteriaCountsAndResetsAccurately() {
        val criteria = GearSearchCriteria(
            query = "4k",
            category = GearCategory.KAMERA,
            sortBy = GearSortOption.CHEAPEST,
            maxPricePerDay = 250_000,
            minRating = 4.5,
            availability = GearAvailabilityFilter.THIS_WEEKEND
        )
        assertEquals(3, criteria.activeSheetFilterCount)
        assertTrue(criteria.hasAnyActiveFilter)

        val clearedSheet = criteria.clearSheetFilters()
        assertEquals(0, clearedSheet.activeSheetFilterCount)
        assertEquals("4k", clearedSheet.query)
        assertEquals(GearCategory.KAMERA, clearedSheet.category)
        assertEquals(GearSortOption.CHEAPEST, clearedSheet.sortBy)

        val reset = criteria.resetAll()
        assertFalse(reset.hasAnyActiveFilter)
        assertEquals(0, reset.activeSheetFilterCount)
    }

    @Test
    fun priceCeilingRoundsUpToNearestFiftyThousandWithDefaultFloor() {
        assertEquals(500_000, GearSearchEngine.priceCeilingFor(allGears))
        assertEquals(500_000, GearSearchEngine.priceCeilingFor(emptyList()))
        val pricey = sonyA7.copy(pricePerDay = 720_000)
        assertEquals(750_000, GearSearchEngine.priceCeilingFor(listOf(pricey)))
    }

    @Test
    fun multiTokenMatchHintPrefersSpecsOverCategoryAndDescription() {
        assertEquals(
            "Spek: Mount: Bowens",
            GearSearchEngine.findMatchHint(aputureLight, "lighting bowens")
        )
        assertEquals(
            "Spek: Video: 4K 60fps 10-bit",
            GearSearchEngine.findMatchHint(sonyA7, "kamera 4k")
        )
        assertEquals(
            "Kategori: Lighting",
            GearSearchEngine.findMatchHint(aputureLight, "lighting")
        )
    }

    @Test
    fun pastAndInvertedDatesAreRejectedOrClamped() {
        assertFalse(
            GearSearchEngine.isAvailableForRange(
                gear = sonyA7,
                bookings = emptyList(),
                start = thursday.minusDays(1),
                end = thursday,
                today = thursday
            )
        )
        assertFalse(
            GearSearchEngine.isAvailableForRange(
                gear = sonyA7,
                bookings = emptyList(),
                start = thursday.plusDays(3),
                end = thursday.plusDays(1),
                today = thursday
            )
        )

        val inverted = GearSearchCriteria(
            availability = GearAvailabilityFilter.CUSTOM,
            customStartDate = thursday.plusDays(4),
            customEndDate = thursday.plusDays(2)
        )
        assertEquals(
            thursday.plusDays(4) to thursday.plusDays(4),
            GearSearchEngine.dateRangeFor(inverted, thursday)
        )
    }

    @Test
    fun customDistanceProviderOverridesStaticDistanceInNearestSort() {
        val customDistances = mapOf(1 to 0.5, 2 to 9.0, 3 to 4.0, 4 to 1.0)
        val sortedIds = GearSearchEngine.filterAndSort(
            gears = allGears,
            bookings = emptyList(),
            criteria = GearSearchCriteria(sortBy = GearSortOption.NEAREST),
            today = thursday,
            distanceKmOf = { customDistances.getValue(it.id) }
        ).map { it.gear.id }
        assertEquals(listOf(1, 4, 3, 2), sortedIds)
    }
}
