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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import org.umn.gearhub.data.model.User
import org.umn.gearhub.navigation.Routes
import org.umn.gearhub.ui.components.BottomNavBar
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.util.initialsOf

private val faqItems = listOf(
    "Bagaimana cara menyewa gear?" to
            "Pilih gear dari Beranda atau Pencarian, buka halaman detailnya, pilih tanggal pickup dan return, lalu ajukan sewa dan selesaikan pembayaran.",
    "Bagaimana cara menyewakan gear?" to
            "Buka menu Tambah gear, isi informasi, detail, dan harga gear kamu, lalu tinjau dan terbitkan. Fitur ini butuh akun yang sudah terverifikasi.",
    "Kenapa beberapa menu terkunci?" to
            "Tambah gear dan Aktivitas sewa baru bisa dipakai setelah akun terverifikasi dengan KTM.",
    "Di mana saya bisa melihat status sewa?" to
            "Buka menu Aktivitas untuk melihat sewa yang sedang berlangsung, menunggu, dan yang sudah selesai."
)

@Composable
fun ProfileScreen(
    currentUser: User?,
    isVerified: Boolean,
    onStartVerification: () -> Unit,
    onAddGear: () -> Unit,
    onMyGears: () -> Unit,
    onActivity: () -> Unit,
    onLogout: () -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showVerificationPrompt by rememberSaveable { mutableStateOf(false) }

    val name = currentUser?.name ?: "Jane Doe"

    if (showVerificationPrompt) {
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
        }
        return
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            BottomNavBar(
                currentRoute = Routes.PROFILE,
                onNavigate = onBottomNav,
                isVerified = isVerified,
                onUnverifiedClick = { showVerificationPrompt = true }
            )
        }
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "Profil",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp)
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
            }

            if (!isVerified) {
                VerificationBanner(
                    onVerify = onStartVerification,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            SectionTitle("Akun")
            MenuGroup {
                MenuRow(Icons.Outlined.ManageAccounts, "Edit profil", onClick = {})
                MenuDivider()
                MenuRow(Icons.Outlined.Settings, "Pengaturan", onClick = {})
                MenuDivider()
                MenuRow(Icons.Outlined.Language, "Pilihan bahasa", onClick = {})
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
            onStartVerification = {},
            onAddGear = {}, onMyGears = {}, onActivity = {}, onLogout = {}, onBottomNav = {}
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProfileScreenVerifiedPreview() {
    GearHubTheme {
        ProfileScreen(
            currentUser = User("Jane Doe", "jane.doe@student.umn.ac.id"),
            isVerified = true,
            onStartVerification = {},
            onAddGear = {}, onMyGears = {}, onActivity = {}, onLogout = {}, onBottomNav = {}
        )
    }
}