package org.umn.gearhub.util

import org.umn.gearhub.data.model.DepositStatus

/** User-facing text for a deposit settlement. */
object DepositMessages {

    fun returnNotes(condition: ReturnCondition, settlement: DepositSettlement, notes: String): String = buildString {
        append("Kondisi: ${condition.label}. ")
        if (settlement.missingItems.isNotEmpty()) {
            append("Kelengkapan kurang: ${settlement.missingItems.joinToString(", ")}. ")
        }
        append("Potongan deposit: ${formatRupiah(settlement.deduction)}. ")
        append("Dikembalikan: ${formatRupiah(settlement.refund)}.")
        if (settlement.status == DepositStatus.DISPUTED) append(" Status: Sengketa.")
        if (notes.isNotBlank()) append(" Catatan: ${notes.trim()}")
    }

    fun deductionBreakdown(condition: ReturnCondition, settlement: DepositSettlement): List<String> {
        if (settlement.status == DepositStatus.DISPUTED) {
            val reason = if (settlement.coreItemMissing) {
                "Item utama (${settlement.missingItems.first()}) tidak dikembalikan"
            } else {
                "Gear rusak berat"
            }
            return listOf("$reason: deposit ditahan 100%")
        }
        val lines = mutableListOf<String>()
        if (condition == ReturnCondition.MINOR_DAMAGE) {
            val cut = settlement.deposit * DepositPolicy.MINOR_DAMAGE_PERCENT / 100
            lines += "Rusak ringan (${DepositPolicy.MINOR_DAMAGE_PERCENT}%): ${formatRupiah(cut)}"
        }
        if (settlement.missingItems.isNotEmpty()) {
            val count = settlement.missingItems.size
            val cut = count * DepositPolicy.PER_MISSING_ITEM
            lines += "$count item kurang × ${formatRupiah(DepositPolicy.PER_MISSING_ITEM)}: ${formatRupiah(cut)}"
        }
        return lines
    }

    fun resultMessage(condition: ReturnCondition, settlement: DepositSettlement, balance: Int?): String = buildString {
        append("Gear telah dikembalikan ke pemilik dan status sewa menjadi Selesai.\n\n")
        when (settlement.status) {
            DepositStatus.REFUNDED ->
                append("Deposit ${formatRupiah(settlement.deposit)} dikembalikan penuh ke Saldo GearHub.")
            DepositStatus.DISPUTED -> {
                append(deductionBreakdown(condition, settlement).joinToString("\n"))
                append(".\nStatus sewa masuk Sengketa. Pemilik akan menghubungi kamu untuk penyelesaian.")
            }
            else -> {
                append("Potongan deposit:\n")
                append(deductionBreakdown(condition, settlement).joinToString("\n"))
                if (settlement.deduction == settlement.deposit) append("\n(maksimal sebesar deposit)")
                append("\n\nDikembalikan ke Saldo GearHub: ${formatRupiah(settlement.refund)}")
                if (settlement.missingItems.isNotEmpty()) {
                    append("\nPemilik akan menghubungi kamu terkait kelengkapan yang kurang.")
                }
            }
        }
        if (balance != null && settlement.refund > 0) append("\nSaldo saat ini: ${formatRupiah(balance)}")
    }

    fun notificationTitle(settlement: DepositSettlement): String = when (settlement.status) {
        DepositStatus.REFUNDED -> "Deposit dikembalikan"
        DepositStatus.DISPUTED -> "Deposit ditahan - sengketa"
        else -> "Deposit dipotong sebagian"
    }

    fun notificationBody(gearName: String, settlement: DepositSettlement): String = when (settlement.status) {
        DepositStatus.REFUNDED ->
            "${formatRupiah(settlement.refund)} untuk $gearName sudah masuk ke Saldo GearHub."
        DepositStatus.DISPUTED ->
            "Deposit $gearName ditahan penuh. Pemilik akan menghubungi kamu untuk penyelesaian."
        else -> buildString {
            append("Potongan ${formatRupiah(settlement.deduction)}, ${formatRupiah(settlement.refund)} kembali ke saldo.")
            if (settlement.missingItems.isNotEmpty()) append(" Pemilik akan menghubungi kamu soal kelengkapan $gearName.")
        }
    }
}
