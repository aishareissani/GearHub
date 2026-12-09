package org.umn.gearhub.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DepositMessagesTest {
    private val items = listOf("Nikon Z5 Camera", "Battery", "Charger")

    @Test
    fun partialReturn_listsCutsRefundAndOwnerContact() {
        val settlement = DepositPolicy.settle(ReturnCondition.MINOR_DAMAGE, items, listOf("Charger"))
        val message = DepositMessages.resultMessage(ReturnCondition.MINOR_DAMAGE, settlement, balance = 175_000)
        assertTrue(message.contains("Rusak ringan (50%)"))
        assertTrue(message.contains("1 item kurang"))
        assertTrue(message.contains("Dikembalikan ke Saldo GearHub: " + formatRupiah(25_000)))
        assertTrue(message.contains("Pemilik akan menghubungi"))
        assertTrue(message.contains("Saldo saat ini: " + formatRupiah(175_000)))
    }

    @Test
    fun disputedReturn_namesCoreItemAndSkipsBalance() {
        val settlement = DepositPolicy.settle(ReturnCondition.GOOD, items, listOf("Nikon Z5 Camera"))
        val message = DepositMessages.resultMessage(ReturnCondition.GOOD, settlement, balance = 150_000)
        assertTrue(message.contains("Item utama (Nikon Z5 Camera)"))
        assertTrue(message.contains("Sengketa"))
        assertFalse(message.contains("Saldo saat ini"))
    }

    @Test
    fun returnNotes_recordMissingItemsAndDeduction() {
        val settlement = DepositPolicy.settle(ReturnCondition.GOOD, items, listOf("Battery"))
        val notes = DepositMessages.returnNotes(ReturnCondition.GOOD, settlement, "  baterai hilang  ")
        assertTrue(notes.contains("Kelengkapan kurang: Battery"))
        assertTrue(notes.contains("Potongan deposit: " + formatRupiah(25_000)))
        assertTrue(notes.endsWith("Catatan: baterai hilang"))
    }

    @Test
    fun pendingOwnerReview_explainsEscrowHoldWithoutImmediateBalance() {
        val settlement = DepositPolicy.settle(ReturnCondition.GOOD, items, emptyList())
        val message = DepositMessages.resultMessage(
            condition = ReturnCondition.GOOD,
            settlement = settlement,
            balance = null,
            pendingOwnerReview = true
        )
        assertTrue(message.contains("menunggu konfirmasi pemilik"))
        assertTrue(message.contains("48 jam"))
        assertFalse(message.contains("Saldo saat ini"))
    }
}
