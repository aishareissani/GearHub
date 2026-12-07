package org.umn.gearhub.util

import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class GearSortOption(
    val label: String,
    val description: String
) {
    NEAREST("Terdekat", "Urutkan dari lokasi paling dekat denganmu"),
    CHEAPEST("Termurah", "Harga sewa per hari dari yang paling hemat"),
    MOST_EXPENSIVE("Termahal", "Harga sewa per hari dari yang paling tinggi"),
    HIGHEST_RATED("Rating tertinggi", "Ulasan terbaik dari penyewa sebelumnya")
}

enum class GearAvailabilityFilter(val label: String) {
    ANY("Semua tanggal"),
    TODAY("Hari ini"),
    THIS_WEEKEND("Akhir pekan"),
    NEXT_3_DAYS("3 hari ke depan"),
    CUSTOM("Pilih tanggal")
}

data class GearSearchCriteria(
    val query: String = "",
    val category: GearCategory? = null,
    val sortBy: GearSortOption = GearSortOption.NEAREST,
    val maxPricePerDay: Int? = null,
    val minRating: Double? = null,
    val availability: GearAvailabilityFilter = GearAvailabilityFilter.ANY,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null
) {
    val hasActiveAvailability: Boolean
        get() = when (availability) {
            GearAvailabilityFilter.ANY -> false
            GearAvailabilityFilter.CUSTOM -> customStartDate != null
            else -> true
        }

    val activeSheetFilterCount: Int
        get() = listOf(
            maxPricePerDay != null,
            minRating != null,
            hasActiveAvailability
        ).count { it }

    val hasAnyActiveFilter: Boolean
        get() = activeSheetFilterCount > 0 ||
            sortBy != GearSortOption.NEAREST ||
            category != null ||
            query.isNotBlank()

    fun clearSheetFilters(): GearSearchCriteria = copy(
        maxPricePerDay = null,
        minRating = null,
        availability = GearAvailabilityFilter.ANY,
        customStartDate = null,
        customEndDate = null
    )

    fun resetAll(): GearSearchCriteria = GearSearchCriteria()
}

data class GearSearchItem(
    val gear: Gear,
    val matchHint: String? = null
)

object GearSearchEngine {
    const val MIN_PRICE_SLIDER = 50_000
    const val PRICE_SLIDER_STEP = 25_000
    const val DEFAULT_MAX_PRICE_SLIDER = 500_000

    private val whitespaceRegex = Regex("\\s+")

    fun tokenizeQuery(query: String): List<String> =
        query.trim()
            .takeIf { it.isNotEmpty() }
            ?.split(whitespaceRegex)
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun matchesQuery(gear: Gear, query: String): Boolean {
        val tokens = tokenizeQuery(query)
        if (tokens.isEmpty()) return true
        return tokens.all { token -> matchesToken(gear, token) }
    }

    fun findMatchHint(gear: Gear, query: String): String? {
        val tokens = tokenizeQuery(query)
        if (tokens.isEmpty()) return null
        if (tokens.all { gear.name.contains(it, ignoreCase = true) }) return null

        val nonNameTokens = tokens.filterNot { gear.name.contains(it, ignoreCase = true) }
        if (nonNameTokens.isEmpty()) return null

        nonNameTokens.firstNotNullOfOrNull { token ->
            gear.specs.firstOrNull { it.contains(token, ignoreCase = true) }
        }?.let { return "Spek: $it" }

        nonNameTokens.firstNotNullOfOrNull { token ->
            gear.included.firstOrNull { it.contains(token, ignoreCase = true) }
        }?.let { return "Termasuk: $it" }

        if (nonNameTokens.any { gear.location.contains(it, ignoreCase = true) }) {
            return "Lokasi: ${gear.location}"
        }
        if (nonNameTokens.any { gear.ownerName.contains(it, ignoreCase = true) }) {
            return "Pemilik: ${gear.ownerName}"
        }
        if (nonNameTokens.any { gear.category.label.contains(it, ignoreCase = true) }) {
            return "Kategori: ${gear.category.label}"
        }
        nonNameTokens.firstNotNullOfOrNull { token ->
            gear.description.firstOrNull { it.contains(token, ignoreCase = true) }
        }?.let { return it }

        return null
    }

    fun dateRangeFor(
        criteria: GearSearchCriteria,
        today: LocalDate = LocalDate.now()
    ): Pair<LocalDate, LocalDate>? = when (criteria.availability) {
        GearAvailabilityFilter.ANY -> null
        GearAvailabilityFilter.TODAY -> today to today
        GearAvailabilityFilter.THIS_WEEKEND -> when (today.dayOfWeek) {
            DayOfWeek.SUNDAY -> today to today
            DayOfWeek.SATURDAY -> today to today.plusDays(1)
            else -> {
                val saturday = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
                saturday to saturday.plusDays(1)
            }
        }
        GearAvailabilityFilter.NEXT_3_DAYS -> today to today.plusDays(2)
        GearAvailabilityFilter.CUSTOM -> {
            val start = criteria.customStartDate ?: return null
            val rawEnd = criteria.customEndDate ?: start
            val end = if (rawEnd.isBefore(start)) start else rawEnd
            start to end
        }
    }

    fun isAvailableForRange(
        gear: Gear,
        bookings: List<Booking>,
        start: LocalDate,
        end: LocalDate,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (start.isBefore(today) || end.isBefore(start)) return false
        return BookingAvailability.isWithinOwnerSchedule(gear, start, end) &&
            !BookingAvailability.hasConflict(bookings, gear.id, start, end)
    }

    fun priceCeilingFor(gears: List<Gear>): Int {
        val highest = gears.maxOfOrNull { it.pricePerDay } ?: return DEFAULT_MAX_PRICE_SLIDER
        if (highest <= DEFAULT_MAX_PRICE_SLIDER) return DEFAULT_MAX_PRICE_SLIDER
        val step = 50_000
        return ((highest + step - 1) / step) * step
    }

    fun filterAndSort(
        gears: List<Gear>,
        bookings: List<Booking>,
        criteria: GearSearchCriteria,
        today: LocalDate = LocalDate.now(),
        distanceKmOf: (Gear) -> Double = { it.distanceKm }
    ): List<GearSearchItem> {
        val requiredRange = dateRangeFor(criteria, today)
        val filtered = gears.filter { gear ->
            (criteria.category == null || gear.category == criteria.category) &&
                (criteria.maxPricePerDay == null || gear.pricePerDay <= criteria.maxPricePerDay) &&
                (criteria.minRating == null || gear.rating >= criteria.minRating) &&
                matchesQuery(gear, criteria.query) &&
                (requiredRange == null || isAvailableForRange(
                    gear = gear,
                    bookings = bookings,
                    start = requiredRange.first,
                    end = requiredRange.second,
                    today = today
                ))
        }

        val comparator = when (criteria.sortBy) {
            GearSortOption.NEAREST -> compareBy<Gear>(distanceKmOf)
                .thenByDescending { it.rating }
                .thenBy { it.pricePerDay }
            GearSortOption.CHEAPEST -> compareBy<Gear> { it.pricePerDay }
                .thenBy(distanceKmOf)
            GearSortOption.MOST_EXPENSIVE -> compareByDescending<Gear> { it.pricePerDay }
                .thenBy(distanceKmOf)
            GearSortOption.HIGHEST_RATED -> compareByDescending<Gear> { it.rating }
                .thenByDescending { it.reviewCount }
                .thenBy(distanceKmOf)
        }

        return filtered
            .sortedWith(comparator)
            .map { gear ->
                GearSearchItem(
                    gear = gear,
                    matchHint = findMatchHint(gear, criteria.query)
                )
            }
    }

    private fun matchesToken(gear: Gear, token: String): Boolean =
        gear.name.contains(token, ignoreCase = true) ||
            gear.category.label.contains(token, ignoreCase = true) ||
            gear.ownerName.contains(token, ignoreCase = true) ||
            gear.location.contains(token, ignoreCase = true) ||
            gear.specs.any { it.contains(token, ignoreCase = true) } ||
            gear.included.any { it.contains(token, ignoreCase = true) } ||
            gear.description.any { it.contains(token, ignoreCase = true) }
}
