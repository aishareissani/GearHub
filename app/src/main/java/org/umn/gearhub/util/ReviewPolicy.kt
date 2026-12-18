package org.umn.gearhub.util

import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** Rules for post-rental reviews, mirrored server-side by `submit_review`. */
object ReviewPolicy {
    const val MAX_BODY_LENGTH = 500
    private const val BODY_REQUIRED_AT_OR_BELOW = 3

    /**
     * Only a server-confirmed SELESAI rental can be reviewed: the date-derived status of an
     * unconfirmed rental can read SELESAI while the server still has it waiting.
     */
    fun canReview(rental: Rental, alreadyReviewed: Boolean): Boolean =
        rental.statusOverride == RentalStatus.SELESAI &&
            !rental.isPendingSync &&
            rental.clientId.isNotBlank() &&
            !alreadyReviewed

    fun requiresBody(rating: Int): Boolean = rating <= BODY_REQUIRED_AT_OR_BELOW

    fun isSubmittable(rating: Int, body: String): Boolean {
        if (rating !in 1..5) return false
        if (body.trim().length > MAX_BODY_LENGTH) return false
        return !requiresBody(rating) || body.isNotBlank()
    }

    fun normalizeBody(body: String): String? = body.trim().ifEmpty { null }

    /** "Baru" for gears nobody has reviewed yet, instead of a misleading 0.0. */
    fun ratingLabel(rating: Double, reviewCount: Int): String =
        if (reviewCount <= 0) "Baru" else "$rating ($reviewCount)"

    /** Server timestamp to a local "d MMM yyyy" label; null when unparseable. */
    fun dateLabel(createdAt: String, zone: ZoneId = ZoneId.systemDefault()): String? = try {
        formatDate(OffsetDateTime.parse(createdAt).atZoneSameInstant(zone).toLocalDate())
    } catch (_: DateTimeParseException) {
        null
    }

    /** Maps a failed review call to copy the user can act on. */
    fun userMessage(error: Throwable): String {
        val message = error.message.orEmpty()
        val lower = message.lowercase()
        return when {
            PickupPinPolicy.isRpcNotDeployed(message) || isTableMissing(lower) ->
                "Fitur ulasan belum aktif di server. Coba lagi nanti."
            error is IllegalStateException && message.isNotBlank() -> message
            else -> "Gagal terhubung ke server. Periksa koneksi lalu coba lagi."
        }
    }

    private fun isTableMissing(lower: String): Boolean =
        "pgrst205" in lower || "could not find the table" in lower ||
            ("relation" in lower && "does not exist" in lower)
}
