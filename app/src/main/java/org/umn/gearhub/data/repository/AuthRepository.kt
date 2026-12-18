package org.umn.gearhub.data.repository

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.umn.gearhub.data.model.User
import org.umn.gearhub.data.remote.supabase

class AuthRepository(
    context: Context,
    private val client: SupabaseClient = supabase
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun restoreSession(): User? {
        runCatching { client.auth.awaitInitialization() }
        val remoteUser = client.auth.currentUserOrNull()
        if (remoteUser != null) {
            val user = remoteUser.toUser()
            cacheSession(remoteUser.id, user)
            return user
        }
        return loadCachedUser()
    }

    fun currentUserId(): String? =
        client.auth.currentUserOrNull()?.id ?: prefs.getString(KEY_USER_ID, null)

    /** Returns the signed-in user, or an Indonesian error message for the login form. */
    suspend fun signIn(email: String, password: String): Result<User> = runCatching {
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        val info = requireNotNull(client.auth.currentUserOrNull())
        val user = info.toUser()
        cacheSession(info.id, user)
        user
    }.recoverAuthError {
        when (it) {
            AuthErrorCode.EmailNotConfirmed -> "Cek email kamu dan konfirmasi akun dulu"
            AuthErrorCode.InvalidCredentials -> "Email atau password salah"
            else -> null
        }
    }

    suspend fun signUp(name: String, email: String, password: String): Result<Unit> = runCatching {
        client.auth.signUpWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
            data = buildJsonObject { put(NAME_KEY, name.trim()) }
        }
        Unit
    }.recoverAuthError {
        when (it) {
            AuthErrorCode.UserAlreadyExists, AuthErrorCode.EmailExists -> "Email sudah terdaftar"
            AuthErrorCode.WeakPassword -> "Password terlalu lemah"
            else -> null
        }
    }

    suspend fun updateDisplayName(newName: String): Result<User> = runCatching {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "Nama tidak boleh kosong" }
        client.auth.updateUser {
            data = buildJsonObject { put(NAME_KEY, trimmed) }
        }
        val info = client.auth.currentUserOrNull()
        val email = info?.email ?: prefs.getString(KEY_EMAIL, "").orEmpty()
        val userId = info?.id ?: prefs.getString(KEY_USER_ID, "").orEmpty()
        val updated = User(name = trimmed, email = email, isVerified = prefs.getBoolean(KEY_VERIFIED, false))
        if (userId.isNotBlank()) cacheSession(userId, updated)
        updated
    }.recoverAuthError { null }

    /** Stores the KTM flag on the auth user so it survives reinstalls and other devices. Keeps the name key alongside it. */
    suspend fun markKtmVerified(): Result<Unit> = runCatching {
        val name = client.auth.currentUserOrNull()?.userMetadata?.get(NAME_KEY)?.jsonPrimitive?.content
        client.auth.updateUser {
            data = buildJsonObject {
                if (name != null) put(NAME_KEY, name)
                put(KTM_VERIFIED_KEY, true)
            }
        }
        prefs.edit().putBoolean(KEY_VERIFIED, true).apply()
    }

    suspend fun signOut() {
        clearCachedSession()
        runCatching { client.auth.signOut() }
    }

    private fun cacheSession(userId: String, user: User) {
        prefs.edit()
            .putString(KEY_USER_ID, userId)
            .putString(KEY_NAME, user.name)
            .putString(KEY_EMAIL, user.email)
            .putBoolean(KEY_VERIFIED, user.isVerified)
            .apply()
    }

    private fun loadCachedUser(): User? {
        val id = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, null) ?: return null
        val name = prefs.getString(KEY_NAME, null) ?: email.substringBefore("@")
        return if (id.isNotBlank() && email.isNotBlank()) User(name = name, email = email, isVerified = prefs.getBoolean(KEY_VERIFIED, false)) else null
    }

    private fun clearCachedSession() {
        prefs.edit().clear().apply()
    }

    private fun UserInfo.toUser() = User(
        name = userMetadata?.get(NAME_KEY)?.jsonPrimitive?.content ?: email.orEmpty().substringBefore("@"),
        email = email.orEmpty(),
        isVerified = (userMetadata?.get(KTM_VERIFIED_KEY) as? JsonPrimitive)?.booleanOrNull == true
    )

    private fun <T> Result<T>.recoverAuthError(message: (AuthErrorCode?) -> String?): Result<T> =
        recoverCatching { error ->
            if (error is IllegalArgumentException) throw AuthException(error.message ?: "Input tidak valid", error)
            val known = (error as? AuthRestException)?.let { message(it.errorCode) }
            throw AuthException(known ?: "Gagal terhubung ke server. Coba lagi.", error)
        }

    companion object {
        private const val NAME_KEY = "name"
        private const val KTM_VERIFIED_KEY = "ktm_verified"
        private const val KEY_VERIFIED = "ktm_verified"
        private const val PREFS_NAME = "gearhub_auth_cache"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_NAME = "user_name"
        private const val KEY_EMAIL = "user_email"
    }
}

class AuthException(message: String, cause: Throwable) : Exception(message, cause)
