package org.umn.gearhub.util

import android.content.Context

/** Simulated Saldo GearHub balance, stored per signed-in email in shared preferences. */
class SaldoStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentBalance(): Int = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return DEFAULT_BALANCE
        prefs.getInt(balanceKey(email), DEFAULT_BALANCE)
    }

    /** Adds [amount] to the signed-in user's balance; returns the new balance, or null when nobody is signed in. */
    fun credit(amount: Int): Int? = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val key = balanceKey(email)
        val updated = prefs.getInt(key, DEFAULT_BALANCE) + amount
        prefs.edit().putInt(key, updated).commit()
        updated
    }

    /** Subtracts [amount] from the signed-in user's balance (floored at 0); returns the new balance, or null if signed out. */
    fun debit(amount: Int): Int? = synchronized(lock) {
        if (amount <= 0) return currentBalance()
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val key = balanceKey(email)
        val updated = (prefs.getInt(key, DEFAULT_BALANCE) - amount).coerceAtLeast(0)
        prefs.edit().putInt(key, updated).commit()
        updated
    }

    /**
     * Idempotently credits [amount] once for [ledgerKey] (e.g. `"deposit_refund_<clientId>"` or
     * `"owner_payout_<clientId>"`). Uses a process-wide lock + synchronous commit so concurrent
     * `SyncWorker` and ViewModel instances never overwrite each other's settled keys or balance.
     */
    fun creditOnce(ledgerKey: String, amount: Int): Int? = synchronized(lock) {
        if (amount <= 0) return null
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val setKey = settledKeysKey(email)
        val settled = prefs.getStringSet(setKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!settled.add(ledgerKey)) return null

        val key = balanceKey(email)
        val updated = prefs.getInt(key, DEFAULT_BALANCE) + amount
        prefs.edit()
            .putInt(key, updated)
            .putStringSet(setKey, settled)
            .commit()
        updated
    }

    fun isSettled(ledgerKey: String): Boolean = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return false
        prefs.getStringSet(settledKeysKey(email), emptySet())?.contains(ledgerKey) == true
    }

    private fun balanceKey(email: String) = "balance_$email"
    private fun settledKeysKey(email: String) = "settled_ledger_keys_$email"

    private companion object {
        val lock = Any()
        const val PREFS_NAME = "gearhub_user_prefs"
        const val KEY_EMAIL = "user_email"
        const val DEFAULT_BALANCE = 250_000
    }
}
