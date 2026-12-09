package org.umn.gearhub.util

import android.content.Context

/** Simulated Saldo GearHub balance, stored per signed-in email in shared preferences. */
class SaldoStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Adds [amount] to the signed-in user's balance; returns the new balance, or null when nobody is signed in. */
    fun credit(amount: Int): Int? {
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val key = "balance_$email"
        val updated = prefs.getInt(key, DEFAULT_BALANCE) + amount
        prefs.edit().putInt(key, updated).apply()
        return updated
    }

    private companion object {
        const val PREFS_NAME = "gearhub_user_prefs"
        const val KEY_EMAIL = "user_email"
        const val DEFAULT_BALANCE = 250_000
    }
}
