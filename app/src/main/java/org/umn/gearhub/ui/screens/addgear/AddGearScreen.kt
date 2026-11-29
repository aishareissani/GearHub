package org.umn.gearhub.ui.screens.addgear

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.remote.supabase
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.ui.components.CategoryChip
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.util.formatRupiah
import java.time.LocalDate

private data class SpecRow(var name: String, var desc: String)

@Composable
fun AddGearScreen(
    ownerName: String,
    isVerified: Boolean,
    onUnverifiedClick: () -> Unit,
    onBack: () -> Unit,
    onPublished: (gearId: Int) -> Unit,
    modifier: Modifier = Modifier,
    onHome: () -> Unit = onBack
) {
    if (!isVerified) {
        UnverifiedContent(
            onVerifyClick = onUnverifiedClick,
            onBackHome = onHome,
            modifier = modifier
        )
    } else {
        AddGearWizard(
            ownerName = ownerName,
            onBack = onBack,
            onPublished = onPublished,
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
            tint = Color(0xFF1B3A63),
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
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFF5C542),
                contentColor = Color.Black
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

@Composable
private fun AddGearWizard(
    ownerName: String,
    onBack: () -> Unit,
    onPublished: (gearId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(1) } // 1, 2, 3, 4

    // Step 1 State
    val imageUris = remember { mutableStateListOf<Uri>() }
    var name by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var summary by rememberSaveable { mutableStateOf("") }

    // Step 2 State
    val specs = remember { mutableStateListOf(SpecRow("Wireless Technology", "Bluetooth"), SpecRow("Max Operating Range", "164' / 50 m")) }
    val accessories = remember { mutableStateListOf("Insta360 Mic Air RX", "Transmitter", "Charging Base") }
    var condition by rememberSaveable { mutableStateOf("Sangat baik") }

    // Step 3 State
    var price by rememberSaveable { mutableStateOf("") }
    var startDate by rememberSaveable { mutableStateOf("10 Oktober") }
    var endDate by rememberSaveable { mutableStateOf("20 Oktober") }
    var location by rememberSaveable { mutableStateOf("Alam Sutera") }

    // Publishing state
    var isPublishing by rememberSaveable { mutableStateOf(false) }
    var publishError by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) imageUris.add(uri)
    }

    val category = categoryName?.let { GearCategory.valueOf(it) }

    ScaffoldContent(
        step = step,
        onBack = { if (step > 1) step-- else onBack() },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            when (step) {
                1 -> {
                    // Step 1: Informasi gear
                    Text("Foto barang", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(imageUris) { uri ->
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { imageLauncher.launch(arrayOf("image/*")) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Tambah", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama barang") },
                        placeholder = { Text("Contoh: Insta360 Mic Air") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kategori", style = MaterialTheme.typography.titleSmall)
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GearCategory.entries.forEach { cat ->
                                CategoryChip(cat.label, selected = category == cat, onClick = { categoryName = cat.name })
                            }
                        }
                    }

                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("Ringkasan") },
                        placeholder = { Text("Jelaskan kondisi dan kegunaan gear...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                2 -> {
                    // Step 2: Detail gear
                    Text("Spesifikasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    specs.forEachIndexed { index, spec ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = spec.name,
                                onValueChange = { specs[index] = spec.copy(name = it) },
                                label = { Text("Nama spesifikasi") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = spec.desc,
                                onValueChange = { specs[index] = spec.copy(desc = it) },
                                label = { Text("Deskripsi") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            IconButton(onClick = { specs.removeAt(index) }) {
                                Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    TextButton(onClick = { specs.add(SpecRow("", "")) }) {
                        Text("+ Tambah spesifikasi")
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Kelengkapan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    accessories.forEachIndexed { index, item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = item,
                                onValueChange = { accessories[index] = it },
                                label = { Text("Nama item") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            IconButton(onClick = { accessories.removeAt(index) }) {
                                Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    TextButton(onClick = { accessories.add("") }) {
                        Text("+ Tambah item")
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Kondisi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { condition = "Sangat baik" }) {
                            RadioButton(selected = condition == "Sangat baik", onClick = { condition = "Sangat baik" })
                            Text("Sangat baik")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { condition = "Baik" }) {
                            RadioButton(selected = condition == "Baik", onClick = { condition = "Baik" })
                            Text("Baik")
                        }
                    }
                }
                3 -> {
                    // Step 3: Harga & Ketersediaan
                    Text("Harga", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter(Char::isDigit) },
                        label = { Text("Harga sewa per hari") },
                        placeholder = { Text("Rp 80000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Text("Rata-rata kategori: Rp 80rb–150rb/hari", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(Modifier.height(8.dp))
                    Text("Ketersediaan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Tanggal mulai") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("Tanggal akhir") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Lokasi pengambilan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Lokasi") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, null) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                4 -> {
                    // Step 4: Review
                    Text("Review", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(name.ifBlank { "Nama Gear" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(category?.label ?: "Kategori", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatRupiah(price.toIntOrNull() ?: 80000) + "/hari", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Text("Ringkasan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(summary.ifBlank { "Tidak ada ringkasan." }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Text("Detail", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReviewRow("Ketersediaan", "$startDate - $endDate")
                            ReviewRow("Lokasi pengambilan", location)
                            ReviewRow("Kondisi", condition)
                        }
                    }

                    Text("Spesifikasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    specs.forEach { spec ->
                        if (spec.name.isNotBlank()) {
                            ReviewRow(spec.name, spec.desc)
                        }
                    }

                    Text("Kelengkapan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        accessories.forEach { item ->
                            if (item.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                    Text(item, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }
            }

            publishError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (step < 4) {
                        step++
                    } else {
                        isPublishing = true
                        publishError = null
                        scope.launch {
                            runCatching {
                                val uploadedUrls = mutableListOf<String>()
                                for (uri in imageUris) {
                                    val bytes = context.contentResolver.openInputStream(uri)?.readBytes()
                                    if (bytes != null) {
                                        val fileName = "gear_${System.currentTimeMillis()}_${uploadedUrls.size}.jpg"
                                        supabase.storage.from("gears").upload(fileName, bytes)
                                        val url = supabase.storage.from("gears").publicUrl(fileName)
                                        uploadedUrls.add(url)
                                    }
                                }
                                if (uploadedUrls.isEmpty()) {
                                    uploadedUrls.add("https://images.unsplash.com/photo-1516035069371-29a1b244cc32?auto=format&fit=crop&w=800&q=80")
                                }

                                val validCategory = category ?: GearCategory.KAMERA
                                val gear = Gear(
                                    id = 0,
                                    name = name.ifBlank { "Gear Baru" },
                                    category = validCategory,
                                    pricePerDay = price.toIntOrNull() ?: 80000,
                                    rating = 0.0,
                                    reviewCount = 0,
                                    distanceKm = 0.5,
                                    ownerName = ownerName,
                                    location = location,
                                    description = listOf(summary.ifBlank { "Gear terawat dan berkualitas." }),
                                    specs = specs.filter { it.name.isNotBlank() }.map { "${it.name}: ${it.desc}" },
                                    included = accessories.filter { it.isNotBlank() },
                                    availableFrom = LocalDate.now(),
                                    availableUntil = LocalDate.now().plusMonths(2),
                                    images = uploadedUrls
                                )
                                GearRepository.add(gear)
                            }.onSuccess {
                                onPublished(it.id)
                            }.onFailure {
                                publishError = "Gagal mengupload foto atau menerbitkan gear."
                            }
                            isPublishing = false
                        }
                    }
                },
                enabled = !isPublishing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF5C542),
                    contentColor = Color.Black
                )
            ) {
                if (isPublishing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.Black, strokeWidth = 2.dp)
                        Text("Menyimpan ke Supabase...")
                    }
                } else {
                    Text(if (step == 4) "Simpan dan tampilkan" else "Lanjut", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ScaffoldContent(
    step: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .imePadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
            Text(
                "Tambah gear",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        HorizontalDivider(
            Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            thickness = 2.dp
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            WizardStep(1, step, "Informasi gear")
            HorizontalDivider(Modifier.weight(1f).padding(horizontal = 4.dp), thickness = 2.dp, color = MaterialTheme.colorScheme.surfaceVariant)
            WizardStep(2, step, "Detail gear")
            HorizontalDivider(Modifier.weight(1f).padding(horizontal = 4.dp), thickness = 2.dp, color = MaterialTheme.colorScheme.surfaceVariant)
            WizardStep(3, step, "Harga")
            HorizontalDivider(Modifier.weight(1f).padding(horizontal = 4.dp), thickness = 2.dp, color = MaterialTheme.colorScheme.surfaceVariant)
            WizardStep(4, step, "Review")
        }

        Box(Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
private fun WizardStep(stepNumber: Int, currentStep: Int, label: String) {
    val isDone = currentStep > stepNumber
    val isCurrent = currentStep == stepNumber
    val color = when {
        isDone -> Color(0xFF4CAF50)
        isCurrent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isDone || isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(shape = CircleShape, color = color, modifier = Modifier.size(28.dp)) {
            Box(contentAlignment = Alignment.Center) {
                if (isDone) {
                    Icon(Icons.Default.Check, null, tint = contentColor, modifier = Modifier.size(16.dp))
                } else {
                    Text(stepNumber.toString(), style = MaterialTheme.typography.labelMedium, color = contentColor, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun AddGearScreenPreview() {
    GearHubTheme {
        AddGearScreen(
            ownerName = "Jane Doe",
            isVerified = true,
            onUnverifiedClick = {},
            onBack = {},
            onPublished = {}
        )
    }
}
