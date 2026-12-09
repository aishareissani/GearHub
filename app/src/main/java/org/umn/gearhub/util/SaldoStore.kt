package org.umn.gearhub.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local cache of Saldo GearHub stored per signed-in email in SharedPreferences.
 * When the server-side append-only ledger (`public.ledger_entries`) is available, [syncFromServer]
 * keeps this cache authoritative across devices; offline and pre-migration builds fall back to
 * idempotent local settlement via [creditOnce].
 */
class SaldoStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentBalance(): Int = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return DEFAULT_BALANCE
        prefs.getInt(balanceKey(email), DEFAULT_BALANCE)
    }

    /** Overwrites the cached balance with the server-authoritative ledger sum. */
    fun syncFromServer(balance: Int): Int? = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val sanitized = balance.coerceAtLeast(0)
        prefs.edit()
            .putInt(balanceKey(email), sanitized)
            .putBoolean(serverLedgerKey(email), true)
            .remove(serverLedgerMissingKey(email))
            .commit()
        notifyChanged()
        sanitized
    }

    fun isServerLedgerActive(): Boolean = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return false
        prefs.getBoolean(serverLedgerKey(email), false)
    }

    /** Records that the backend reported the wallet ledger RPC as not deployed (pre-migration server). */
    fun markServerLedgerMissing() = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return
        prefs.edit().putBoolean(serverLedgerMissingKey(email), true).commit()
        notifyChanged()
    }

    /** True only after the server explicitly reported the ledger RPC missing; unknown (fresh device) is false. */
    fun isServerLedgerKnownMissing(): Boolean = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return false
        prefs.getBoolean(serverLedgerMissingKey(email), false)
    }

    /** Adds [amount] to the signed-in user's balance; returns the new balance, or null when nobody is signed in. */
    fun credit(amount: Int): Int? = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val key = balanceKey(email)
        val updated = prefs.getInt(key, DEFAULT_BALANCE) + amount
        prefs.edit().putInt(key, updated).commit()
        notifyChanged()
        updated
    }

    /** Subtracts [amount] from the signed-in user's balance (floored at 0); returns the new balance, or null if signed out. */
    fun debit(amount: Int): Int? = synchronized(lock) {
        if (amount <= 0) return currentBalance()
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val key = balanceKey(email)
        val updated = (prefs.getInt(key, DEFAULT_BALANCE) - amount).coerceAtLeast(0)
        prefs.edit().putInt(key, updated).commit()
        notifyChanged()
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
        notifyChanged()
        updated
    }

    /**
     * Records [ledgerKey] as handled without modifying the balance (used when the server ledger
     * is authoritative so notifications fire once without double-crediting the local cache).
     */
    fun markSettledOnce(ledgerKey: String): Boolean = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return false
        val setKey = settledKeysKey(email)
        val settled = prefs.getStringSet(setKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!settled.add(ledgerKey)) return false
        prefs.edit().putStringSet(setKey, settled).commit()
        true
    }

    fun isSettled(ledgerKey: String): Boolean = synchronized(lock) {
        val email = prefs.getString(KEY_EMAIL, null) ?: return false
        prefs.getStringSet(settledKeysKey(email), emptySet())?.contains(ledgerKey) == true
    }

    private fun balanceKey(email: String) = "balance_$email"
    private fun settledKeysKey(email: String) = "settled_ledger_keys_$email"
    private fun serverLedgerKey(email: String) = "server_ledger_active_$email"
    private fun serverLedgerMissingKey(email: String) = "server_ledger_missing_$email"

    companion object {
        private val lock = Any()
        private val _version = MutableStateFlow(0L)
        val version: StateFlow<Long> = _version.asStateFlow()

        private fun notifyChanged() {
            _version.value += 1L
        }

        private const val PREFS_NAME = "gearhub_user_prefs"
        private const val KEY_EMAIL = "user_email"
        private const val DEFAULT_BALANCE = 250_000
    }
}
