package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.data.model.LedgerEntryType

class PickupPinPolicyTest {

    @Test
    fun requiresPickupPin_onlyForUserOwnedGears() {
        assertFalse(PickupPinPolicy.requiresPickupPin(null))
        assertFalse(PickupPinPolicy.requiresPickupPin(""))
        assertFalse(PickupPinPolicy.requiresPickupPin("   "))
        assertTrue(PickupPinPolicy.requiresPickupPin("11111111-2222-3333-4444-555555555555"))
    }

    @Test
    fun sanitizeAndValidate_acceptsExactlySixDigits() {
        assertEquals("482915", PickupPinPolicy.sanitizeInput("482-915abc99"))
        assertTrue(PickupPinPolicy.isValidFormat("482915"))
        assertFalse(PickupPinPolicy.isValidFormat("48291"))
        assertFalse(PickupPinPolicy.isValidFormat("48291a"))
        assertEquals("482 915", PickupPinPolicy.formatForDisplay("482915"))
    }

    @Test
    fun parseQrPayload_returnsPinOnlyForMatchingRental() {
        val payload = PickupPinPolicy.buildQrPayload(42, "482915")
        assertEquals("gearhub:pickup:42:482915", payload)
        assertEquals("482915", PickupPinPolicy.parseQrPayload(payload, 42))
        assertEquals("482915", PickupPinPolicy.parseQrPayload(" $payload\n", 42))
        assertNull(PickupPinPolicy.parseQrPayload(payload, 43))
        assertNull(PickupPinPolicy.parseQrPayload("gearhub:return:42:482915", 42))
        assertNull(PickupPinPolicy.parseQrPayload("gearhub:pickup:42:48291", 42))
        assertNull(PickupPinPolicy.parseQrPayload("gearhub:pickup:42:482915:9", 42))
        assertNull(PickupPinPolicy.parseQrPayload("gearhub:pickup:x:482915", 42))
        assertNull(PickupPinPolicy.parseQrPayload(null, 42))
    }

    @Test
    fun parseRpcRejection_treatsJsonNullAsSuccessAndStringAsRejection() {
        assertNull(PickupPinPolicy.parseRpcRejection("null"))
        assertNull(PickupPinPolicy.parseRpcRejection(""))
        assertNull(PickupPinPolicy.parseRpcRejection(null))
        assertEquals(
            "Kode serah-terima salah. Minta kode 6 digit dari pemilik gear.",
            PickupPinPolicy.parseRpcRejection("\"Kode serah-terima salah. Minta kode 6 digit dari pemilik gear.\"")
        )
    }

    @Test
    fun errorMatchers_distinguishWrongPinFromMissingMigration() {
        assertTrue(PickupPinPolicy.isWrongPinError("Kode serah-terima salah. Minta kode 6 digit dari pemilik gear."))
        assertTrue(PickupPinPolicy.isWrongPinError("Masukkan kode serah-terima 6 digit dari pemilik untuk memulai sewa"))
        assertTrue(PickupPinPolicy.isWrongPinError("Kode serah-terima salah terlalu sering. Coba lagi dalam 15 menit."))
        assertFalse(PickupPinPolicy.isWrongPinError("SocketTimeoutException"))

        assertTrue(PickupPinPolicy.isRpcNotDeployed("PGRST202: Could not find the function public.confirm_rental_pickup"))
        assertTrue(PickupPinPolicy.isRpcNotDeployed("Could not find the function public.get_wallet_balance without parameters in the schema cache"))
        assertFalse(PickupPinPolicy.isRpcNotDeployed("Kode serah-terima salah."))
    }

    @Test
    fun ledgerEntryType_parsesKnownAndFallsBackToAdjustment() {
        assertEquals(LedgerEntryType.OPENING_BALANCE, LedgerEntryType.fromString("OPENING_BALANCE"))
        assertEquals(LedgerEntryType.DAMAGE_COMPENSATION, LedgerEntryType.fromString("DAMAGE_COMPENSATION"))
        assertEquals(LedgerEntryType.ADJUSTMENT, LedgerEntryType.fromString("UNKNOWN_TYPE"))
        assertEquals(LedgerEntryType.ADJUSTMENT, LedgerEntryType.fromString(null))
    }
}
