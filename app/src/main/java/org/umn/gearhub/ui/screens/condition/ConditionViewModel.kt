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
import org.umn.gearhub.data.sync.SyncScheduler
import org.umn.gearhub.util.DepositMessages
import org.umn.gearhub.util.DepositNotifier
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.util.ReturnCondition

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

    fun confirmCondition(
        imageUris: List<Uri>,
        condition: ReturnCondition,
        missingItems: List<String>,
        notes: String
    ) {
        if (isUploading.value) return
        viewModelScope.launch {
            isUploading.value = true
            errorMessage.value = null
            uploadWarning.value = null

            val rentalBefore = uiState.value.rental
            val stage = if (rentalBefore?.status == RentalStatus.BERLANGSUNG) {
                ConditionPhotoStage.RETURN
            } else {
                ConditionPhotoStage.PICKUP
            }
            var stagedPhotoPaths: List<String> = emptyList()
            if (rentalBefore == null) {
                uploadWarning.value = "Data sewa belum siap; foto kondisi tidak diupload."
            } else if (syncScheduler.isOnline.value && !rentalBefore.isPendingSync) {
                mediaRepository.uploadConditionPhotos(rentalBefore.clientId, stage, imageUris)
                    .onFailure {
                        stagedPhotoPaths = runCatching {
                            mediaRepository.stageImagesLocally(imageUris, "cond_${stage.name.lowercase()}")
                        }.getOrDefault(emptyList())
                        uploadWarning.value = if (stagedPhotoPaths.isNotEmpty()) {
                            "Foto kondisi disimpan lokal dan akan otomatis diunggah saat sinkronisasi berhasil."
                        } else {
                            "Foto kondisi gagal disimpan ke cloud; status sewa tetap disimpan lokal."
                        }
                    }
            } else {
                stagedPhotoPaths = runCatching {
                    mediaRepository.stageImagesLocally(imageUris, "cond_${stage.name.lowercase()}")
                }.getOrDefault(emptyList())
                uploadWarning.value = if (stagedPhotoPaths.isNotEmpty()) {
                    "Foto kondisi disimpan lokal dan akan diunggah otomatis setelah sewa tersinkron ke server."
                } else {
                    "Mode offline: status sewa disimpan lokal dan akan disinkronkan saat online."
                }
            }

            val state = uiState.value
            val result = if (state.rental?.status == RentalStatus.BERLANGSUNG) {
                settleReturn(state.gear, condition, missingItems, notes, stagedPhotoPaths)
            } else {
                rentalRepository.markAsPickedUp(rentalId, stagedPhotoPaths).onSuccess {
                    resultMessage.value = "Sewa kamu sekarang berstatus Sedang disewa. Jangan lupa kembalikan sesuai jadwal."
                }
            }

            result
                .onSuccess { isSuccess.value = true }
                .onFailure { err -> errorMessage.value = err.message ?: "Gagal memperbarui status sewa" }

            isUploading.value = false
        }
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