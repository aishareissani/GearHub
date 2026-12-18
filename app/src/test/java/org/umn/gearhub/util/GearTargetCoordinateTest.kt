package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.umn.gearhub.data.reference.ServiceAreas
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import java.time.LocalDate

class GearTargetCoordinateTest {

    private val today = LocalDate.of(2026, 12, 12)

    private fun gear(location: String, latitude: Double? = null, longitude: Double? = null) = Gear(
        id = 1,
        name = "Sony A7 IV",
        category = GearCategory.KAMERA,
        pricePerDay = 300_000,
        rating = 4.9,
        reviewCount = 3,
        distanceKm = 0.5,
        ownerName = "Raka Pratama",
        location = location,
        description = listOf("Kamera mirrorless"),
        specs = listOf("Sensor: Full-Frame"),
        included = listOf("Body"),
        availableFrom = today,
        availableUntil = today.plusDays(7),
        latitude = latitude,
        longitude = longitude
    )

    @Test
    fun `owner real coordinates are preferred over area centroid`() {
        val target = gearTargetCoordinate(gear("BSD City", latitude = -6.1234, longitude = 106.7001))

        assertEquals(Pair(-6.1234, 106.7001), target)
    }

    @Test
    fun `falls back to area centroid when coordinates are null`() {
        val target = gearTargetCoordinate(gear("BSD City"))

        assertEquals(ServiceAreas.coordinateOf("BSD City"), target)
    }

    @Test
    fun `falls back to area centroid when only one coordinate is set`() {
        assertEquals(
            ServiceAreas.coordinateOf("Medang"),
            gearTargetCoordinate(gear("Medang", latitude = -6.2)),
        )
        assertEquals(
            ServiceAreas.coordinateOf("Medang"),
            gearTargetCoordinate(gear("Medang", longitude = 106.6)),
        )
    }

    @Test
    fun `returns null when neither coordinates nor a known area exist`() {
        assertNull(gearTargetCoordinate(gear("Lokasi Tidak Dikenal")))
    }

    @Test
    fun `real coordinates still resolve when the area is unknown`() {
        val target = gearTargetCoordinate(gear("Lokasi Tidak Dikenal", latitude = -6.2, longitude = 106.6))

        assertEquals(Pair(-6.2, 106.6), target)
    }
}
