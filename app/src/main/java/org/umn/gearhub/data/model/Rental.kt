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

data class Rental(
    val id: Int,
    val gearId: Int,
    val pickupDate: LocalDate,
    val returnDate: LocalDate,
    val clientId: String = "",
    val paymentMethodId: Int = 1,
    val statusOverride: RentalStatus? = null,
    val syncState: SyncState = SyncState.SYNCED,
    val updatedAtMillis: Long = 0L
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
