package org.umn.gearhub.ui.screens.addgear

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.umn.gearhub.data.model.GPSLocation
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.util.AddGearValidator
import org.umn.gearhub.util.getLocation
import org.umn.gearhub.util.nearestAreaName
import java.time.LocalDate

private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

@Composable
fun AddGearScreen(
    uiState: AddGearUiState,
    ownerName: String,
    isVerified: Boolean,
    onUnverifiedClick: () -> Unit,
    onBack: () -> Unit,
    onPublish: (
        name: String,
        category: GearCategory,
        pricePerDay: Int,
        ownerName: String,
        location: String,
        summary: String,
        specs: List<String>,
        included: List<String>,
        availableFrom: LocalDate,
        availableUntil: LocalDate,
        imageUris: List<Uri>
    ) -> Unit,
    onConsumePublished: () -> Unit,
    onPublished: (gearId: Int) -> Unit,
    onStartLocationCapture: () -> Unit,
    onLocationCaptured: (GPSLocation) -> Unit,
    onClearCapturedLocation: () -> Unit,
    onLocationCaptureFailed: (String) -> Unit,
    modifier: Modifier = Modifier,
    onHome: () -> Unit = onBack
) {
    LaunchedEffect(uiState.publishedGearId) {
        val gearId = uiState.publishedGearId
        if (gearId != null) {
            onConsumePublished()
            onPublished(gearId)
        }
    }

    if (!isVerified) {
        UnverifiedContent(
            onVerifyClick = onUnverifiedClick,
            onBackHome = onHome,
            modifier = modifier
        )
    } else {
        AddGearWizard(
            uiState = uiState,
            ownerName = ownerName,
            onBack = onBack,
            onPublish = onPublish,
            onStartLocationCapture = onStartLocationCapture,
            onLocationCaptured = onLocationCaptured,
            onClearCapturedLocation = onClearCapturedLocation,
            onLocationCaptureFailed = onLocationCaptureFailed,
            modifier = modifier
        )
    }
}

@Composable
private fun UnverifiedContent(
    onVerifyClick: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Security,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(24.dp))
        Text(
            "Verifikasi KTM dulu",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Fitur ini hanya untuk akun yang sudah terverifikasi.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onVerifyClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            )
        ) {
            Text("Verifikasi sekarang", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBackHome) {
            Text(
                "Kembali ke Beranda",
                textDecoration = TextDecoration.Underline,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AddGearWizard(
    uiState: AddGearUiState,
    ownerName: String,
    onBack: () -> Unit,
    onStartLocationCapture: () -> Unit,
    onLocationCaptured: (GPSLocation) -> Unit,
    onClearCapturedLocation: () -> Unit,
    onLocationCaptureFailed: (String) -> Unit,
    onPublish: (
        name: String,
        category: GearCategory,
        pricePerDay: Int,
        ownerName: String,
        location: String,
        summary: String,
        specs: List<String>,
        included: List<String>,
        availableFrom: LocalDate,
        availableUntil: LocalDate,
        imageUris: List<Uri>
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var attempted by rememberSaveable { mutableStateOf(false) }

    val imageUris = rememberSaveable(
        saver = listSaver<SnapshotStateList<Uri>, String>(
            save = { list -> list.map { it.toString() } },
            restore = { saved -> saved.map { Uri.parse(it) }.toMutableStateList() }
        )
    ) { mutableStateListOf<Uri>() }
    var name by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var summary by rememberSaveable { mutableStateOf("") }

    val specs = remember { mutableStateListOf(SpecRow("", "")) }
    val accessories = remember { mutableStateListOf("") }
    var condition by rememberSaveable { mutableStateOf<String?>(null) }

    var price by rememberSaveable { mutableStateOf("") }
    var startDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var endDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var location by rememberSaveable { mutableStateOf<String?>(null) }
    var datePickerTarget by rememberSaveable { mutableIntStateOf(0) }
    var showLocationSheet by rememberSaveable { mutableStateOf(false) }
    var summaryExpanded by rememberSaveable { mutableStateOf(false) }

    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) imageUris.add(uri)
    }

    val category = categoryName?.let { GearCategory.valueOf(it) }
    val today = LocalDate.now().toEpochDay()

    val photoError = if (imageUris.isEmpty()) "Minimal 1 foto wajib diupload" else null
    val nameError = AddGearValidator.validateName(name)
    val categoryError = AddGearValidator.validateCategory(categoryName)
    val summaryError = AddGearValidator.validateDescription(summary)
    val specsEmptyError = if (specs.isEmpty()) "Minimal 1 spesifikasi wajib diisi" else null
    val accessoriesEmptyError = if (accessories.isEmpty()) "Minimal 1 kelengkapan wajib diisi" else null
    val conditionError = if (condition == null) "Kondisi wajib dipilih" else null
    val priceError = AddGearValidator.validatePrice(price)
    val startError = if (startDay == null) "Wajib diisi" else null
    val endError = when {
        endDay == null -> "Wajib diisi"
        startDay != null && endDay!! < startDay!! -> "Tanggal akhir sebelum mulai"
        else -> null
    }
    val locationError = AddGearValidator.validateLocation(location)

    val context = LocalContext.current
    val captureCurrentLocation = {
        onStartLocationCapture()
        getLocation(
            context,
            onSuccess = { gps ->
                onLocationCaptured(gps)
                location = nearestAreaName(gps).ifEmpty { location }
            },
            onError = onLocationCaptureFailed
        )
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) {
            captureCurrentLocation()
        } else {
            onLocationCaptureFailed("Izin lokasi belum diberikan")
        }
    }
    val onUseCurrentLocation = {
        val hasPermission = LOCATION_PERMISSIONS.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (hasPermission) {
            captureCurrentLocation()
        } else {
            locationPermissionLauncher.launch(LOCATION_PERMISSIONS)
        }
    }

    val specsValid = specs.isNotEmpty() && specs.all { it.name.isNotBlank() && it.desc.isNotBlank() }
    val accessoriesValid = accessories.isNotEmpty() && accessories.all { it.isNotBlank() }

    val stepValid = when (step) {
        1 -> photoError == null && nameError == null && categoryError == null && summaryError == null
        2 -> specsValid && accessoriesValid && conditionError == null
        3 -> priceError == null && startError == null && endError == null && locationError == null
        else -> true
    }

    val goBack = {
        attempted = false
        if (step > 1) step-- else onBack()
    }

    BackHandler(enabled = step > 1) { goBack() }

    ScaffoldContent(
        step = step,
        onBack = { goBack() },
        modifier = modifier
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                when (step) {
                    1 -> Step1Info(
                        imageUris = imageUris,
                        onAddPhoto = { imageLauncher.launch(arrayOf("image/*")) },
                        name = name,
                        onNameChange = { name = it },
                        category = category,
                        onCategoryChange = { categoryName = it.name },
                        summary = summary,
                        onSummaryChange = { summary = it },
                        attempted = attempted,
                        photoError = photoError,
                        nameError = nameError,
                        categoryError = categoryError,
                        summaryError = summaryError
                    )
                    2 -> Step2Detail(
                        specs = specs,
                        accessories = accessories,
                        condition = condition,
                        onConditionChange = { condition = it },
                        attempted = attempted,
                        specsEmptyError = specsEmptyError,
                        accessoriesEmptyError = accessoriesEmptyError,
                        conditionError = conditionError
                    )
                    3 -> Step3Price(
                        price = price,
                        onPriceChange = { price = it },
                        category = category,
                        startDay = startDay,
                        endDay = endDay,
                        location = location,
                        attempted = attempted,
                        priceError = priceError,
                        startError = startError,
                        endError = endError,
                        locationError = locationError,
                        coordinates = uiState.capturedLocation,
                        isCapturingLocation = uiState.isCapturingLocation,
                        captureError = uiState.locationError,
                        onPickStart = { datePickerTarget = 1 },
                        onPickEnd = { datePickerTarget = 2 },
                        onPickLocation = { showLocationSheet = true },
                        onUseCurrentLocation = onUseCurrentLocation
                    )
                    4 -> Step4Review(
                        imageUris = imageUris,
                        name = name,
                        category = category,
                        price = price,
                        summary = summary,
                        summaryExpanded = summaryExpanded,
                        onToggleSummary = { summaryExpanded = !summaryExpanded },
                        startDay = startDay,
                        endDay = endDay,
                        location = location,
                        condition = condition,
                        specs = specs,
                        accessories = accessories
                    )
                }

                uiState.publishError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(4.dp))
            }

            Button(
                onClick = {
                    if (step < 4) {
                        if (stepValid) {
                            attempted = false
                            step++
                        } else {
                            attempted = true
                        }
                    } else {
                        val validCategory = category ?: GearCategory.KAMERA
                        onPublish(
                            name.trim(),
                            validCategory,
                            price.toInt(),
                            ownerName,
                            location.orEmpty(),
                            summary.trim(),
                            specs.filter { it.name.isNotBlank() }.map { "${it.name}: ${it.desc}" },
                            accessories.filter { it.isNotBlank() },
                            LocalDate.ofEpochDay(startDay ?: today),
                            LocalDate.ofEpochDay(endDay ?: today),
                            imageUris.toList()
                        )
                    }
                },
                enabled = !uiState.isPublishing,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .height(52.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    disabledContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                    disabledContentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                if (uiState.isPublishing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onSecondary, strokeWidth = 2.dp)
                        Text("Menyimpan...")
                    }
                } else {
                    Text(if (step == 4) "Simpan dan tampilkan" else "Lanjut", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (datePickerTarget != 0) {
        GearDatePickerDialog(
            isStart = datePickerTarget == 1,
            startDay = startDay,
            endDay = endDay,
            today = today,
            onDismiss = { datePickerTarget = 0 },
            onStartPicked = {
                startDay = it
                if (endDay != null && endDay!! < it) endDay = null
            },
            onEndPicked = { endDay = it }
        )
    }

    if (showLocationSheet) {
        LocationSheet(
            selected = location,
            onSelect = {
                if (it != location) onClearCapturedLocation()
                location = it
                showLocationSheet = false
            },
            onDismiss = { showLocationSheet = false }
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun AddGearScreenPreview() {
    GearHubTheme {
        AddGearScreen(
            uiState = AddGearUiState(),
            ownerName = "Jane Doe",
            isVerified = true,
            onUnverifiedClick = {},
            onBack = {},
            onPublish = { _, _, _, _, _, _, _, _, _, _, _ -> },
            onConsumePublished = {},
            onPublished = {},
            onStartLocationCapture = {},
            onLocationCaptured = {},
            onClearCapturedLocation = {},
            onLocationCaptureFailed = {}
        )
    }
}
