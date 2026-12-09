package org.umn.gearhub.ui.screens.mygears

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.ui.components.GearHubRefreshBox
import org.umn.gearhub.ui.components.RefreshableEmptyState
import org.umn.gearhub.ui.components.EmptyStateView
import org.umn.gearhub.ui.components.GearCard
import org.umn.gearhub.ui.components.GearHubHeader
import org.umn.gearhub.ui.components.PrimaryButton
import org.umn.gearhub.ui.theme.PillShape
import java.time.LocalDate

@Composable
fun MyGearsScreen(
    uiState: MyGearsUiState,
    onBack: () -> Unit,
    onGearClick: (Int) -> Unit,
    onAddGearClick: () -> Unit,
    onUpdateGear: (
        clientId: String,
        name: String,
        pricePerDay: Int,
        location: String,
        summary: String,
        availableFrom: LocalDate,
        availableUntil: LocalDate
    ) -> Unit,
    onDeleteGear: (clientId: String) -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var editingGear by remember { mutableStateOf<Gear?>(null) }
    var deletingGear by remember { mutableStateOf<Gear?>(null) }

    LaunchedEffect(uiState.feedbackMessage, uiState.errorMessage) {
        val message = uiState.errorMessage ?: uiState.feedbackMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onClearMessages()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                GearHubHeader(
                    title = "Gear Saya",
                    onBack = onBack,
                    syncState = uiState.syncState
                )
            }
        }
    ) { innerPadding ->
        GearHubRefreshBox(
            syncState = uiState.syncState,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (uiState.gears.isEmpty()) {
                RefreshableEmptyState(
                    Modifier
                        .padding(innerPadding)
                        .padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        EmptyStateView(
                            title = "Belum ada gear yang kamu sewakan",
                            subtitle = "Tambahkan gear kamu agar bisa disewa oleh pengguna lain.",
                            icon = Icons.Outlined.Inventory2
                        )
                        PrimaryButton(
                            text = "Tambah gear sekarang",
                            onClick = onAddGearClick
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(uiState.gears, key = { it.clientId.ifBlank { it.id.toString() } }) { gear ->
                        Column(
                            modifier = Modifier.animateItem(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GearCard(
                                gear = gear,
                                onClick = { onGearClick(gear.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (gear.isPendingSync) {
                                    Surface(
                                        shape = PillShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text("Belum tersinkron", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { editingGear = gear },
                                    shape = MaterialTheme.shapes.medium,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Edit", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = { deletingGear = gear },
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Hapus", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingGear?.let { gear ->
        EditGearDialog(
            gear = gear,
            onDismiss = { editingGear = null },
            onSave = { name, price, location, summary ->
                onUpdateGear(
                    gear.clientId,
                    name,
                    price,
                    location,
                    summary,
                    gear.availableFrom,
                    gear.availableUntil
                )
                editingGear = null
            }
        )
    }

    deletingGear?.let { gear ->
        AlertDialog(
            onDismissRequest = { deletingGear = null },
            title = { Text("Hapus gear?") },
            text = {
                Text("Gear \"${gear.name}\" akan dihapus dari daftar kamu. Jika sedang offline, penghapusan akan disinkronkan otomatis saat online.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGear(gear.clientId)
                        deletingGear = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingGear = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun EditGearDialog(
    gear: Gear,
    onDismiss: () -> Unit,
    onSave: (name: String, pricePerDay: Int, location: String, summary: String) -> Unit
) {
    var name by rememberSaveable(gear.clientId) { mutableStateOf(gear.name) }
    var priceText by rememberSaveable(gear.clientId) { mutableStateOf(gear.pricePerDay.toString()) }
    var location by rememberSaveable(gear.clientId) { mutableStateOf(gear.location) }
    var summary by rememberSaveable(gear.clientId) {
        mutableStateOf(gear.description.joinToString("\n"))
    }
    var error by rememberSaveable(gear.clientId) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit gear") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Nama gear") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = {
                        priceText = it.filter(Char::isDigit)
                        error = null
                    },
                    label = { Text("Harga per hari (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = {
                        location = it
                        error = null
                    },
                    label = { Text("Lokasi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Deskripsi singkat") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val price = priceText.toIntOrNull()
                    when {
                        name.isBlank() -> error = "Nama gear wajib diisi"
                        price == null || price <= 0 -> error = "Harga per hari harus lebih dari 0"
                        location.isBlank() -> error = "Lokasi wajib diisi"
                        else -> onSave(name.trim(), price, location.trim(), summary.trim())
                    }
                }
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
