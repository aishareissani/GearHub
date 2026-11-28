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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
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
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.initialsOf

@Composable
fun ProfileScreen(
    currentUser: User?,
    isVerified: Boolean,
    onVerifyChanged: (Boolean) -> Unit,
    onAddGear: () -> Unit,
    onActivity: () -> Unit,
    onLogout: () -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var showVerificationPrompt by rememberSaveable { mutableStateOf(false) }

    val name = currentUser?.name ?: "Jane Doe"

    if (showVerificationPrompt) {
        // Verification Required Screen (Image 3)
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
                    tint = Color(0xFF1A365D),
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
                        onVerifyChanged(true)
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
                .verticalScroll(rememberScrollState())
        ) {
            // Top Header & Profile Info
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Profil",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Start)
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(initialsOf(name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                // Demo toggle badge (Tap name or status to toggle verification state easily for presentation)
                Surface(
                    onClick = { onVerifyChanged(!isVerified) },
                    shape = PillShape,
                    color = if (isVerified) Color(0xFFE8F5E9) else Color(0xFFFFF8E1),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = if (isVerified) "✓ Akun Terverifikasi (Ketuk untuk ubah)" else "⚠ Belum Verifikasi (Ketuk untuk verif)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isVerified) Color(0xFF2E7D32) else Color(0xFFF57F17),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Unverified Warning Banner (Image 2)
            if (!isVerified) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Akun belum terverifikasi",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Verifikasi KTM dulu supaya bisa ajukan sewa atau menyewakan gear.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                onClick = { showVerificationPrompt = true },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondary
                            ) {
                                Text(
                                    "Verifikasi sekarang",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Section: Akun
                MenuSection("Akun") {
                    MenuRow(Icons.Default.Person, "Edit profil", onClick = {})
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow(Icons.Default.Settings, "Pengaturan", onClick = {})
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow(Icons.Default.Language, "Pilihan bahasa", onClick = {})
                }

                // Section: Gear saya
                MenuSection("Gear saya") {
                    MenuRow(
                        icon = Icons.Default.Add,
                        label = "Gear saya",
                        onClick = { if (isVerified) onAddGear() else showVerificationPrompt = true },
                        locked = !isVerified
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow(
                        icon = Icons.Default.Add,
                        label = "Tambah gear",
                        onClick = { if (isVerified) onAddGear() else showVerificationPrompt = true },
                        locked = !isVerified
                    )
                }

                // Section: Aktivitas
                MenuSection("Aktivitas") {
                    MenuRow(
                        icon = Icons.Default.History,
                        label = "Aktivitas sewa",
                        onClick = { if (isVerified) onActivity() else showVerificationPrompt = true },
                        locked = !isVerified
                    )
                }

                // Section: Bantuan
                MenuSection("Bantuan") {
                    MenuRow(Icons.Default.QuestionMark, "Bantuan & FAQ", onClick = {})
                }

                // Logout
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MenuRow(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        label = "Keluar",
                        onClick = { confirmLogout = true },
                        tint = MaterialTheme.colorScheme.error,
                        showChevron = false
                    )
                }
            }
        }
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
private fun MenuSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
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
    val rowAlpha = if (locked) 0.5f else 1f
    val currentTint = if (locked) MaterialTheme.colorScheme.outline else tint

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(rowAlpha)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = currentTint)
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = currentTint,
            modifier = Modifier.weight(1f)
        )
        if (locked) {
            Icon(
                Icons.Default.Lock,
                contentDescription = "Terkunci",
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        if (showChevron && !locked) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProfileScreenPreview() {
    GearHubTheme {
        ProfileScreen(
            currentUser = User("Jane Doe", "jane.doe@student.umn.ac.id"),
            isVerified = false,
            onVerifyChanged = {},
            onAddGear = {}, onActivity = {}, onLogout = {}, onBottomNav = {}
        )
    }
}
