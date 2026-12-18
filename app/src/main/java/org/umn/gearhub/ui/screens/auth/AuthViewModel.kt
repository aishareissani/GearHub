package org.umn.gearhub.ui.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.User
import org.umn.gearhub.data.repository.AuthRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.VerificationPolicy

class AuthViewModel(
    context: Context,
    private val authRepository: AuthRepository,
    private val rentalRepository: RentalRepository,
    private val syncScheduler: SyncScheduler
) : ViewModel() {
    private val prefs = context.applicationContext.getSharedPreferences("gearhub_user_prefs", Context.MODE_PRIVATE)

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _currentUserId = MutableStateFlow<String?>(null)
    val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

    private val _isVerified = MutableStateFlow(false)
    val isVerified: StateFlow<Boolean> = _isVerified.asStateFlow()

    private val _sessionReady = MutableStateFlow(false)
    val sessionReady: StateFlow<Boolean> = _sessionReady.asStateFlow()

    init {
        viewModelScope.launch {
            val restored = authRepository.restoreSession()
            if (restored != null) {
                login(restored)
            }
            _sessionReady.value = true
            syncScheduler.enqueueSync()
        }
    }

    fun login(user: User) {
        prefs.edit().putString("user_email", user.email).apply()
        val balance = prefs.getInt("balance_${user.email}", 250_000)
        _currentUser.value = user.copy(balance = balance)
        _currentUserId.value = authRepository.currentUserId()
        val localVerified = prefs.getBoolean("verified_${user.email}", false)
        _isVerified.value = VerificationPolicy.isVerified(user.isVerified, localVerified)
        if (user.isVerified && !localVerified) {
            prefs.edit().putBoolean("verified_${user.email}", true).apply()
        }
        if (VerificationPolicy.needsServerSync(user.isVerified, localVerified)) {
            viewModelScope.launch { authRepository.markKtmVerified() }
        }
        syncScheduler.enqueueSync()
    }

    suspend fun signIn(email: String, password: String): Result<User> =
        authRepository.signIn(email, password).onSuccess { login(it) }

    suspend fun signUp(name: String, email: String, password: String): Result<Unit> =
        authRepository.signUp(name, email, password)

    suspend fun updateDisplayName(newName: String): Result<User> =
        authRepository.updateDisplayName(newName).onSuccess { updated ->
            _currentUser.value = updated
        }

    fun setVerified(verified: Boolean) {
        _isVerified.value = verified
        val email = _currentUser.value?.email
        if (email != null) {
            prefs.edit().putBoolean("verified_$email", verified).apply()
        }
        if (verified) viewModelScope.launch { authRepository.markKtmVerified() }
    }

    fun logout() {
        _currentUser.value = null
        _currentUserId.value = null
        _isVerified.value = false
        viewModelScope.launch {
            rentalRepository.clearLocalRentals()
            authRepository.signOut()
        }
    }
}
