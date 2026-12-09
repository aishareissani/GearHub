package org.umn.gearhub.data.model

import java.time.LocalDate

enum class RentalStatus(val label: String) {
    BERLANGSUNG("Berlangsung"),
    MENUNGGU("Menunggu"),
    SELESAI("Selesai"),
    DIBATALKAN("Dibatalkan");

    companion object {
        fun fromStringOrNull(value: String?): RentalStatus? =
            entries.firstOrNull { it.name == value }
    }
}

/**
 * Lifecycle of the deposit. It is held from payment (a null status on an active rental) until the
 * return check settles it.
 */
enum class DepositStatus(val label: String) {
    REFUNDED("Deposit dikembalikan"),
    PARTIAL("Deposit dipotong sebagian"),
    DISPUTED("Sengketa deposit"),

    /** Written by builds before partial settlement existed: the whole deposit was kept. */
    FORFEITED("Deposit ditahan");

    companion object {
        fun fromStringOrNull(value: String?): DepositStatus? = entries.firstOrNull { it.name == value }
    }
}

/** Owner's decision on the renter's return report; null for rentals returned before owner review existed. */
enum class OwnerReview {
    PENDING,
    APPROVED,
    DISPUTED,
    RESOLVED;

    companion object {
        fun fromStringOrNull(value: String?): OwnerReview? = entries.firstOrNull { it.name == value }
    }
}

data class Rental(
    val id: Int,
    val gearId: Int,
    val pickupDate: LocalDate,
    val returnDate: LocalDate,
    val clientId: String = "",
    val paymentMethodId: Int = 1,
    val statusOverride: RentalStatus? = null,
    val syncState: SyncState = SyncState.SYNCED,
    val updatedAtMillis: Long = 0L,
    val depositStatus: DepositStatus? = null,
    val depositRefundAmount: Int? = null,
    val returnNotes: String? = null,
    /** Only set on rentals of the signed-in user's gear (owner view); filled server-side. */
    val renterName: String? = null,
    /** Server-owned review state for a returned rental; visible to both renter and owner. */
    val ownerReview: OwnerReview? = null,
    /** Condition photo URLs, only set in the owner view. */
    val pickupPhotos: List<String> = emptyList(),
    val returnPhotos: List<String> = emptyList(),
    /** Owner-only 6-digit bilateral handoff PIN fetched from rental_handoffs. */
    val pickupCode: String? = null,
    /** Renter-entered 6-digit PIN waiting to be verified when offline sync runs. */
    val pendingPickupCode: String? = null,
    /** Amount this device debited from Saldo at booking (deposit or full total); null when unknown. */
    val paidFromSaldo: Int? = null
) {
    val status: RentalStatus
        get() {
            if (statusOverride != null) return statusOverride
            val today = LocalDate.now()
            return when {
                today.isBefore(pickupDate) -> RentalStatus.MENUNGGU
                today.isAfter(returnDate) -> RentalStatus.SELESAI
                else -> RentalStatus.BERLANGSUNG
            }
        }

    val isPendingSync: Boolean get() = syncState != SyncState.SYNCED
}