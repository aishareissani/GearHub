package org.umn.gearhub.util

import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import java.time.LocalDate

/** Condition the renter reports when returning gear. */
enum class ReturnCondition(val label: String, val hint: String) {
    GOOD("Baik", "Tidak ada kerusakan"),
    MINOR_DAMAGE("Rusak ringan", "Goresan kecil atau lecet, masih berfungsi normal"),
    MAJOR_DAMAGE("Rusak berat", "Retak, penyok, atau tidak berfungsi")
}

data class DepositSettlement(
    val deposit: Int,
    val deduction: Int,
    val status: DepositStatus,
    val missingItems: List<String>,
    val coreItemMissing: Boolean
) {
    val refund: Int get() = deposit - deduction
    val ownerWillContact: Boolean get() = missingItems.isNotEmpty() || status == DepositStatus.DISPUTED
}

/**
 * Settles the deposit at return:
 * - major damage or a missing core item (the first entry of the gear's "included" list) keeps 100%
 *   and puts the rental in dispute;
 * - minor damage cuts [MINOR_DAMAGE_PERCENT]% of the deposit;
 * - each other missing item cuts [PER_MISSING_ITEM], all capped at the deposit; the rest is refunded.
 */
object DepositPolicy {
    const val DEPOSIT = PriceCalculator.DEPOSIT
    const val MINOR_DAMAGE_PERCENT = 50
    const val PER_MISSING_ITEM = 25_000

    fun coreItem(includedItems: List<String>): String? = includedItems.firstOrNull()

    /** Deposit still held: active rentals (held since payment) plus rentals in dispute. */
    fun heldAmount(rentals: List<Rental>, today: LocalDate = LocalDate.now(), deposit: Int = DEPOSIT): Int =
        rentals.count { rental ->
            rental.depositStatus == DepositStatus.DISPUTED ||
                (rental.depositStatus == null && !isUnclaimedPastReturn(rental, today) &&
                    (rental.status == RentalStatus.MENUNGGU || rental.status == RentalStatus.BERLANGSUNG))
        } * deposit

    /**
     * A rental still waiting for pickup after its return date: the gear never left the owner, so the
     * rental is cancelled and its deposit refunded in full.
     */
    fun isUnclaimedPastReturn(rental: Rental, today: LocalDate = LocalDate.now()): Boolean =
        rental.status == RentalStatus.MENUNGGU && rental.returnDate.isBefore(today)

    fun settle(
        condition: ReturnCondition,
        includedItems: List<String>,
        missingItems: List<String>,
        deposit: Int = DEPOSIT
    ): DepositSettlement {
        val missing = includedItems.filter { it in missingItems }
        val coreMissing = coreItem(includedItems)?.let { it in missing } ?: false

        if (condition == ReturnCondition.MAJOR_DAMAGE || coreMissing) {
            return DepositSettlement(deposit, deposit, DepositStatus.DISPUTED, missing, coreMissing)
        }

        val damageCut = if (condition == ReturnCondition.MINOR_DAMAGE) deposit * MINOR_DAMAGE_PERCENT / 100 else 0
        val deduction = (damageCut + missing.size * PER_MISSING_ITEM).coerceAtMost(deposit)
        val status = if (deduction == 0) DepositStatus.REFUNDED else DepositStatus.PARTIAL
        return DepositSettlement(deposit, deduction, status, missing, coreItemMissing = false)
    }
}