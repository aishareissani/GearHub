package org.umn.gearhub.data.remote

import org.umn.gearhub.util.PriceCalculator
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.umn.gearhub.data.local.BookingEntity
import org.umn.gearhub.data.local.GearEntity
import org.umn.gearhub.data.local.RentalEntity
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.model.LedgerEntryType
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.Review
import org.umn.gearhub.data.model.ReviewTarget
import org.umn.gearhub.data.model.SyncState
import org.umn.gearhub.data.model.WalletLedgerEntry
import org.umn.gearhub.data.sync.SyncConflictResolver
import org.umn.gearhub.util.resolveGearImageSource
import java.time.LocalDate

@Serializable
data class GearRow(
    val id: Int? = null,
    @SerialName("client_id") val clientId: String? = null,
    @SerialName("owner_id") val ownerId: String? = null,
    val name: String,
    val category: String,
    @SerialName("price_per_day") val pricePerDay: Int,
    val rating: Double,
    @SerialName("review_count") val reviewCount: Int,
    @SerialName("distance_km") val distanceKm: Double,
    @SerialName("owner_name") val ownerName: String,
    val location: String,
    val description: List<String>,
    val specs: List<String>,
    val included: List<String>,
    @SerialName("available_from") val availableFrom: String,
    @SerialName("available_until") val availableUntil: String,
    val images: List<String>,
    @SerialName("updated_at") val updatedAt: String? = null,
    val deleted: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    fun resolvedClientId(): String {
        if (!clientId.isNullOrBlank()) return clientId
        val serverId = requireNotNull(id) { "gears row without id or client_id" }
        return SyncConflictResolver.fallbackClientId("gear", serverId)
    }

    fun toGear(): Gear = Gear(
        id = requireNotNull(id) { "gears row without id" },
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
        clientId = resolvedClientId(),
        rawImages = images,
        syncState = SyncState.SYNCED,
        updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(updatedAt),
        latitude = latitude,
        longitude = longitude
    )

    fun toEntity(existingLocalId: Int? = null): GearEntity {
        val serverId = requireNotNull(id) { "gears row without id" }
        return GearEntity(
            clientId = resolvedClientId(),
            localId = existingLocalId ?: serverId,
            serverId = serverId,
            ownerId = ownerId,
            name = name,
            category = category,
            pricePerDay = pricePerDay,
            rating = rating,
            reviewCount = reviewCount,
            distanceKm = distanceKm,
            ownerName = ownerName,
            location = location,
            description = description,
            specs = specs,
            included = included,
            availableFrom = availableFrom,
            availableUntil = availableUntil,
            images = images,
            updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(updatedAt),
            syncState = SyncState.SYNCED.name,
            deleted = deleted,
            latitude = latitude,
            longitude = longitude
        )
    }

    companion object {
        fun fromEntity(entity: GearEntity, resolvedImages: List<String>, ownerId: String?): GearRow = GearRow(
            id = null,
            clientId = entity.clientId,
            ownerId = entity.ownerId ?: ownerId,
            name = entity.name,
            category = entity.category,
            pricePerDay = entity.pricePerDay,
            rating = entity.rating,
            reviewCount = entity.reviewCount,
            distanceKm = entity.distanceKm,
            ownerName = entity.ownerName,
            location = entity.location,
            description = entity.description,
            specs = entity.specs,
            included = entity.included,
            availableFrom = entity.availableFrom,
            availableUntil = entity.availableUntil,
            images = resolvedImages,
            updatedAt = SyncConflictResolver.formatIsoInstant(entity.updatedAtMillis),
            deleted = entity.deleted,
            latitude = entity.latitude,
            longitude = entity.longitude
        )
    }
}

@Serializable
data class BookingRow(
    val id: Int,
    @SerialName("gear_id") val gearId: Int,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String
) {
    fun toBooking() = Booking(id, gearId, LocalDate.parse(startDate), LocalDate.parse(endDate))

    fun toEntity() = BookingEntity(
        id = "server-$id",
        serverId = id,
        gearId = gearId,
        startDate = startDate,
        endDate = endDate,
        sourceRentalClientId = null
    )
}

@Serializable
data class OwnerViewRow(
    @SerialName("renter_name") val renterName: String? = null,
    @SerialName("owner_review") val ownerReview: String? = null,
    @SerialName("deposit_refund_amount") val depositRefundAmount: Int? = null,
    @SerialName("pickup_photos") val pickupPhotos: List<String> = emptyList(),
    @SerialName("return_photos") val returnPhotos: List<String> = emptyList(),
    /** Server-owned: true when the deposit was debited from Saldo (set by 20261211000003). */
    @SerialName("deposit_from_saldo") val depositFromSaldo: Boolean? = null
) {
    /** Saldo amount known to fund this rental's deposit when the local device has no record of it. */
    fun saldoDepositOrNull(): Int? = if (depositFromSaldo == true) PriceCalculator.DEPOSIT else null
}

@Serializable
data class RentalHandoffRow(
    @SerialName("rental_client_id") val rentalClientId: String,
    @SerialName("pickup_code") val pickupCode: String,
    @SerialName("verified_at") val verifiedAt: String? = null
)

@Serializable
data class LedgerEntryRow(
    val id: Long,
    @SerialName("entry_type") val entryType: String,
    val amount: Int,
    val note: String? = null,
    @SerialName("created_at") val createdAt: String
) {
    fun toModel(): WalletLedgerEntry = WalletLedgerEntry(
        id = id,
        entryType = LedgerEntryType.fromString(entryType),
        amount = amount,
        note = note,
        createdAt = createdAt
    )
}

@Serializable
data class ReviewRow(
    val id: Long,
    @SerialName("rental_client_id") val rentalClientId: String,
    @SerialName("gear_id") val gearId: Int,
    @SerialName("author_name") val authorName: String? = null,
    val target: String,
    val rating: Int,
    val body: String? = null,
    @SerialName("created_at") val createdAt: String
) {
    fun toModel(): Review = Review(
        id = id,
        rentalClientId = rentalClientId,
        gearId = gearId,
        authorName = authorName,
        target = ReviewTarget.fromString(target),
        rating = rating,
        body = body,
        createdAt = createdAt
    )
}

@Serializable
data class ReviewedRentalRow(
    @SerialName("rental_client_id") val rentalClientId: String
)

@Serializable
data class RentalRow(
    val id: Int? = null,
    @SerialName("client_id") val clientId: String? = null,
    @SerialName("gear_id") val gearId: Int,
    @SerialName("pickup_date") val pickupDate: String,
    @SerialName("return_date") val returnDate: String,
    @SerialName("payment_method_id") val paymentMethodId: Int,
    @SerialName("user_id") val userId: String? = null,
    val status: String? = null,
    @SerialName("deposit_status") val depositStatus: String? = null,
    @SerialName("return_notes") val returnNotes: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val deleted: Boolean = false
) {
    fun resolvedClientId(): String {
        if (!clientId.isNullOrBlank()) return clientId
        val serverId = requireNotNull(id) { "rentals row without id or client_id" }
        return SyncConflictResolver.fallbackClientId("rental", serverId)
    }

    fun toRental() = Rental(
        id = requireNotNull(id) { "rentals row without id" },
        gearId = gearId,
        pickupDate = LocalDate.parse(pickupDate),
        returnDate = LocalDate.parse(returnDate),
        clientId = resolvedClientId(),
        paymentMethodId = paymentMethodId,
        statusOverride = RentalStatus.fromStringOrNull(status),
        syncState = SyncState.SYNCED,
        updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(updatedAt)
    )

    fun toEntity(
        existingLocalId: Int? = null,
        gearClientId: String? = null,
        ownerReview: String? = null,
        depositRefundAmount: Int? = null,
        paidAmount: Int? = null,
        pendingPickupPhotos: List<String> = emptyList(),
        pendingReturnPhotos: List<String> = emptyList(),
        pendingPickupCode: String? = null,
        syncState: SyncState = SyncState.SYNCED
    ): RentalEntity {
        val serverId = requireNotNull(id) { "rentals row without id" }
        return RentalEntity(
            clientId = resolvedClientId(),
            localId = existingLocalId ?: serverId,
            serverId = serverId,
            userId = userId,
            gearId = gearId,
            gearClientId = gearClientId,
            pickupDate = pickupDate,
            returnDate = returnDate,
            paymentMethodId = paymentMethodId,
            paidAmount = paidAmount,
            statusOverride = status,
            depositStatus = depositStatus,
            depositRefundAmount = depositRefundAmount,
            returnNotes = returnNotes,
            ownerReview = ownerReview,
            pendingPickupPhotos = pendingPickupPhotos,
            pendingReturnPhotos = pendingReturnPhotos,
            pendingPickupCode = pendingPickupCode,
            updatedAtMillis = SyncConflictResolver.parseIsoInstantMillis(updatedAt),
            syncState = syncState.name,
            deleted = deleted
        )
    }

    companion object {
        fun fromEntity(entity: RentalEntity, gearServerId: Int, userId: String?): RentalRow = RentalRow(
            id = null,
            clientId = entity.clientId,
            gearId = gearServerId,
            pickupDate = entity.pickupDate,
            returnDate = entity.returnDate,
            paymentMethodId = entity.paymentMethodId,
            userId = entity.userId ?: userId,
            status = entity.statusOverride,
            depositStatus = entity.depositStatus,
            returnNotes = entity.returnNotes,
            updatedAt = SyncConflictResolver.formatIsoInstant(entity.updatedAtMillis),
            deleted = entity.deleted
        )
    }
}
