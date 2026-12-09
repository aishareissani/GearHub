package org.umn.gearhub.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.umn.gearhub.data.model.PaymentMethod
import org.umn.gearhub.data.remote.supabase

@Serializable
data class PaymentMethodRow(
    val id: Int? = null,
    val name: String,
    val description: String?,
    @SerialName("is_balance") val isBalance: Boolean = false
) {
    fun toPaymentMethod() = PaymentMethod(
        id = id ?: 1,
        name = name,
        description = description ?: "",
        isBalance = isBalance
    )
}

object PaymentMethodRepository {
    var list: List<PaymentMethod> by mutableStateOf(listOf(
        PaymentMethod(1, "Saldo GearHub", "Saldo aktif", isBalance = true),
        PaymentMethod(2, "QRIS", "Gopay / OVO / Dana"),
        PaymentMethod(3, "Virtual Account", "BCA / Mandiri / BRI")
    ))
        private set

    const val DEFAULT_ID = 2

    fun getById(id: Int): PaymentMethod? = list.find { it.id == id }

    suspend fun load() {
        runCatching {
            val fetched = supabase.from("payment_methods")
                .select { order("id", Order.ASCENDING) }
                .decodeList<PaymentMethodRow>()
                .map(PaymentMethodRow::toPaymentMethod)
            if (fetched.isNotEmpty()) {
                list = fetched
            }
        }
    }
}
