package org.umn.gearhub.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.model.OwnerReview
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.util.resolveGearImageSource
import java.time.LocalDate

class StringListConverters {
    @TypeConverter
    fun fromList(list: List<String>): String = Json.encodeToString(list)

    @TypeConverter
    fun toList(raw: String): List<String> =
        if (raw.isBlank()) emptyList()
        else runCatching { Json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}

@Entity(
    tableName = "gears",
    indices = [
        Index(value = ["localId"]),
        Index(value = ["serverId"]),
        Index(value = ["syncState"])
    ]
)
data class GearEntity(
    @PrimaryKey val clientId: String,
    val localId: Int,
    val serverId: Int?,
    val ownerId: String?,
    val name: String,
    val category: String,
    val pricePerDay: Int,
    val rating: Double,
    val reviewCount: Int,
    val distanceKm: Double,
    val ownerName: String,
    val location: String,
    val description: List<String>,
    val specs: List<String>,
    val included: List<String>,
    val availableFrom: String,
    val availableUntil: String,
    val images: List<String>,
    val updatedAtMillis: Long,
    val syncState: String,
    val deleted: Boolean,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val stableId: Int get() = serverId ?: localId

    fun toGear(): Gear = Gear(
        id = stableId,
        ownerId = ownerId,
        name = name,
        category = runCatching { GearCategory.valueOf(category) }.getOrDefault(GearCategory.KAMERA),
        pricePerDay = pricePerDay,
        rating = rating,
        reviewCount = reviewCount,
        distanceKm = distanceKm,
        ownerName = ownerName,
        location = location,
        description = description,
        specs = specs,
        included = included,
        availableFrom = LocalDate.parse(availableFrom),
        availableUntil = LocalDate.parse(availableUntil),
        images = images.mapNotNull(::resolveGearImageSource),
        clientId = clientId,
        rawImages = images,
        syncState = SyncState.fromString(syncState),
        updatedAtMillis = updatedAtMillis,
        latitude = latitude,
        longitude = longitude
    )
}

@Entity(
    tableName = "rentals",
    indices = [
        Index(value = ["localId"]),
        Index(value = ["serverId"]),
        Index(value = ["syncState"])
    ]
)
data class RentalEntity(
    @PrimaryKey val clientId: String,
    val localId: Int,
    val serverId: Int?,
    val userId: String?,
    val gearId: Int,
    val gearClientId: String?,
    val pickupDate: String,
    val returnDate: String,
    val paymentMethodId: Int,
    val paidAmount: Int? = null,
    val statusOverride: String?,
    val depositStatus: String? = null,
    val depositRefundAmount: Int? = null,
    val returnNotes: String? = null,
    val ownerReview: String? = null,
    val pendingPickupPhotos: List<String> = emptyList(),
    val pendingReturnPhotos: List<String> = emptyList(),
    val pendingPickupCode: String? = null,
    val updatedAtMillis: Long,
    val syncState: String,
    val deleted: Boolean
) {
    val stableId: Int get() = serverId ?: localId

    fun toRental(): Rental = Rental(
        id = stableId,
        gearId = gearId,
        pickupDate = LocalDate.parse(pickupDate),
        returnDate = LocalDate.parse(returnDate),
        clientId = clientId,
        paymentMethodId = paymentMethodId,
        statusOverride = RentalStatus.fromStringOrNull(statusOverride),
        syncState = SyncState.fromString(syncState),
        updatedAtMillis = updatedAtMillis,
        depositStatus = DepositStatus.fromStringOrNull(depositStatus),
        depositRefundAmount = depositRefundAmount,
        returnNotes = returnNotes,
        ownerReview = OwnerReview.fromStringOrNull(ownerReview),
        pendingPickupCode = pendingPickupCode,
        paidFromSaldo = paidAmount
    )
}

@Entity(
    tableName = "bookings",
    indices = [
        Index(value = ["gearId"]),
        Index(value = ["sourceRentalClientId"])
    ]
)
data class BookingEntity(
    @PrimaryKey val id: String,
    val serverId: Int?,
    val gearId: Int,
    val startDate: String,
    val endDate: String,
    val sourceRentalClientId: String?
) {
    fun toBooking(): Booking = Booking(
        id = serverId ?: id.hashCode(),
        gearId = gearId,
        startDate = LocalDate.parse(startDate),
        endDate = LocalDate.parse(endDate)
    )
}
/**
 * Read-only cache of rentals other users made on the signed-in owner's gear. The server owns these
 * rows, so the cache is replaced wholesale on every successful fetch and never pushed back.
 */
@Entity(
    tableName = "incoming_rentals",
    indices = [Index(value = ["ownerId"])]
)
data class IncomingRentalEntity(
    @PrimaryKey val clientId: String,
    val ownerId: String,
    val id: Int,
    val gearId: Int,
    val pickupDate: String,
    val returnDate: String,
    val paymentMethodId: Int,
    val status: String?,
    val updatedAtMillis: Long,
    val depositStatus: String?,
    val depositRefundAmount: Int?,
    val returnNotes: String?,
    val renterName: String?,
    val ownerReview: String?,
    val pickupPhotos: List<String>,
    val returnPhotos: List<String>,
    val pickupCode: String?
) {
    fun toRental(): Rental = Rental(
        id = id,
        gearId = gearId,
        pickupDate = LocalDate.parse(pickupDate),
        returnDate = LocalDate.parse(returnDate),
        clientId = clientId,
        paymentMethodId = paymentMethodId,
        statusOverride = RentalStatus.fromStringOrNull(status),
        syncState = SyncState.SYNCED,
        updatedAtMillis = updatedAtMillis,
        depositStatus = DepositStatus.fromStringOrNull(depositStatus),
        depositRefundAmount = depositRefundAmount,
        returnNotes = returnNotes,
        renterName = renterName,
        ownerReview = OwnerReview.fromStringOrNull(ownerReview),
        pickupPhotos = pickupPhotos,
        returnPhotos = returnPhotos,
        pickupCode = pickupCode
    )

    companion object {
        fun from(ownerId: String, rental: Rental) = IncomingRentalEntity(
            clientId = rental.clientId,
            ownerId = ownerId,
            id = rental.id,
            gearId = rental.gearId,
            pickupDate = rental.pickupDate.toString(),
            returnDate = rental.returnDate.toString(),
            paymentMethodId = rental.paymentMethodId,
            status = rental.statusOverride?.name,
            updatedAtMillis = rental.updatedAtMillis,
            depositStatus = rental.depositStatus?.name,
            depositRefundAmount = rental.depositRefundAmount,
            returnNotes = rental.returnNotes,
            renterName = rental.renterName,
            ownerReview = rental.ownerReview?.name,
            pickupPhotos = rental.pickupPhotos,
            returnPhotos = rental.returnPhotos,
            pickupCode = rental.pickupCode
        )
    }
}
