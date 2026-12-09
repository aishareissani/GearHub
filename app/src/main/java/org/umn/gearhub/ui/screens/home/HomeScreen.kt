package org.umn.gearhub.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.umn.gearhub.R
import org.umn.gearhub.data.dummy.DummyLocations
import org.umn.gearhub.data.model.GPSLocation
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.model.User
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.navigation.Routes
import org.umn.gearhub.ui.components.GearHubRefreshBox
import org.umn.gearhub.ui.components.EmptyStateView
import org.umn.gearhub.ui.components.GearCard
import org.umn.gearhub.ui.components.GearCardSkeleton
import org.umn.gearhub.ui.components.SKELETON_CARD_COUNT
import org.umn.gearhub.ui.components.SyncStatusChip
import org.umn.gearhub.ui.components.isStillLoading
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.formatDateRange
import org.umn.gearhub.util.gearDistanceKm
import org.umn.gearhub.util.gearDistanceLabel
import org.umn.gearhub.util.initialsOf

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    selectedLocation: String,
    onLocationClick: () -> Unit,
    onGearClick: (Int) -> Unit,
    onSearchClick: () -> Unit,
    onCategoryClick: (GearCategory) -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier,
    currentUser: User? = null,
    activeLocation: GPSLocation? = null,
    isUsingGPS: Boolean = false,
    isVerified: Boolean = true,
    onRefresh: () -> Unit = {}
) {
    val nearby = remember(uiState.gears, selectedLocation, activeLocation) {
        uiState.gears
            .sortedBy { gearDistanceKm(activeLocation, it) }
            .take(6)
    }
    val categories = GearCategory.entries
    val sheetShape = MaterialTheme.shapes.large.copy(
        bottomStart = ZeroCornerSize,
        bottomEnd = ZeroCornerSize
    )
    val initials = currentUser?.let { initialsOf(it.name) } ?: "G"
    var showNotifications by rememberSaveable { mutableStateOf(false) }

    val activeRentals = remember(uiState.rentals) {
        uiState.rentals.filter {
            it.status == RentalStatus.MENUNGGU || it.status == RentalStatus.BERLANGSUNG
        }
    }

    GearHubRefreshBox(
        syncState = uiState.syncState,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.primary)
                .verticalScroll(rememberScrollState())
        ) {
                Box(Modifier.fillMaxWidth()) {
                    val yellow = MaterialTheme.colorScheme.secondary
                    Canvas(Modifier.matchParentSize().clipToBounds()) {
                        val w = size.width
                        val h = size.height

                        val bigRadius = w * 0.46f
                        val bigCenter = Offset(w * 0.92f, h * 0.10f)
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(yellow.copy(alpha = 0.55f), yellow.copy(alpha = 0f)),
                                start = Offset(bigCenter.x, bigCenter.y - bigRadius),
                                end = Offset(bigCenter.x, bigCenter.y + bigRadius)
                            ),
                            radius = bigRadius,
                            center = bigCenter
                        )

                        val smallRadius = w * 0.34f
                        val smallCenter = Offset(w * 0.06f, h * 0.62f)
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(yellow.copy(alpha = 0.55f), yellow.copy(alpha = 0f)),
                                start = Offset(smallCenter.x, smallCenter.y - smallRadius),
                                end = Offset(smallCenter.x, smallCenter.y + smallRadius)
                            ),
                            radius = smallRadius,
                            center = smallCenter
                        )
                    }

                    Column(
                        Modifier
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.LocationOn, null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clickable(onClick = onLocationClick)
                            ) {
                                Text(
                                    "Lokasi pencarian",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        selectedLocation,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Icon(
                                        Icons.Default.KeyboardArrowDown, "Ganti lokasi",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }

                            Surface(
                                onClick = { showNotifications = true },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.3f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Notifications, "Notifikasi",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Surface(
                                onClick = { onBottomNav(Routes.PROFILE) },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        initials,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            SyncStatusChip(state = uiState.syncState)
                        }

                        Surface(
                            onClick = onSearchClick,
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Search, null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Cari gear…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1.9f)) {
                                Text(
                                    "Punya ide, tapi belum punya gear?",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Temukan perlengkapan yang kamu butuhkan untuk project berikutnya.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = onSearchClick,
                                    shape = PillShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                ) { Text("Telusuri", style = MaterialTheme.typography.labelLarge) }
                            }
                            Spacer(Modifier.width(16.dp))
                            Image(
                                painter = painterResource(R.drawable.cat_kamera),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(130.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, sheetShape)
                        .padding(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Kategori", onArrowClick = onSearchClick)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(categories) { category ->
                                CategoryItem(
                                    category = category,
                                    onClick = { onCategoryClick(category) }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Terdekat untukmu", onArrowClick = onSearchClick)
                        if (nearby.isEmpty() && isStillLoading(uiState.isLoading, uiState.syncState)) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                userScrollEnabled = false
                            ) {
                                items(SKELETON_CARD_COUNT) {
                                    GearCardSkeleton(Modifier.width(168.dp))
                                }
                            }
                        } else if (nearby.isEmpty()) {
                            val offline = uiState.syncState == SyncIndicatorState.Offline
                            EmptyStateView(
                                title = if (offline) "Belum ada gear tersimpan" else "Belum ada gear di sekitarmu",
                                subtitle = if (offline) {
                                    "Hubungkan internet untuk sinkronisasi daftar gear."
                                } else {
                                    "Coba cari gear di semua lokasi."
                                },
                                icon = if (offline) Icons.Outlined.CloudOff else Icons.Outlined.TravelExplore,
                                actionLabel = if (offline) null else "Cari gear",
                                onAction = onSearchClick,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(nearby, key = { it.clientId.ifBlank { it.id.toString() } }) { gear ->
                                    GearCard(
                                        gear = gear,
                                        onClick = { onGearClick(gear.id) },
                                        modifier = Modifier.width(168.dp),
                                        distanceLabel = gearDistanceLabel(
                                            gear = gear,
                                            selectedLocation = selectedLocation,
                                            activeLocation = activeLocation,
                                            isUsingGPS = isUsingGPS
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

        if (showNotifications) {
            val gearMap = remember(uiState.gears) { uiState.gears.associateBy { it.id } }
            AlertDialog(
                onDismissRequest = { showNotifications = false },
                title = { Text("Notifikasi") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (val sync = uiState.syncState) {
                            is SyncIndicatorState.Pending -> Text(
                                "Ada ${sync.count} perubahan lokal menunggu sinkronisasi otomatis.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            is SyncIndicatorState.Error -> Text(
                                sync.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            SyncIndicatorState.Offline -> Text(
                                "Kamu sedang offline. Perubahan akan otomatis disinkronkan saat online.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            else -> Unit
                        }

                        if (activeRentals.isEmpty()) {
                            Text(
                                "Belum ada pengingat sewa aktif.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            activeRentals.take(5).forEachIndexed { index, rental ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                val gearName = gearMap[rental.gearId]?.name ?: "Gear #${rental.gearId}"
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(gearName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${rental.status.label} • ${formatDateRange(rental.pickupDate, rental.returnDate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (activeRentals.isNotEmpty() && isVerified) {
                        TextButton(
                            onClick = {
                                showNotifications = false
                                onBottomNav(Routes.ACTIVITY)
                            }
                        ) { Text("Lihat Aktivitas") }
                    }
                    TextButton(onClick = { showNotifications = false }) { Text("Tutup") }
                }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, onArrowClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onArrowClick) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Lihat semua")
        }
    }
}

@Composable
private fun CategoryItem(category: GearCategory, onClick: () -> Unit) {
    Column(
        modifier = Modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(width = 110.dp, height = 110.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(category.imageRes),
                contentDescription = category.label,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.width(64.dp)
            )
        }
        Text(category.label, style = MaterialTheme.typography.titleMedium)
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    GearHubTheme {
        HomeScreen(
            uiState = HomeUiState(syncState = SyncIndicatorState.Synced),
            selectedLocation = DummyLocations.DEFAULT,
            onLocationClick = {},
            onGearClick = {},
            onSearchClick = {},
            onCategoryClick = {},
            onBottomNav = {}
        )
    }
}
