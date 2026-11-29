package org.umn.gearhub.ui.screens.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.repository.GearRepository
import org.umn.gearhub.data.repository.RentalRepository
import org.umn.gearhub.navigation.Routes
import org.umn.gearhub.ui.components.BottomNavBar
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.BadgeTone
import org.umn.gearhub.util.formatDateRange
import org.umn.gearhub.util.formatRupiah
import org.umn.gearhub.util.rentalBadge
import java.time.LocalDate
import androidx.compose.foundation.layout.navigationBarsPadding

private val tabLabels = listOf("Semua", "Aktif", "Menunggu", "Selesai")

@Composable
fun ActivityScreen(
    onRentalClick: (gearId: Int) -> Unit,
    onConditionClick: (rentalId: Int) -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier,
    isVerified: Boolean = true,
    onStartVerification: () -> Unit = {}
) {
    if (!isVerified) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .navigationBarsPadding()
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
                onClick = onStartVerification,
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
            TextButton(onClick = { onBottomNav(Routes.HOME) }) {
                Text(
                    "Kembali ke Beranda",
                    style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    // ... sisanya (selectedTab, rentals, Scaffold, dst.) tidak berubah

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val rentals = when (selectedTab) {
        1 -> RentalRepository.byStatus(RentalStatus.BERLANGSUNG)
        2 -> RentalRepository.byStatus(RentalStatus.MENUNGGU)
        3 -> RentalRepository.byStatus(RentalStatus.SELESAI)
        else -> RentalRepository.list
    }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            BottomNavBar(
                currentRoute = Routes.ACTIVITY,
                onNavigate = onBottomNav,
                isVerified = isVerified
            )
        }
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
        ) {
            Text(
                "Aktivitas",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp)
            )

            // Pill Filter Tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                items(tabLabels.size) { index ->
                    val selected = selectedTab == index
                    val container = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceVariant
                    val contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant

                    Surface(
                        onClick = { selectedTab = index },
                        shape = PillShape,
                        color = container,
                        contentColor = contentColor
                    ) {
                        Text(
                            text = tabLabels[index],
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (rentals.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (RentalRepository.loadFailed) "Gagal memuat riwayat sewa" else "Belum ada aktivitas sewa",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(rentals, key = { it.id }) { rental ->
                        RentalCard(
                            rental = rental,
                            onClick = { onRentalClick(rental.gearId) },
                            onConditionClick = { onConditionClick(rental.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RentalCard(
    rental: Rental,
    onClick: () -> Unit,
    onConditionClick: () -> Unit
) {
    val gear = GearRepository.getById(rental.gearId) ?: return

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Owner name & Status Badge
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    gear.ownerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(rental)
            }

            // Date Range
            Text(
                formatDateRange(rental.pickupDate, rental.returnDate),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Middle Row: Thumbnail & Gear Info
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(80.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    gear.imageRes?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = gear.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        gear.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val helperText = when (rental.status) {
                        RentalStatus.MENUNGGU -> "Ambil gear lalu lakukan cek kondisi"
                        RentalStatus.BERLANGSUNG -> "Sedang disewa"
                        RentalStatus.SELESAI -> "Sudah dikembalikan"
                    }
                    Text(
                        helperText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Bottom Row: Total Price & Action Button
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Total",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        formatRupiah(RentalRepository.total(rental)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                val buttonText = when (rental.status) {
                    RentalStatus.MENUNGGU -> "Cek kondisi"
                    RentalStatus.BERLANGSUNG -> "Kembalikan"
                    RentalStatus.SELESAI -> "Sewa lagi"
                }
                val buttonColor = when (rental.status) {
                    RentalStatus.MENUNGGU -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.primary
                }

                Button(
                    onClick = {
                        if (rental.status == RentalStatus.MENUNGGU) {
                            onConditionClick()
                        } else {
                            onClick()
                        }
                    },
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(buttonText, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(rental: Rental) {
    val badge = rentalBadge(rental.status, rental.returnDate, LocalDate.now())
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (badge.tone) {
        BadgeTone.ACTIVE -> colors.primaryContainer to colors.onPrimaryContainer
        BadgeTone.WAITING -> colors.secondaryContainer to colors.onSecondaryContainer
        BadgeTone.DONE -> colors.surfaceVariant to colors.onSurfaceVariant
        BadgeTone.OVERDUE -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.large) {
        Text(
            badge.text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ActivityScreenPreview() {
    GearHubTheme { ActivityScreen(onRentalClick = {}, onConditionClick = {}, onBottomNav = {}) }
}
