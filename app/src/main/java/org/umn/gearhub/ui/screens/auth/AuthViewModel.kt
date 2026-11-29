package org.umn.gearhub.ui.screens.auth

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.User
import org.umn.gearhub.data.repository.AuthRepository
import org.umn.gearhub.data.repository.RentalRepository

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("gearhub_user_prefs", Context.MODE_PRIVATE)

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _isVerified = MutableStateFlow(false)
    val isVerified: StateFlow<Boolean> = _isVerified.asStateFlow()

    fun login(user: User) {
        _currentUser.value = user
        // Load persistent verification status for this specific user email
        val verified = prefs.getBoolean("verified_${user.email}", false)
        _isVerified.value = verified
    }

    fun setVerified(verified: Boolean) {
        _isVerified.value = verified
        val email = _currentUser.value?.email
        if (email != null) {
            prefs.edit().putBoolean("verified_$email", verified).apply()
        }
    }

    fun logout() {
        _currentUser.value = null
        _isVerified.value = false
        RentalRepository.clear()
        viewModelScope.launch { runCatching { AuthRepository.signOut() } }
    }
}
