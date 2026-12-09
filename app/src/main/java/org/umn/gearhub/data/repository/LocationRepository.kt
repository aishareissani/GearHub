package org.umn.gearhub.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.Serializable
import org.umn.gearhub.data.remote.supabase

@Serializable
data class LocationRow(
    val id: Int? = null,
    val name: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

object LocationRepository {
    var list: List<String> by mutableStateOf(listOf("Alam Sutera", "Kelapa Dua", "Gading Serpong", "BSD City"))
        private set

    val DEFAULT: String get() = list.firstOrNull() ?: "Alam Sutera"

    suspend fun load() {
        runCatching {
            val fetched = supabase.from("locations")
                .select { order("id", Order.ASCENDING) }
                .decodeList<LocationRow>()
                .map { it.name }
            if (fetched.isNotEmpty()) {
                list = fetched
            }
        }
    }
}
