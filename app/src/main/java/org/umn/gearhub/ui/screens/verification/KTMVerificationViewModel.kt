package org.umn.gearhub.ui.screens.verification

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.umn.gearhub.data.repository.MediaRepository

data class KtmVerificationUiState(
    val isSubmitting: Boolean = false,
    val isVerified: Boolean = false,
    val errorMessage: String? = null
)

class KTMVerificationViewModel(
    private val mediaRepository: MediaRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(KtmVerificationUiState())
    val uiState: StateFlow<KtmVerificationUiState> = _uiState.asStateFlow()

    fun submitVerification(ktmUri: Uri?, selfieUri: Uri?) {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
        viewModelScope.launch {
            mediaRepository.uploadKtmVerificationPhotos(ktmUri, selfieUri)
                .onSuccess {
                    _uiState.update { it.copy(isSubmitting = false, isVerified = true) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = err.message ?: "Gagal mengunggah dokumen verifikasi. Periksa koneksi internet kamu."
                        )
                    }
                }
        }
    }

    fun consumeVerified() {
        _uiState.update { it.copy(isVerified = false) }
    }
}
