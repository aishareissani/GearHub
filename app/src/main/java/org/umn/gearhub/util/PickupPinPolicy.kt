package org.umn.gearhub.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/**
 * Pure validation & display rules for GearHub's bilateral 6-digit pickup PIN.
 * Seeded catalog gears (`ownerId == null`) have no human owner account and skip PIN verification;
 * all real user-owned gears require the owner's 6-digit code to prove physical handoff.
 */
object PickupPinPolicy {
    const val PIN_LENGTH = 6
    private const val QR_PREFIX = "gearhub:pickup:"

    fun requiresPickupPin(gearOwnerId: String?): Boolean = !gearOwnerId.isNullOrBlank()

    fun sanitizeInput(raw: String): String = raw.filter(Char::isDigit).take(PIN_LENGTH)

    fun buildQrPayload(rentalId: Int, pin: String): String = "$QR_PREFIX$rentalId:${sanitizeInput(pin)}"

    /** Returns the PIN carried by a pickup QR only when the prefix and rental id match; null otherwise. */
    fun parseQrPayload(raw: String?, expectedRentalId: Int): String? {
        val body = raw?.trim()?.takeIf { it.startsWith(QR_PREFIX) }?.removePrefix(QR_PREFIX) ?: return null
        val parts = body.split(':')
        if (parts.size != 2) return null
        if (parts[0].toIntOrNull() != expectedRentalId) return null
        return parts[1].takeIf(::isValidFormat)
    }

    fun isValidFormat(code: String): Boolean = code.length == PIN_LENGTH && code.all(Char::isDigit)

    fun formatForDisplay(code: String): String {
        val clean = sanitizeInput(code)
        return if (clean.length == PIN_LENGTH) "${clean.take(3)} ${clean.drop(3)}" else clean
    }

    /** True when Supabase reports a ledger/pickup PIN RPC is not yet installed (pre-migration fallback). */
    fun isRpcNotDeployed(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        val lower = errorMessage.lowercase()
        return lower.contains("pgrst202") ||
            lower.contains("could not find the function")
    }

    /**
     * Parses the raw `confirm_rental_pickup` response body: JSON `null` (or empty) means success,
     * a JSON string is the server's rejection message (wrong or rate-limited PIN).
     */
    fun parseRpcRejection(rawBody: String?): String? {
        if (rawBody.isNullOrBlank()) return null
        val element = runCatching { Json.parseToJsonElement(rawBody) }.getOrNull()
            ?: return rawBody.trim().takeUnless { it == "null" }
        val primitive = element as? JsonPrimitive ?: return null
        return primitive.content.takeIf { primitive.isString && it.isNotBlank() }
    }

    /** True when Supabase rejects the submitted 6-digit PIN during verification. */
    fun isWrongPinError(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        val lower = errorMessage.lowercase()
        return lower.contains("kode serah-terima salah") ||
            lower.contains("masukkan kode serah-terima 6 digit")
    }
}
