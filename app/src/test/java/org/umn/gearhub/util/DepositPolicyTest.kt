package org.umn.gearhub.util

import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.OwnerReview
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DepositPolicyTest {
    private val items = listOf("GoPro Unit", "Tripod Mount", "Battery", "Charger", "Carrying Bag", "MicroSD")

    @Test
    fun goodConditionAndComplete_refundsFullDeposit() {
        val result = DepositPolicy.settle(ReturnCondition.GOOD, items, emptyList())
        assertEquals(DepositStatus.REFUNDED, result.status)
        assertEquals(0, result.deduction)
        assertEquals(100_000, result.refund)
        assertFalse(result.ownerWillContact)
    }

    @Test
    fun minorDamage_cutsHalf() {
        val result = DepositPolicy.settle(ReturnCondition.MINOR_DAMAGE, items, emptyList())
        assertEquals(DepositStatus.PARTIAL, result.status)
        assertEquals(50_000, result.deduction)
        assertEquals(50_000, result.refund)
    }

    @Test
    fun missingAccessoryInGoodCondition_cutsPerItemAndAsksOwnerToContact() {
        val result = DepositPolicy.settle(ReturnCondition.GOOD, items, listOf("Battery", "Charger"))
        assertEquals(DepositStatus.PARTIAL, result.status)
        assertEquals(50_000, result.deduction)
        assertEquals(50_000, result.refund)
        assertEquals(listOf("Battery", "Charger"), result.missingItems)
        assertTrue(result.ownerWillContact)
    }

    @Test
    fun manyMissingItems_capAtDeposit() {
        val result = DepositPolicy.settle(ReturnCondition.MINOR_DAMAGE, items, items.drop(1))
        assertEquals(DepositStatus.PARTIAL, result.status)
        assertEquals(100_000, result.deduction)
        assertEquals(0, result.refund)
    }

    @Test
    fun missingCoreItem_holdsEverythingAndDisputes() {
        val result = DepositPolicy.settle(ReturnCondition.GOOD, items, listOf("GoPro Unit"))
        assertEquals(DepositStatus.DISPUTED, result.status)
        assertEquals(100_000, result.deduction)
        assertTrue(result.coreItemMissing)
        assertTrue(result.ownerWillContact)
    }

    @Test
    fun majorDamage_holdsEverythingAndDisputes() {
        val result = DepositPolicy.settle(ReturnCondition.MAJOR_DAMAGE, items, emptyList())
        assertEquals(DepositStatus.DISPUTED, result.status)
        assertEquals(0, result.refund)
        assertFalse(result.coreItemMissing)
    }

    @Test
    fun unknownMissingNames_areIgnored() {
        val result = DepositPolicy.settle(ReturnCondition.GOOD, items, listOf("Not in list"))
        assertEquals(DepositStatus.REFUNDED, result.status)
        assertTrue(result.missingItems.isEmpty())
    }

    @Test
    fun heldAmount_countsActiveRentalsButNotLegacyPreEscrowDisputes() {
        val today = LocalDate.now()
        fun rental(id: Int, status: RentalStatus, deposit: DepositStatus? = null) =
            Rental(id, 1, today, today.plusDays(1), statusOverride = status, depositStatus = deposit)
        val rentals = listOf(
            rental(1, RentalStatus.MENUNGGU),
            rental(2, RentalStatus.BERLANGSUNG),
            // Legacy pre-escrow return (no owner review): already settled as forfeited, not held.
            rental(3, RentalStatus.SELESAI, DepositStatus.DISPUTED),
            rental(4, RentalStatus.SELESAI, DepositStatus.PARTIAL),
            rental(5, RentalStatus.DIBATALKAN)
        )
        assertEquals(200_000, DepositPolicy.heldAmount(rentals))
    }

    @Test
    fun heldAmount_skipsExternallyPaidRentalsWithoutSaldoDeposit() {
        val today = LocalDate.now()
        val legacyQris = Rental(1, 1, today, today.plusDays(1), paymentMethodId = 2, statusOverride = RentalStatus.BERLANGSUNG)
        val newQris = legacyQris.copy(id = 2, paidFromSaldo = PriceCalculator.DEPOSIT)
        val saldo = legacyQris.copy(id = 3, paymentMethodId = PriceCalculator.SALDO_METHOD_ID)
        assertEquals(200_000, DepositPolicy.heldAmount(listOf(legacyQris, newQris, saldo), today))
    }

    @Test
    fun saldoCharge_isFullTotalForSaldoAndDepositOnlyOtherwise() {
        assertEquals(305_000, PriceCalculator.saldoCharge(PriceCalculator.SALDO_METHOD_ID, 305_000))
        assertEquals(PriceCalculator.DEPOSIT, PriceCalculator.saldoCharge(2, 305_000))
        assertEquals(PriceCalculator.DEPOSIT, PriceCalculator.saldoCharge(3, 305_000))
    }

    @Test
    fun heldAmount_skipsRentalsNeverPickedUpBeforeReturnDate() {
        val today = LocalDate.of(2026, 12, 9)
        val expired = Rental(1, 1, today.minusDays(5), today.minusDays(1), statusOverride = RentalStatus.MENUNGGU)
        val upcoming = Rental(2, 1, today.plusDays(1), today.plusDays(3), statusOverride = RentalStatus.MENUNGGU)
        assertEquals(100_000, DepositPolicy.heldAmount(listOf(expired, upcoming), today))
    }

    @Test
    fun isUnclaimedPastReturn_onlyForWaitingRentalsAfterReturnDate() {
        val today = LocalDate.of(2026, 12, 9)
        fun rental(status: RentalStatus, returnDate: LocalDate) =
            Rental(1, 1, returnDate.minusDays(2), returnDate, statusOverride = status)
        assertTrue(DepositPolicy.isUnclaimedPastReturn(rental(RentalStatus.MENUNGGU, today.minusDays(1)), today))
        assertFalse(DepositPolicy.isUnclaimedPastReturn(rental(RentalStatus.MENUNGGU, today), today))
        assertFalse(DepositPolicy.isUnclaimedPastReturn(rental(RentalStatus.BERLANGSUNG, today.minusDays(1)), today))
    }

    @Test
    fun gearWithoutChecklist_onlyConditionMatters() {
        val result = DepositPolicy.settle(ReturnCondition.MINOR_DAMAGE, emptyList(), emptyList())
        assertEquals(50_000, result.deduction)
    }

    @Test
    fun heldAmount_keepsPendingOwnerReviewInEscrowUntilApprovedOrResolved() {
        val today = LocalDate.of(2026, 12, 10)
        fun returned(id: Int, deposit: DepositStatus, review: OwnerReview?) = Rental(
            id = id,
            gearId = 1,
            pickupDate = today.minusDays(2),
            returnDate = today,
            statusOverride = RentalStatus.SELESAI,
            depositStatus = deposit,
            ownerReview = review
        )
        val rentals = listOf(
            returned(1, DepositStatus.REFUNDED, OwnerReview.PENDING),
            returned(2, DepositStatus.REFUNDED, OwnerReview.APPROVED),
            returned(3, DepositStatus.PARTIAL, OwnerReview.RESOLVED),
            returned(4, DepositStatus.DISPUTED, OwnerReview.DISPUTED),
            returned(5, DepositStatus.DISPUTED, OwnerReview.RESOLVED)
        )
        // Pending review + active dispute stay held; approved + resolved (even if deposit was disputed) are released.
        assertEquals(200_000, DepositPolicy.heldAmount(rentals, today))
    }

    @Test
    fun releasableRefundAmount_releasesOnlyAfterOwnerApprovalOrResolution() {
        val today = LocalDate.of(2026, 12, 10)
        val base = Rental(
            id = 1,
            gearId = 1,
            pickupDate = today.minusDays(2),
            returnDate = today,
            statusOverride = RentalStatus.SELESAI,
            depositStatus = DepositStatus.PARTIAL,
            returnNotes = "Kondisi: Rusak ringan. Potongan deposit: Rp50.000. Dikembalikan: Rp50.000."
        )
        assertEquals(0, DepositPolicy.releasableRefundAmount(base.copy(ownerReview = OwnerReview.PENDING)))
        assertEquals(0, DepositPolicy.releasableRefundAmount(base.copy(ownerReview = OwnerReview.DISPUTED)))
        assertEquals(50_000, DepositPolicy.releasableRefundAmount(base.copy(ownerReview = OwnerReview.APPROVED)))
        assertEquals(
            75_000,
            DepositPolicy.releasableRefundAmount(base.copy(ownerReview = OwnerReview.RESOLVED, depositRefundAmount = 75_000))
        )
    }

    @Test
    fun extractProposedRefund_handlesAllDepositStatusesAndNotes() {
        assertEquals(100_000, DepositPolicy.extractProposedRefund(DepositStatus.REFUNDED, null))
        assertEquals(0, DepositPolicy.extractProposedRefund(DepositStatus.DISPUTED, null))
        assertEquals(0, DepositPolicy.extractProposedRefund(DepositStatus.FORFEITED, null))
        assertEquals(
            25_000,
            DepositPolicy.extractProposedRefund(
                DepositStatus.PARTIAL,
                "Kondisi: Baik. Potongan deposit: Rp75.000. Dikembalikan: Rp25.000."
            )
        )
    }

    @Test
    fun returnsFromBeforeOwnerReviewAreNotReleasedAgain() {
        assertFalse(DepositPolicy.isNewlyReleasedReturn(previousReview = null, mergedReview = OwnerReview.APPROVED))
        assertFalse(DepositPolicy.isNewlyReleasedReturn(previousReview = OwnerReview.APPROVED, mergedReview = OwnerReview.APPROVED))
    }

    @Test
    fun ownerDecisionOnAReviewedReturnReleasesTheRefund() {
        assertTrue(DepositPolicy.isNewlyReleasedReturn(previousReview = OwnerReview.PENDING, mergedReview = OwnerReview.APPROVED))
        assertTrue(DepositPolicy.isNewlyReleasedReturn(previousReview = OwnerReview.DISPUTED, mergedReview = OwnerReview.RESOLVED))
        assertFalse(DepositPolicy.isNewlyReleasedReturn(previousReview = OwnerReview.PENDING, mergedReview = OwnerReview.DISPUTED))
    }
}
