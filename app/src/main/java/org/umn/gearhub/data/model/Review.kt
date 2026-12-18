package org.umn.gearhub.data.model

/** Who a review is about: the renter rates the gear, the gear owner rates the renter. */
enum class ReviewTarget {
    GEAR,
    RENTER;

    companion object {
        fun fromString(value: String?): ReviewTarget =
            if (value.equals("renter", ignoreCase = true)) RENTER else GEAR
    }
}

data class Review(
    val id: Long,
    val rentalClientId: String,
    val gearId: Int,
    val authorName: String?,
    val target: ReviewTarget,
    val rating: Int,
    val body: String?,
    val createdAt: String
)
