package org.umn.gearhub.data.model

enum class LedgerEntryType(val label: String) {
    OPENING_BALANCE("Saldo awal"),
    RENTAL_PAYMENT("Pembayaran sewa"),
    DEPOSIT_REFUND("Pengembalian deposit"),
    OWNER_PAYOUT("Pendapatan sewa"),
    DAMAGE_COMPENSATION("Kompensasi kerusakan"),
    ADJUSTMENT("Penyesuaian");

    companion object {
        fun fromString(value: String?): LedgerEntryType =
            entries.firstOrNull { it.name == value } ?: ADJUSTMENT
    }
}

data class WalletLedgerEntry(
    val id: Long,
    val entryType: LedgerEntryType,
    val amount: Int,
    val note: String?,
    val createdAt: String
)
