package org.umn.gearhub.util

import android.content.Context

/** Client ids of incoming rentals (rentals of the user's gear) the owner has already viewed, per signed-in email. */
class SeenIncomingRentalsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun key(): String? = prefs.getString(KEY_EMAIL, null)?.let { "seen_incoming_$it" }

    fun seen(): Set<String> = key()?.let { prefs.getStringSet(it, null)?.toSet() }.orEmpty()

    fun markSeen(clientIds: Collection<String>) {
        val key = key() ?: return
        prefs.edit().putStringSet(key, seen() + clientIds).apply()
    }

    private companion object {
        const val PREFS_NAME = "gearhub_user_prefs"
        const val KEY_EMAIL = "user_email"
    }
}

/** Incoming rentals the owner has not opened the "Disewakan" tab for yet. */
fun countUnseenIncoming(incomingClientIds: List<String>, seen: Set<String>): Int =
    incomingClientIds.count { it !in seen }
