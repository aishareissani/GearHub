package org.umn.gearhub.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage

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
