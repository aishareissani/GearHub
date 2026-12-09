package org.umn.gearhub.ui.screens.profile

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.umn.gearhub.data.model.User
import org.umn.gearhub.data.model.WalletLedgerEntry
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.ui.components.SyncStatusChip
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.formatRupiah
import org.umn.gearhub.util.initialsOf

private val faqItems = listOf(
    "Bagaimana cara menyewa gear?" to
        "Pilih gear dari Beranda atau Pencarian, buka halaman detailnya, pilih tanggal pickup dan return, lalu ajukan sewa dan selesaikan pembayaran.",
    "Bagaimana cara menyewakan gear?" to
        "Buka menu Tambah gear, isi informasi, detail, dan harga gear kamu, lalu tinjau dan terbitkan. Fitur ini butuh akun yang sudah terverifikasi.",
    "Kenapa beberapa menu terkunci?" to
        "Tambah gear dan Aktivitas sewa baru bisa dipakai setelah akun terverifikasi dengan KTM.",
    "Bagaimana cara kerja mode offline?" to
        "Semua data gear dan sewa disimpan di perangkat (Room). Perubahan saat offline otomatis disinkronkan saat koneksi internet kembali."
)

@Composable
fun ProfileScreen(
    currentUser: User?,
    isVerified: Boolean,
    syncState: SyncIndicatorState,
    onUpdateDisplayName: suspend (String) -> Result<User>,
    onStartVerification: () -> Unit,
    onAddGear: () -> Unit,
    onMyGears: () -> Unit,
    onActivity: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    heldDeposit: Int = 0,
    walletBalance: Int = 250_000,
    onLoadLedger: suspend () -> Result<List<WalletLedgerEntry>> = { Result.success(emptyList()) }
) {
    val scope = rememberCoroutineScope()
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showEditProfile by rememberSaveable { mutableStateOf(false) }
    var showSyncInfo by rememberSaveable { mutableStateOf(false) }
    var showVerificationPrompt by rememberSaveable { mutableStateOf(false) }
    var showLedger by rememberSaveable { mutableStateOf(false) }
    var ledgerEntries by remember { mutableStateOf<List<WalletLedgerEntry>>(emptyList()) }
    var ledgerLoading by remember { mutableStateOf(false) }
    var ledgerError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showLedger) {
        if (showLedger) {
            ledgerLoading = true
            ledgerError = null
            onLoadLedger()
                .onSuccess { ledgerEntries = it }
                .onFailure { ledgerError = "Riwayat saldo belum tersedia (butuh koneksi internet)." }
            ledgerLoading = false
        }
    }

    val name = currentUser?.name ?: "Pengguna GearHub"

    if (showVerificationPrompt) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
                Icon(
                    Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(80.dp)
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
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = {
                        onStartVerification()
                        showVerificationPrompt = false
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        "Verifikasi sekarang",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { showVerificationPrompt = false }) {
                    Text(
                        "Kembali ke Beranda",
                        style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        return
    }

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Profil",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                SyncStatusChip(state = syncState, onClick = { showSyncInfo = true })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val base = MaterialTheme.colorScheme.secondary
                Box(
                    Modifier
                        .size(80.dp)
                        .background(
                            Brush.verticalGradient(listOf(base, lerp(base, MaterialTheme.colorScheme.onSurface, 0.35f))),
                            MaterialTheme.shapes.large
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        initialsOf(name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                }
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                currentUser?.email?.takeIf { it.isNotBlank() }?.let { email ->
                    Text(
                        email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = { showLedger = true },
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Saldo: ${formatRupiah(walletBalance)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Riwayat saldo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (heldDeposit > 0) {
                    Text(
                        "Deposit ditahan: ${formatRupiah(heldDeposit)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isVerified) {
                VerificationBanner(
                    onVerify = onStartVerification,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            SectionTitle("Akun")
            MenuGroup {
                MenuRow(
                    Icons.Outlined.ManageAccounts,
                    "Edit profil",
                    onClick = { showEditProfile = true }
                )
                MenuDivider()
                MenuRow(
                    Icons.Outlined.CloudSync,
                    "Status sinkronisasi",
                    onClick = { showSyncInfo = true }
                )
            }

            SectionTitle("Gear saya")
            MenuGroup {
                MenuRow(Icons.Outlined.Inventory2, "Gear saya", onClick = onMyGears)
                MenuDivider()
                MenuRow(
                    Icons.Outlined.Add, "Tambah gear",
                    onClick = { if (isVerified) onAddGear() else showVerificationPrompt = true },
                    locked = !isVerified
                )
            }

            SectionTitle("Aktivitas")
            MenuGroup {
                MenuRow(
                    Icons.Outlined.History, "Aktivitas sewa",
                    onClick = { if (isVerified) onActivity() else showVerificationPrompt = true },
                    locked = !isVerified
                )
            }

            SectionTitle("Bantuan")
            MenuGroup {
                MenuRow(
                    Icons.AutoMirrored.Outlined.HelpOutline, "Bantuan & FAQ",
                    onClick = { showHelp = true }
                )
            }

            Spacer(Modifier.height(16.dp))
            MenuGroup {
                MenuRow(
                    Icons.AutoMirrored.Filled.Logout, "Keluar",
                    onClick = { confirmLogout = true },
                    tint = MaterialTheme.colorScheme.error,
                    showChevron = false
                )
            }
            Spacer(Modifier.height(24.dp))
        }

    if (showEditProfile) {
        var nameInput by rememberSaveable(name) { mutableStateOf(name) }
        var saving by rememberSaveable { mutableStateOf(false) }
        var saveError by rememberSaveable { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!saving) showEditProfile = false },
            title = { Text("Edit profil") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = {
                            nameInput = it
                            saveError = null
                        },
                        label = { Text("Nama tampilan") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth()
                    )
                    saveError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        if (nameInput.isBlank()) {
                            saveError = "Nama tidak boleh kosong"
                            return@TextButton
                        }
                        saving = true
                        scope.launch {
                            onUpdateDisplayName(nameInput)
                                .onSuccess {
                                    saving = false
                                    showEditProfile = false
                                }
                                .onFailure { err ->
                                    saving = false
                                    saveError = err.message ?: "Gagal menyimpan perubahan nama"
                                }
                        }
                    }
                ) { Text(if (saving) "Menyimpan..." else "Simpan") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showEditProfile = false }) { Text("Batal") }
            }
        )
    }

    if (showSyncInfo) {
        val statusDescription = when (syncState) {
            SyncIndicatorState.Synced -> "Semua data lokal sudah tersinkron dengan server Supabase."
            is SyncIndicatorState.Syncing -> "Sedang menyinkronkan data (${syncState.pendingCount} perubahan tertunda)..."
            is SyncIndicatorState.Pending -> if (syncState.isOnline) {
                "Tersambung internet. ${syncState.count} perubahan sedang dijadwalkan untuk sinkronisasi otomatis."
            } else {
                "Perangkat sedang offline. ${syncState.count} perubahan tersimpan aman di perangkat dan akan otomatis disinkronkan saat koneksi kembali."
            }
            SyncIndicatorState.Offline -> "Perangkat sedang offline. Kamu tetap bisa melihat, menambah, mengubah, atau menghapus data."
            is SyncIndicatorState.Error -> syncState.message
        }
        AlertDialog(
            onDismissRequest = { showSyncInfo = false },
            title = { Text("Status sinkronisasi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SyncStatusChip(state = syncState)
                    Text(statusDescription, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Strategi konflik: Last-Write-Wins (updated_at) dengan UUID client_id agar tidak duplikat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSyncInfo = false }) { Text("Tutup") }
            }
        )
    }

    if (showLedger) {
        AlertDialog(
            onDismissRequest = { showLedger = false },
            title = { Text("Riwayat Saldo GearHub") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Saldo saat ini: ${formatRupiah(walletBalance)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    when {
                        ledgerLoading -> Text(
                            "Memuat riwayat transaksi...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ledgerError != null -> Text(
                            ledgerError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ledgerEntries.isEmpty() -> Text(
                            "Belum ada catatan transaksi di ledger server.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> {
                            ledgerEntries.forEachIndexed { idx, entry ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            entry.entryType.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        entry.note?.takeIf { it.isNotBlank() }?.let { note ->
                                            Text(
                                                note,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    val prefix = if (entry.amount >= 0) "+" else "-"
                                    val amountColor = if (entry.amount >= 0) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                    Text(
                                        "$prefix${formatRupiah(kotlin.math.abs(entry.amount))}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = amountColor
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLedger = false }) { Text("Tutup") }
            }
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Bantuan & FAQ") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    faqItems.forEachIndexed { index, (question, answer) ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        FaqItem(question, answer)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) { Text("Tutup") }
            }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Keluar dari akun?") },
            text = { Text("Kamu perlu login lagi untuk menyewa gear.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogout = false
                        onLogout()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Keluar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun FaqItem(question: String, answer: String) {
    var expanded by rememberSaveable(question) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                question,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null
            )
        }
        if (expanded) {
            Text(
                answer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun VerificationBanner(onVerify: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Akun belum terverifikasi",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Verifikasi KTM dulu supaya bisa ajukan sewa atau menyewakan gear.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    onClick = onVerify,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        "Verifikasi sekarang",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}

@Composable
private fun MenuGroup(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column { content() }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = true,
    locked: Boolean = false
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (locked) 0.4f else 1f)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
        if (locked) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Outlined.Lock,
                contentDescription = "Terkunci",
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProfileScreenUnverifiedPreview() {
    GearHubTheme {
        ProfileScreen(
            currentUser = User("Jane Doe", "jane.doe@student.umn.ac.id"),
            isVerified = false,
            syncState = SyncIndicatorState.Synced,
            onUpdateDisplayName = { Result.success(User(it, "jane.doe@student.umn.ac.id")) },
            onStartVerification = {},
            onAddGear = {}, onMyGears = {}, onActivity = {}, onLogout = {}
        )
    }
}