package org.umn.gearhub.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import org.umn.gearhub.util.PickupPinPolicy

/**
 * Remote data source wrapping Supabase Postgrest (full CRUD) and Storage.
 * Network and server errors propagate explicitly to callers; nothing is silently swallowed.
 */
class SupabaseRemoteDataSource(
    private val client: SupabaseClient = supabase
) {
    suspend fun fetchGears(): List<GearRow> =
        client.from("gears")
            .select { order("id", Order.ASCENDING) }
            .decodeList()

    /**
     * Rentals other users made on gear owned by [ownerId]. RLS ("owners read rentals of their gear")
     * limits visible rows to the caller's own rentals plus rentals of their gear, so excluding the
     * caller's own rows leaves only incoming rentals.
     */
    suspend fun fetchIncomingRentals(ownerId: String): List<Pair<RentalRow, OwnerViewRow>> {
        val result = client.from("rentals")
            .select {
                filter {
                    neq("user_id", ownerId)
                    eq("deleted", false)
                }
                order("pickup_date", Order.DESCENDING)
            }
        // Server-owned columns are decoded separately so RentalRow, which the app also upserts, never sends them.
        return result.decodeList<RentalRow>().zip(result.decodeList<OwnerViewRow>())
    }

    suspend fun addConditionPhotos(clientId: String, stage: String, urls: List<String>) {
        client.postgrest.rpc(
            "add_rental_condition_photos",
            buildJsonObject {
                put("p_client_id", clientId)
                put("p_stage", stage)
                put("p_urls", JsonArray(urls.map(::JsonPrimitive)))
            }
        )
    }

    /** Owner approves or disputes the renter's return report (RPC checks ownership server-side). */
    suspend fun reviewReturn(clientId: String, approve: Boolean, note: String?) {
        client.postgrest.rpc(
            "owner_review_return",
            buildJsonObject {
                put("p_client_id", clientId)
                put("p_approve", approve)
                put("p_note", note)
            }
        )
    }

    /** Owner resolves a disputed return by choosing the agreed deposit refund (0..100000). */
    suspend fun resolveReturnDispute(clientId: String, refundAmount: Int, note: String?) {
        client.postgrest.rpc(
            "resolve_rental_dispute",
            buildJsonObject {
                put("p_client_id", clientId)
                put("p_refund_amount", refundAmount)
                put("p_note", note)
            }
        )
    }

    /**
     * Renter verifies the owner's 6-digit pickup PIN via SECURITY DEFINER RPC to begin the rental.
     * The RPC returns a rejection message (instead of raising) for wrong or rate-limited PINs so the
     * server's failed-attempt counter persists; that message is rethrown here.
     */
    suspend fun confirmPickup(clientId: String, pickupCode: String, pickupDate: String) {
        val result = try {
            client.postgrest.rpc(
                "confirm_rental_pickup",
                buildJsonObject {
                    put("p_client_id", clientId)
                    put("p_pickup_code", pickupCode)
                    put("p_pickup_date", pickupDate)
                }
            )
        } catch (e: PostgrestRestException) {
            // The default message dumps the request URL and auth headers; keep only the server's reason.
            val prefix = if (e.code == "PGRST202") "PGRST202: " else ""
            throw IllegalStateException(prefix + e.error, e)
        }
        PickupPinPolicy.parseRpcRejection(result.data)?.let { throw IllegalStateException(it) }
    }

    /** Owner-only query for bilateral 6-digit pickup PINs; RLS blocks renters from reading this table. */
    suspend fun fetchOwnerHandoffs(rentalClientIds: List<String>): Map<String, RentalHandoffRow> {
        if (rentalClientIds.isEmpty()) return emptyMap()
        return client.from("rental_handoffs")
            .select {
                filter { isIn("rental_client_id", rentalClientIds) }
            }
            .decodeList<RentalHandoffRow>()
            .associateBy { it.rentalClientId }
    }

    /** Submits a post-rental review through `submit_review`, which derives the target from the caller's role. */
    suspend fun submitReview(rentalClientId: String, rating: Int, body: String?) {
        val result = try {
            client.postgrest.rpc(
                "submit_review",
                buildJsonObject {
                    put("p_rental_client_id", rentalClientId)
                    put("p_rating", rating)
                    put("p_body", body)
                }
            )
        } catch (e: PostgrestRestException) {
            val prefix = if (e.code == "PGRST202") "PGRST202: " else ""
            throw IllegalStateException(prefix + e.error, e)
        }
        PickupPinPolicy.parseRpcRejection(result.data)?.let { throw IllegalStateException(it) }
    }

    /** Newest reviews written by renters about a gear. */
    suspend fun fetchGearReviews(gearId: Int, limit: Long = 20L): List<ReviewRow> =
        client.from("reviews")
            .select {
                filter {
                    eq("gear_id", gearId)
                    eq("target", "gear")
                }
                order("created_at", Order.DESCENDING)
                limit(limit)
            }
            .decodeList()

    /** Rental client ids the given user already reviewed, as renter or as gear owner. */
    suspend fun fetchReviewedRentalClientIds(authorId: String): List<String> =
        client.from("reviews")
            .select(Columns.list("rental_client_id")) {
                filter { eq("author_id", authorId) }
            }
            .decodeList<ReviewedRentalRow>()
            .map { it.rentalClientId }

    /** Authoritative server-side Saldo GearHub computed from append-only public.ledger_entries. */
    suspend fun fetchWalletBalance(): Int =
        client.postgrest.rpc("get_wallet_balance").decodeAs()

    /** Recent append-only ledger entries for the signed-in user (newest first). */
    suspend fun fetchLedgerEntries(limit: Long = 30L): List<LedgerEntryRow> =
        client.from("ledger_entries")
            .select {
                order("created_at", Order.DESCENDING)
                limit(limit)
            }
            .decodeList()

    /** Idempotent upsert keyed on client_id to prevent duplicates across repeated sync retries. */
    suspend fun upsertGear(row: GearRow): GearRow =
        client.from("gears")
            .upsert(row) {
                onConflict = "client_id"
                select()
            }
            .decodeSingle()

    suspend fun updateGear(clientId: String, row: GearRow): GearRow =
        client.from("gears")
            .update(row) {
                filter { eq("client_id", clientId) }
                select()
            }
            .decodeSingle()

    suspend fun deleteGear(clientId: String) {
        client.from("gears").delete {
            filter { eq("client_id", clientId) }
        }
    }

    suspend fun fetchBookings(): List<BookingRow> =
        client.from("bookings")
            .select()
            .decodeList()

    suspend fun fetchRentals(userId: String): List<Pair<RentalRow, OwnerViewRow>> {
        val result = client.from("rentals")
            .select {
                filter { eq("user_id", userId) }
                order("pickup_date", Order.DESCENDING)
            }
        return result.decodeList<RentalRow>().zip(result.decodeList<OwnerViewRow>())
    }

    /** Idempotent upsert keyed on client_id to prevent duplicate rentals across retries. */
    suspend fun upsertRental(row: RentalRow): Pair<RentalRow, OwnerViewRow> {
        val result = client.from("rentals")
            .upsert(row) {
                onConflict = "client_id"
                select()
            }
        return result.decodeSingle<RentalRow>() to result.decodeSingle<OwnerViewRow>()
    }

    suspend fun updateRental(clientId: String, row: RentalRow): RentalRow =
        client.from("rentals")
            .update(row) {
                filter { eq("client_id", clientId) }
                select()
            }
            .decodeSingle()

    suspend fun deleteRental(clientId: String) {
        client.from("rentals").delete {
            filter { eq("client_id", clientId) }
        }
    }

    suspend fun uploadImage(bucket: String, fileName: String, bytes: ByteArray): String {
        client.storage.from(bucket).upload(fileName, bytes) { upsert = true }
        return client.storage.from(bucket).publicUrl(fileName)
    }
}
