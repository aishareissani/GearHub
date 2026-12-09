package org.umn.gearhub.ui.screens.condition

import android.app.Application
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
import org.umn.gearhub.data.repository.ConditionPhotoStage
import org.umn.gearhub.data.repository.MediaRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.data.repository.WalletRepository
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.DepositMessages
import org.umn.gearhub.util.DepositNotifier
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.util.PickupPinPolicy
import org.umn.gearhub.util.ReturnCondition

data class ConditionUiState(
    val rental: Rental? = null,
    val gear: Gear? = null,
    val requiresPickupPin: Boolean = false,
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
    private val syncScheduler: SyncScheduler,
    private val walletRepository: WalletRepository
) : AndroidViewModel(application) {

    private val isUploading = MutableStateFlow(false)
    private val isSuccess = MutableStateFlow(false)
    private val resultMessage = MutableStateFlow<String?>(null)
    private val uploadWarning = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    init {
        if (syncScheduler.isOnline.value) {
            viewModelScope.launch { walletRepository.refreshBalance() }
        }
    }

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
        formState,
        walletRepository.balanceVersion
    ) { (rental, gear), form, _ ->
        val isPickup = rental?.status != RentalStatus.BERLANGSUNG
        ConditionUiState(
            rental = rental,
            gear = gear,
            requiresPickupPin = isPickup &&
                PickupPinPolicy.requiresPickupPin(gear?.ownerId) &&
                walletRepository.isServerLedgerActive(),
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

    fun confirmCondition(
        imageUris: List<Uri>,
        condition: ReturnCondition,
        missingItems: List<String>,
        notes: String,
        pickupCode: String = ""
    ) {
        if (isUploading.value) return
        viewModelScope.launch {
            isUploading.value = true
            errorMessage.value = null
            uploadWarning.value = null

            val state = uiState.value
            val rentalBefore = state.rental
            val stage = if (rentalBefore?.status == RentalStatus.BERLANGSUNG) {
                ConditionPhotoStage.RETURN
            } else {
                ConditionPhotoStage.PICKUP
            }

            if (stage == ConditionPhotoStage.PICKUP) {
                val requiresPin = state.requiresPickupPin
                val cleanCode = PickupPinPolicy.sanitizeInput(pickupCode)
                if (requiresPin && !PickupPinPolicy.isValidFormat(cleanCode)) {
                    errorMessage.value = "Masukkan kode serah-terima 6 digit dari pemilik gear."
                    isUploading.value = false
                    return@launch
                }
                if (requiresPin && rentalBefore?.isPendingSync == true) {
                    errorMessage.value = "Sewa belum tersinkron ke server. Tunggu koneksi agar kode serah-terima muncul di akun pemilik."
                    isUploading.value = false
                    return@launch
                }

                // Verify bilateral pickup PIN before uploading photos so a wrong PIN never uploads orphan files.
                val pickupResult = rentalRepository.markAsPickedUp(
                    rentalId = rentalId,
                    pickupCode = if (requiresPin) cleanCode else null,
                    verifyOnlineNow = requiresPin && syncScheduler.isOnline.value
                )
                if (pickupResult.isFailure) {
                    errorMessage.value = pickupResult.exceptionOrNull()?.message
                        ?: "Gagal memverifikasi pengambilan gear"
                    isUploading.value = false
                    return@launch
                }

                val stagedAfterPickup = uploadOrStageConditionPhotos(rentalBefore, stage, imageUris)
                if (stagedAfterPickup.isNotEmpty()) {
                    rentalRepository.queuePendingPickupPhotos(rentalId, stagedAfterPickup)
                }
                resultMessage.value = if (requiresPin && !syncScheduler.isOnline.value) {
                    "Kondisi awal dicatat. Kode serah-terima akan diverifikasi otomatis saat kembali online."
                } else {
                    "Sewa kamu sekarang berstatus Sedang disewa. Jangan lupa kembalikan sesuai jadwal."
                }
                isSuccess.value = true
                isUploading.value = false
                return@launch
            }

            val stagedPhotoPaths = uploadOrStageConditionPhotos(rentalBefore, stage, imageUris)
            val result = settleReturn(state.gear, condition, missingItems, notes, stagedPhotoPaths)

            result
                .onSuccess { isSuccess.value = true }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal memperbarui status sewa" }

            isUploading.value = false
        }
    }

    private suspend fun uploadOrStageConditionPhotos(
        rentalBefore: Rental?,
        stage: ConditionPhotoStage,
        imageUris: List<Uri>
    ): List<String> {
        if (rentalBefore == null) {
            uploadWarning.value = "Data sewa belum siap; foto kondisi tidak diupload."
            return emptyList()
        }
        if (syncScheduler.isOnline.value && !rentalBefore.isPendingSync) {
            val uploaded = mediaRepository.uploadConditionPhotos(rentalBefore.clientId, stage, imageUris)
            if (uploaded.isSuccess) return emptyList()
            val staged = runCatching {
                mediaRepository.stageImagesLocally(imageUris, "cond_${stage.name.lowercase()}")
            }.getOrDefault(emptyList())
            uploadWarning.value = if (staged.isNotEmpty()) {
                "Foto kondisi disimpan lokal dan akan otomatis diunggah saat sinkronisasi berhasil."
            } else {
                "Foto kondisi gagal disimpan ke cloud; status sewa tetap disimpan lokal."
            }
            return staged
        }
        val staged = runCatching {
            mediaRepository.stageImagesLocally(imageUris, "cond_${stage.name.lowercase()}")
        }.getOrDefault(emptyList())
        uploadWarning.value = if (staged.isNotEmpty()) {
            "Foto kondisi disimpan lokal dan akan diunggah otomatis setelah sewa tersinkron ke server."
        } else {
            "Mode offline: status sewa disimpan lokal dan akan disinkronkan saat online."
        }
        return staged
    }

    private suspend fun settleReturn(
        gear: Gear?,
        condition: ReturnCondition,
        missingItems: List<String>,
        notes: String,
        stagedReturnPhotos: List<String>
    ): Result<Unit> {
        val settlement = DepositPolicy.settle(condition, gear?.included.orEmpty(), missingItems)
        val summary = DepositMessages.returnNotes(condition, settlement, notes)
        // Two-phase escrow: hold deposit until the owner approves (or 48h auto-approve / dispute resolution).
        return rentalRepository.markAsReturned(
            rentalId = rentalId,
            depositStatus = settlement.status.name,
            depositRefundAmount = settlement.refund,
            returnNotes = summary,
            pendingReturnPhotos = stagedReturnPhotos
        ).onSuccess {
            resultMessage.value = DepositMessages.resultMessage(
                condition = condition,
                settlement = settlement,
                balance = null,
                pendingOwnerReview = true
            )
            val context = getApplication<Application>()
            DepositNotifier.notify(
                context,
                rentalId,
                DepositMessages.notificationTitle(settlement, pendingOwnerReview = true),
                DepositMessages.notificationBody(gear?.name ?: "gear", settlement, pendingOwnerReview = true)
            )
        }
    }
}