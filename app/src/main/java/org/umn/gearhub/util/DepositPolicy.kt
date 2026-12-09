package org.umn.gearhub.util

import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.OwnerReview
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

    /**
     * Deposit still held in escrow: active rentals (held since payment), returns still waiting for
     * owner confirmation ([OwnerReview.PENDING]), and unresolved disputes ([OwnerReview.DISPUTED]).
     * Returns with no owner review predate escrow and were settled (forfeited) at return time, matching
     * the server ledger backfill, so they are not held even when their deposit status reads DISPUTED.
     * Rentals paid externally with no Saldo deposit (pre-20261211000003 QRIS/VA) never held Saldo.
     */
    fun heldAmount(rentals: List<Rental>, today: LocalDate = LocalDate.now(), deposit: Int = DEPOSIT): Int =
        rentals.count { rental ->
            if (!isDepositFromSaldo(rental)) return@count false
            val unresolvedDispute = rental.ownerReview == OwnerReview.DISPUTED
            val pendingReview = rental.status == RentalStatus.SELESAI && rental.ownerReview == OwnerReview.PENDING
            val activeHold = rental.depositStatus == null && !isUnclaimedPastReturn(rental, today) &&
                (rental.status == RentalStatus.MENUNGGU || rental.status == RentalStatus.BERLANGSUNG)
            unresolvedDispute || pendingReview || activeHold
        } * deposit

    /**
     * Returns the refund amount ready to release to the renter's wallet once the owner confirms or
     * resolves the return. Returns 0 while still pending review, disputed, or not yet returned.
     */
    /**
     * True when a sync merge just moved a return from owner review (PENDING or DISPUTED) to a final
     * decision. A previous review of null means the rental was returned on a build that already
     * credited the refund at return time, so releasing again would pay it twice.
     */
    fun isNewlyReleasedReturn(previousReview: OwnerReview?, mergedReview: OwnerReview?): Boolean =
        (previousReview == OwnerReview.PENDING || previousReview == OwnerReview.DISPUTED) &&
            (mergedReview == OwnerReview.APPROVED || mergedReview == OwnerReview.RESOLVED)

    /** True when this rental's deposit was debited from Saldo, so it can be held and refunded to Saldo. */
    fun isDepositFromSaldo(rental: Rental): Boolean =
        rental.paymentMethodId == PriceCalculator.SALDO_METHOD_ID || rental.paidFromSaldo != null

    fun releasableRefundAmount(rental: Rental, deposit: Int = DEPOSIT): Int {
        if (rental.status != RentalStatus.SELESAI) return 0
        if (!isDepositFromSaldo(rental)) return 0
        if (rental.ownerReview != OwnerReview.APPROVED && rental.ownerReview != OwnerReview.RESOLVED) return 0
        val explicit = rental.depositRefundAmount
        if (explicit != null) return explicit.coerceIn(0, deposit)
        return extractProposedRefund(rental.depositStatus, rental.returnNotes, deposit) ?: 0
    }

    /**
     * Derives the proposed refund amount (0..[deposit]) from [depositStatus] and [returnNotes] so
     * settlements remain consistent across server and client even when explicit column data is absent.
     */
    fun extractProposedRefund(
        depositStatus: DepositStatus?,
        returnNotes: String?,
        deposit: Int = DEPOSIT
    ): Int? = when (depositStatus) {
        DepositStatus.REFUNDED -> deposit
        DepositStatus.DISPUTED, DepositStatus.FORFEITED -> 0
        DepositStatus.PARTIAL -> {
            val match = REFUND_NOTES_REGEX.find(returnNotes.orEmpty())
            val digits = match?.groupValues?.getOrNull(1)?.filter(Char::isDigit)
            digits?.toIntOrNull()?.coerceIn(0, deposit)
        }
        null -> null
    }

    private val REFUND_NOTES_REGEX = Regex("""Dikembalikan:\s*Rp\s*([0-9.,]+)""")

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