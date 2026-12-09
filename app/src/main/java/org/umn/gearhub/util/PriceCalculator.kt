package org.umn.gearhub.util

object PriceCalculator {
    const val SERVICE_FEE = 5_000
    const val DEPOSIT = 100_000
    const val SALDO_METHOD_ID = 1

    fun durationDays(pickupMillis: Long, returnMillis: Long): Int =
        ((returnMillis - pickupMillis) / DateUtils.DAY_MILLIS).toInt()

    fun total(pricePerDay: Int, pickupMillis: Long, returnMillis: Long): Int =
        pricePerDay * durationDays(pickupMillis, returnMillis) + SERVICE_FEE + DEPOSIT

    /**
     * Amount debited from Saldo GearHub at booking. The deposit always comes from Saldo; paying with
     * Saldo covers the whole [total], while QRIS/VA pay rent + service fee outside the app.
     */
    fun saldoCharge(methodId: Int, total: Int): Int =
        if (methodId == SALDO_METHOD_ID) total else DEPOSIT
}