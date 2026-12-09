package org.umn.gearhub.data.model

import java.time.LocalDate

data class Gear(
    val id: Int,
    val ownerId: String? = null,
    val name: String,
    val category: GearCategory,
    val pricePerDay: Int,
    val rating: Double,
    val reviewCount: Int,
    val distanceKm: Double,
    val ownerName: String,
    val location: String,
    val description: List<String>,
    val specs: List<String>,
    val included: List<String>,
    val availableFrom: LocalDate,
    val availableUntil: LocalDate,
    val images: List<Any> = emptyList(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val clientId: String = "",
    val rawImages: List<String> = emptyList(),
    val syncState: SyncState = SyncState.SYNCED,
    val updatedAtMillis: Long = 0L
) {
    val imageRes: Any? get() = images.firstOrNull()
    val isPendingSync: Boolean get() = syncState != SyncState.SYNCED
}
