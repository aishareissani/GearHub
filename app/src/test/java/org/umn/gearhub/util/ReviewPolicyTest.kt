package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.SyncState
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

class ReviewPolicyTest {

    private fun rental(
        status: RentalStatus?,
        syncState: SyncState = SyncState.SYNCED,
        clientId: String = "c0ffee00-0000-4000-8000-000000000001"
    ) = Rental(
        id = 1,
        gearId = 1,
        pickupDate = LocalDate.of(2026, 1, 1),
        returnDate = LocalDate.of(2026, 1, 3),
        clientId = clientId,
        statusOverride = status,
        syncState = syncState
    )

    @Test
    fun canReview_onlyServerCompletedUnreviewedRentals() {
        assertTrue(ReviewPolicy.canReview(rental(RentalStatus.SELESAI), alreadyReviewed = false))
        assertFalse(ReviewPolicy.canReview(rental(RentalStatus.SELESAI), alreadyReviewed = true))
        assertFalse(ReviewPolicy.canReview(rental(RentalStatus.BERLANGSUNG), alreadyReviewed = false))
        assertFalse(ReviewPolicy.canReview(rental(RentalStatus.DIBATALKAN), alreadyReviewed = false))
    }

    @Test
    fun canReview_rejectsDateDerivedCompletionAndUnsyncedRentals() {
        val pastDates = rental(status = null)
        assertEquals(RentalStatus.SELESAI, pastDates.status)
        assertFalse(ReviewPolicy.canReview(pastDates, alreadyReviewed = false))
        assertFalse(ReviewPolicy.canReview(rental(RentalStatus.SELESAI, SyncState.PENDING_UPSERT), alreadyReviewed = false))
        assertFalse(ReviewPolicy.canReview(rental(RentalStatus.SELESAI, clientId = ""), alreadyReviewed = false))
    }

    @Test
    fun requiresBody_atThreeStarsOrBelow() {
        assertTrue(ReviewPolicy.requiresBody(1))
        assertTrue(ReviewPolicy.requiresBody(3))
        assertFalse(ReviewPolicy.requiresBody(4))
        assertFalse(ReviewPolicy.requiresBody(5))
    }

    @Test
    fun isSubmittable_enforcesRatingRangeBodyAndLength() {
        assertFalse(ReviewPolicy.isSubmittable(0, "bagus"))
        assertFalse(ReviewPolicy.isSubmittable(6, "bagus"))
        assertFalse(ReviewPolicy.isSubmittable(2, "   "))
        assertTrue(ReviewPolicy.isSubmittable(2, "Lensa berjamur"))
        assertTrue(ReviewPolicy.isSubmittable(5, ""))
        assertFalse(ReviewPolicy.isSubmittable(5, "a".repeat(ReviewPolicy.MAX_BODY_LENGTH + 1)))
    }

    @Test
    fun normalizeBody_trimsAndDropsBlank() {
        assertEquals("Mantap", ReviewPolicy.normalizeBody("  Mantap \n"))
        assertNull(ReviewPolicy.normalizeBody("   "))
    }

    @Test
    fun ratingLabel_showsBaruWithoutReviews() {
        assertEquals("Baru", ReviewPolicy.ratingLabel(0.0, 0))
        assertEquals("4.8 (12)", ReviewPolicy.ratingLabel(4.8, 12))
    }

    @Test
    fun dateLabel_parsesSupabaseTimestampInGivenZone() {
        val jakarta = ZoneId.of("Asia/Jakarta")
        assertEquals("19 Des 2026", ReviewPolicy.dateLabel("2026-12-18T20:30:00.123456+00:00", jakarta))
        assertNull(ReviewPolicy.dateLabel("bukan tanggal", jakarta))
    }

    @Test
    fun userMessage_mapsMissingBackendAndOfflineErrors() {
        val notDeployed = ReviewPolicy.userMessage(IllegalStateException("PGRST202: Could not find the function public.submit_review"))
        assertTrue(notDeployed.contains("belum aktif"))
        val tableMissing = ReviewPolicy.userMessage(RuntimeException("PGRST205: Could not find the table 'public.reviews'"))
        assertTrue(tableMissing.contains("belum aktif"))
        val rejection = "Kamu sudah memberi ulasan untuk sewa ini"
        assertEquals(rejection, ReviewPolicy.userMessage(IllegalStateException(rejection)))
        assertTrue(ReviewPolicy.userMessage(IOException("timeout")).contains("koneksi"))
    }
}
