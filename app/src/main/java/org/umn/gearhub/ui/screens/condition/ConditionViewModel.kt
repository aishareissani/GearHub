package org.umn.gearhub.ui.screens.condition

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.MediaRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.formatRupiah

data class ConditionUiState(
    val rental: Rental? = null,
    val gear: Gear? = null,
    val isUploading: Boolean = false,
    val isSuccess: Boolean = false,
    val resultMessage: String? = null,
    val uploadWarning: String? = null,
    val errorMessage: String? = null
)

private data class FormState(
    val isUploading: Boolean = false,
    val isSuccess: Boolean = false,
    val resultMessage: String? = null,
    val uploadWarning: String? = null,
    val errorMessage: String? = null
)

class ConditionViewModel(
    application: Application,
    private val rentalId: Int,
    private val rentalRepository: RentalRepository,
    gearRepository: GearRepository,
    private val mediaRepository: MediaRepository,
    private val syncScheduler: SyncScheduler
) : AndroidViewModel(application) {

    private val prefs = application.applicationContext.getSharedPreferences("gearhub_user_prefs", Context.MODE_PRIVATE)

    private val isUploading = MutableStateFlow(false)
    private val isSuccess = MutableStateFlow(false)
    private val resultMessage = MutableStateFlow<String?>(null)
    private val uploadWarning = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val rentalAndGear = combine(
        rentalRepository.observeById(rentalId),
        gearRepository.observeAll()
    ) { rental, gears ->
        val gear = rental?.let { r -> gears.find { it.id == r.gearId } }
        rental to gear
    }

    private val formState = combine(
        isUploading,
        isSuccess,
        resultMessage,
        uploadWarning,
        errorMessage
    ) { uploading, success, msg, warning, error ->
        FormState(uploading, success, msg, warning, error)
    }

    val uiState: StateFlow<ConditionUiState> = combine(
        rentalAndGear,
        formState
    ) { (rental, gear), form ->
        ConditionUiState(
            rental = rental,
            gear = gear,
            isUploading = form.isUploading,
            isSuccess = form.isSuccess,
            resultMessage = form.resultMessage,
            uploadWarning = form.uploadWarning,
            errorMessage = form.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ConditionUiState()
    )

    fun confirmCondition(imageUris: List<Uri>, depositStatus: String? = null, notes: String? = null) {
        if (isUploading.value) return
        viewModelScope.launch {
            isUploading.value = true
            errorMessage.value = null
            uploadWarning.value = null

            if (syncScheduler.isOnline.value) {
                mediaRepository.uploadConditionPhotos(rentalId, imageUris)
                    .onFailure {
                        uploadWarning.value = "Foto kondisi gagal diupload ke cloud karena jaringan; status sewa tetap disimpan lokal."
                    }
            } else {
                uploadWarning.value = "Mode offline: status sewa disimpan lokal dan akan disinkronkan saat online."
            }

            val rental = uiState.value.rental
            val isReturn = rental?.status == RentalStatus.BERLANGSUNG

            val email = prefs.getString("user_email", null)
            val currentBal = if (email != null) prefs.getInt("balance_$email", 250_000) else 250_000

            val finalMsg = if (isReturn) {
                if (depositStatus == "REFUNDED") {
                    if (email != null) {
                        prefs.edit().putInt("balance_$email", currentBal + 100_000).apply()
                    }
                    "Gear telah dikembalikan ke pemilik dan status sewa menjadi Selesai.\n\nDeposit Rp100.000 dikembalikan sepenuhnya ke saldo Anda.\nSaldo saat ini: ${formatRupiah(currentBal + 100_000)}"
                } else {
                    "Gear telah dikembalikan ke pemilik dan status sewa menjadi Selesai.\n\nPerhatian: Karena ditemukan kerusakan atau kelengkapan tidak lengkap, deposit Rp100.000 disita penuh.\nSisa saldo Anda: ${formatRupiah(currentBal)}"
                }
            } else {
                "Sewa kamu sekarang berstatus Sedang disewa. Jangan lupa kembalikan sesuai jadwal."
            }
            resultMessage.value = finalMsg

            val result = if (isReturn) {
                rentalRepository.markAsReturned(rentalId, depositStatus, notes)
            } else {
                rentalRepository.markAsPickedUp(rentalId)
            }

            result
                .onSuccess {
                    isSuccess.value = true
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Gagal memperbarui status sewa"
                }

            isUploading.value = false
        }
    }
}
