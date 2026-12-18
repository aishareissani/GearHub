package org.umn.gearhub.ui.screens.condition

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.ui.components.PrimaryButton
import org.umn.gearhub.ui.screens.addgear.dashedBorder
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.util.DepositMessages
import org.umn.gearhub.util.DepositNotifier
import org.umn.gearhub.util.DepositPolicy
import org.umn.gearhub.util.DepositSettlement
import org.umn.gearhub.util.PickupPinPolicy
import org.umn.gearhub.util.ReturnCondition
import org.umn.gearhub.util.formatRupiah

@Composable
fun ConditionScreen(
    rentalId: Int,
    uiState: ConditionUiState,
    onBack: () -> Unit,
    onConfirmCondition: (List<Uri>, ReturnCondition, List<String>, String, String) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val includedItems = uiState.gear?.included ?: emptyList()

    var wasReturn by rememberSaveable(rentalId) { mutableStateOf(false) }

    var imageUriStrings by rememberSaveable(rentalId) { mutableStateOf(emptyList<String>()) }
    val imageUris = imageUriStrings.map { Uri.parse(it) }

    val isReturn = uiState.rental?.status == RentalStatus.BERLANGSUNG
    val requiresPickupPin = !isReturn && uiState.requiresPickupPin
    val coreItem = DepositPolicy.coreItem(includedItems)

    var checkedMap by rememberSaveable(rentalId, includedItems) {
        mutableStateOf(includedItems.associateWith { true })
    }
    var condition by rememberSaveable { mutableStateOf(ReturnCondition.GOOD) }
    var notes by rememberSaveable { mutableStateOf("") }
    var pickupCode by rememberSaveable(rentalId) { mutableStateOf("") }
    var qrError by rememberSaveable(rentalId) { mutableStateOf(false) }
    var qrScannedPin by rememberSaveable(rentalId) { mutableStateOf<String?>(null) }
    val qrScanned = qrScannedPin != null && qrScannedPin == pickupCode
    val missingItems = includedItems.filter { checkedMap[it] == false }
    val canConfirm = imageUris.isNotEmpty() && (!requiresPickupPin || PickupPinPolicy.isValidFormat(pickupCode))

    val submit = {
        wasReturn = isReturn
        onConfirmCondition(imageUris, condition, missingItems, notes, pickupCode)
    }
    val context = LocalContext.current
    val scanQr: () -> Unit = {
        val scanner = GmsBarcodeScanning.getClient(
            context,
            GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )
        scanner.startScan().addOnSuccessListener { barcode ->
            val pin = PickupPinPolicy.parseQrPayload(barcode.rawValue, uiState.rental?.id ?: rentalId)
            qrError = pin == null
            if (pin == null) {
                qrScannedPin = null
            } else {
                pickupCode = pin
                qrScannedPin = pin
            }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { submit() }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        imageUriStrings = (imageUriStrings + uris.map { it.toString() }).distinct().take(5)
    }

    if (uiState.isSuccess) {
        Scaffold(
            modifier = modifier,
            containerColor = MaterialTheme.colorScheme.surface
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Done,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    if (wasReturn) "Pengembalian berhasil dicatat" else "Kondisi awal tercatat",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    uiState.resultMessage ?: if (wasReturn) "Gear telah dikembalikan ke pemilik dan status sewa menjadi Selesai."
                    else "Sewa kamu sekarang berstatus Sedang disewa. Jangan lupa kembalikan sesuai jadwal.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                uiState.uploadWarning?.let { warning ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Semua transaksi ini simulasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        "Kembali ke Aktivitas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        return
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    uiState.errorMessage?.let { error ->
                        Text(
                            error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                    PrimaryButton(
                        text = if (isReturn) "Konfirmasi pengembalian" else "Konfirmasi kondisi",
                        onClick = {
                            if (isReturn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !DepositNotifier.canPost(context)
                            ) {
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                submit()
                            }
                        },
                        enabled = canConfirm,
                        isLoading = uiState.isUploading,
                        loadingText = ""
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
                Column {
                    Text(
                        "Cek kondisi",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isReturn) "Cek kelengkapan dan kondisi sebelum dikembalikan"
                        else "Pastikan kondisi gear sesuai sebelum dibawa",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(
                Modifier.padding(horizontal = 20.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Foto kondisi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .dashedBorder(MaterialTheme.colorScheme.outline, 12.dp)
                            .clickable { launcher.launch(arrayOf("image/*")) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (imageUris.isEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    "Tambahkan foto",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(imageUris) { uri ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                    ) {
                                        AsyncImage(
                                            model = uri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Kelengkapan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    if (includedItems.isEmpty()) {
                        Text(
                            "Tidak ada data kelengkapan khusus",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (isReturn) {
                            Text(
                                "Hapus centang pada item yang tidak dikembalikan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        includedItems.forEach { item ->
                            val isChecked = checkedMap[item] ?: true
                            CheckRow(
                                text = if (item == coreItem) "$item (item utama)" else item,
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    checkedMap = checkedMap + (item to checked)
                                }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Kondisi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    ReturnCondition.entries.forEach { option ->
                        ChoiceRow(
                            text = option.label,
                            hint = option.hint,
                            selected = condition == option,
                            onClick = { condition = option }
                        )
                    }
                }

                if (isReturn) {
                    DepositEstimateCard(
                        condition = condition,
                        settlement = DepositPolicy.settle(condition, includedItems, missingItems)
                    )
                }

                if (requiresPickupPin) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Kode serah-terima (6 digit)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (uiState.rental?.isPendingSync == true) {
                                "Sewa belum tersinkron ke server. Tunggu sebentar sampai kode 6 digit muncul di akun pemilik."
                            } else {
                                "Minta kode 6 digit dari pemilik saat serah-terima gear untuk membuktikan pengambilan dua arah."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = pickupCode,
                            onValueChange = { pickupCode = PickupPinPolicy.sanitizeInput(it) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            placeholder = { Text("Contoh: 482915") },
                            trailingIcon = if (qrScanned) {
                                {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Kode dari QR",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(onClick = scanQr, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (qrScanned) "Scan ulang QR" else "Scan QR")
                        }
                        if (qrScanned) {
                            QrScanSuccessBanner()
                        } else if (qrError) {
                            Text(
                                "QR tidak cocok dengan sewa ini",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Catatan (opsional)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        placeholder = {
                            Text(
                                "Ada sedikit goresan di bagian...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    hint: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioMark(selected = selected)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium
            )
            hint?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CheckRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Checkbox),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (checked) null else TextDecoration.LineThrough,
            color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DepositEstimateCard(
    condition: ReturnCondition,
    settlement: DepositSettlement
) {
    val disputed = settlement.status == DepositStatus.DISPUTED
    val colors = MaterialTheme.colorScheme
    val textColor = if (disputed) colors.onErrorContainer else colors.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (disputed) colors.errorContainer else colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Estimasi deposit",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (disputed) colors.onErrorContainer else colors.onSurface
            )
            DepositLine("Deposit ditahan sejak pembayaran", formatRupiah(settlement.deposit), disputed)
            DepositMessages.deductionBreakdown(condition, settlement).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall, color = textColor)
            }
            DepositLine("Potongan", "-${formatRupiah(settlement.deduction)}", disputed)
            HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))
            DepositLine("Kembali ke Saldo GearHub", formatRupiah(settlement.refund), disputed, emphasize = true)
            if (settlement.ownerWillContact) {
                Text(
                    if (disputed) "Status sewa akan masuk Sengketa. Pemilik akan menghubungi kamu."
                    else "Pemilik akan menghubungi kamu terkait kelengkapan yang kurang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor
                )
            }
        }
    }
}

@Composable
private fun DepositLine(label: String, value: String, onError: Boolean, emphasize: Boolean = false) {
    val color = if (onError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = color)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            color = color
        )
    }
}

@Composable
private fun RadioMark(selected: Boolean) {
    if (selected) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .size(16.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ConditionScreenPreview() {
    GearHubTheme {
        ConditionScreen(
            rentalId = 1,
            uiState = ConditionUiState(),
            onBack = {},
            onConfirmCondition = { _, _, _, _, _ -> },
            onConfirm = {}
        )
    }
}
@Composable
private fun QrScanSuccessBanner() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column {
            Text(
                "QR berhasil dipindai",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                "Kode serah-terima sudah terisi. Lanjutkan dengan tombol konfirmasi di bawah.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
