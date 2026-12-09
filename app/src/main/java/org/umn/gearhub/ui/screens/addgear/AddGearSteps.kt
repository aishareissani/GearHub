package org.umn.gearhub.ui.screens.addgear

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.umn.gearhub.data.model.GPSLocation
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.ui.components.CategoryChip
import org.umn.gearhub.util.formatDate
import org.umn.gearhub.util.formatRupiah
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Step1Info(
    imageUris: SnapshotStateList<Uri>,
    onAddPhoto: () -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    category: GearCategory?,
    onCategoryChange: (GearCategory) -> Unit,
    summary: String,
    onSummaryChange: (String) -> Unit,
    attempted: Boolean,
    photoError: String?,
    nameError: String?,
    categoryError: String?,
    summaryError: String?
) {
    FormSection("Foto barang") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(imageUris.toList()) { uri ->
                Box(Modifier.size(88.dp)) {
                    AsyncImage(
                        model = uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    )
                    Surface(
                        onClick = { imageUris.remove(uri) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(20.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Hapus foto",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(3.dp)
                        )
                    }
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .dashedBorder(if (attempted && photoError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline, 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onAddPhoto() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.outline)
                        Text("Tambah", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
        ErrorText(if (attempted) photoError else null)
    }

    FormSection("Nama barang") {
        FormField(
            value = name,
            onValueChange = onNameChange,
            placeholder = "Nama barang",
            error = if (attempted) nameError else null
        )
    }

    FormSection("Kategori") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GearCategory.entries.forEach { cat ->
                CategoryChip(cat.label, selected = category == cat, onClick = { onCategoryChange(cat) })
            }
        }
        ErrorText(if (attempted) categoryError else null)
    }

    FormSection("Ringkasan") {
        FormField(
            value = summary,
            onValueChange = onSummaryChange,
            placeholder = "Jelaskan kondisi dan kegunaan gear...",
            error = if (attempted) summaryError else null,
            singleLine = false,
            modifier = Modifier.height(128.dp)
        )
    }
}

@Composable
internal fun Step2Detail(
    specs: SnapshotStateList<SpecRow>,
    accessories: SnapshotStateList<String>,
    condition: String?,
    onConditionChange: (String) -> Unit,
    attempted: Boolean,
    specsEmptyError: String?,
    accessoriesEmptyError: String?,
    conditionError: String?
) {
    FormSection("Spesifikasi") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Nama spesifikasi",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Deskripsi",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(40.dp))
        }
        specs.forEachIndexed { index, spec ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                FormField(
                    value = spec.name,
                    onValueChange = { specs[index] = spec.copy(name = it) },
                    placeholder = "Nama",
                    error = if (attempted && spec.name.isBlank()) "Wajib diisi" else null,
                    modifier = Modifier.weight(1f)
                )
                FormField(
                    value = spec.desc,
                    onValueChange = { specs[index] = spec.copy(desc = it) },
                    placeholder = "Deskripsi",
                    error = if (attempted && spec.desc.isBlank()) "Wajib diisi" else null,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { specs.removeAt(index) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, "Hapus", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        DashedAddButton("Tambah spesifikasi") { specs.add(SpecRow("", "")) }
        ErrorText(if (attempted) specsEmptyError else null)
    }

    FormSection("Kelengkapan") {
        accessories.forEachIndexed { index, item ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                FormField(
                    value = item,
                    onValueChange = { accessories[index] = it },
                    placeholder = "Nama item",
                    error = if (attempted && item.isBlank()) "Wajib diisi" else null,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { accessories.removeAt(index) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, "Hapus", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        DashedAddButton("Tambah item") { accessories.add("") }
        ErrorText(if (attempted) accessoriesEmptyError else null)
    }

    FormSection("Kondisi") {
        Column {
            listOf("Sangat baik", "Baik").forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConditionChange(option) }
                ) {
                    RadioButton(selected = condition == option, onClick = { onConditionChange(option) })
                    Text(option, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        ErrorText(if (attempted) conditionError else null)
    }
}

@Composable
internal fun Step3Price(
    price: String,
    onPriceChange: (String) -> Unit,
    category: GearCategory?,
    startDay: Long?,
    endDay: Long?,
    location: String?,
    attempted: Boolean,
    priceError: String?,
    startError: String?,
    endError: String?,
    locationError: String?,
    coordinates: GPSLocation?,
    isCapturingLocation: Boolean,
    captureError: String?,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onPickLocation: () -> Unit,
    onUseCurrentLocation: () -> Unit
) {
    FormSection("Harga") {
        FormField(
            value = price,
            onValueChange = { onPriceChange(it.filter(Char::isDigit).take(8)) },
            placeholder = "Harga",
            error = if (attempted) priceError else null,
            keyboardType = KeyboardType.Number,
            prefix = { Text("Rp", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 8.dp)) },
            suffix = { Text("/hari", color = MaterialTheme.colorScheme.onSurface) }
        )
        Text(
            "Rata-rata kategori ${category?.label ?: "barang"}: Rp80rb–150rb/hari",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    FormSection("Ketersediaan") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PickerField(
                text = startDay?.let { formatDate(LocalDate.ofEpochDay(it)) },
                placeholder = "Tanggal mulai",
                leadingIcon = Icons.Default.CalendarToday,
                error = if (attempted) startError else null,
                onClick = { onPickStart() },
                modifier = Modifier.weight(1f)
            )
            PickerField(
                text = endDay?.let { formatDate(LocalDate.ofEpochDay(it)) },
                placeholder = "Tanggal akhir",
                leadingIcon = Icons.Default.CalendarToday,
                error = if (attempted) endError else null,
                onClick = { onPickEnd() },
                modifier = Modifier.weight(1f)
            )
        }
    }

    FormSection("Lokasi pengambilan") {
        PickerField(
            text = location,
            placeholder = "Lokasi pengambilan",
            leadingIcon = Icons.Default.LocationOn,
            trailingIcon = Icons.Default.KeyboardArrowDown,
            error = if (attempted) locationError else null,
            onClick = { onPickLocation() }
        )
        TextButton(onClick = onUseCurrentLocation, enabled = !isCapturingLocation) {
            if (isCapturingLocation) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Mengambil lokasi...")
            } else {
                Text("Gunakan lokasi saya saat ini")
            }
        }
        coordinates?.let { gps ->
            Text(
                "Koordinat: ${"%.5f".format(Locale.US, gps.latitude)}, " +
                    "${"%.5f".format(Locale.US, gps.longitude)} " +
                    "(±${"%.0f".format(Locale.US, gps.accuracy)} m)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ErrorText(captureError)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Step4Review(
    imageUris: List<Uri>,
    name: String,
    category: GearCategory?,
    price: String,
    summary: String,
    summaryExpanded: Boolean,
    onToggleSummary: () -> Unit,
    startDay: Long?,
    endDay: Long?,
    location: String?,
    condition: String?,
    specs: List<SpecRow>,
    accessories: List<String>
) {
    Text("Review", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (rowIndex in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0..1) {
                        val uri = imageUris.getOrNull(rowIndex * 2 + col)
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        ) {
                            if (uri != null) {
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
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name.trim(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(category?.label.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    formatRupiah(price.toIntOrNull() ?: 0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text("/hari", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    FormSection("Ringkasan") {
        OutlinedBox {
            Text(
                summary.trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (summaryExpanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (summaryExpanded) "Sembunyikan" else "Selengkapnya",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clickable { onToggleSummary() }
            )
        }
    }

    FormSection("Detail") {
        OutlinedBox {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewRow(
                    "Ketersediaan",
                    "${startDay?.let { formatDate(LocalDate.ofEpochDay(it)) }} - ${endDay?.let { formatDate(LocalDate.ofEpochDay(it)) }}"
                )
                ReviewRow("Lokasi pengambilan", location.orEmpty())
                ReviewRow("Kondisi", condition.orEmpty())
            }
        }
    }

    FormSection("Spesifikasi") {
        OutlinedBox {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                specs.filter { it.name.isNotBlank() }.forEach { ReviewRow(it.name, it.desc) }
            }
        }
    }

    FormSection("Kelengkapan") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            accessories.filter { it.isNotBlank() }.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        item,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}