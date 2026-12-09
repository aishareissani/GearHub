package org.umn.gearhub.util

/**
 * Pure validation & display rules for GearHub's bilateral 6-digit pickup PIN.
 * Seeded catalog gears (`ownerId == null`) have no human owner account and skip PIN verification;
 * all real user-owned gears require the owner's 6-digit code to prove physical handoff.
 */
object PickupPinPolicy {
    const val PIN_LENGTH = 6

    fun requiresPickupPin(gearOwnerId: String?): Boolean = !gearOwnerId.isNullOrBlank()

    fun sanitizeInput(raw: String): String = raw.filter(Char::isDigit).take(PIN_LENGTH)

    fun isValidFormat(code: String): Boolean = code.length == PIN_LENGTH && code.all(Char::isDigit)

    fun formatForDisplay(code: String): String {
        val clean = sanitizeInput(code)
        return if (clean.length == PIN_LENGTH) "${clean.take(3)} ${clean.drop(3)}" else clean
    }

    /** True when Supabase reports the pickup PIN RPC is not yet installed (pre-migration fallback). */
    fun isRpcNotDeployed(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        val lower = errorMessage.lowercase()
        return lower.contains("pgrst202") ||
            (lower.contains("confirm_rental_pickup") && lower.contains("could not find"))
    }

    /** True when Supabase rejects the submitted 6-digit PIN during verification. */
    fun isWrongPinError(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        val lower = errorMessage.lowercase()
        return lower.contains("kode serah-terima salah") ||
            lower.contains("masukkan kode serah-terima 6 digit")
    }
}
