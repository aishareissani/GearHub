package org.umn.gearhub.data.repository

import org.umn.gearhub.data.model.Review
import org.umn.gearhub.data.remote.SupabaseRemoteDataSource
import org.umn.gearhub.util.ReviewPolicy

/** Server-only two-way reviews; writes go through the `submit_review` RPC, never the table. */
class ReviewRepository(
    private val remoteDataSource: SupabaseRemoteDataSource,
    private val authRepository: AuthRepository
) {
    suspend fun submitReview(rentalClientId: String, rating: Int, body: String): Result<Unit> = runCatching {
        checkNotNull(authRepository.currentUserId()) { "Harus login untuk memberi ulasan" }
        remoteDataSource.submitReview(rentalClientId, rating, ReviewPolicy.normalizeBody(body))
    }

    suspend fun fetchGearReviews(gearId: Int): Result<List<Review>> = runCatching {
        remoteDataSource.fetchGearReviews(gearId).map { it.toModel() }
    }

    suspend fun fetchReviewedRentalIds(): Result<Set<String>> = runCatching {
        val userId = authRepository.currentUserId() ?: return@runCatching emptySet()
        remoteDataSource.fetchReviewedRentalClientIds(userId).toSet()
    }
}
