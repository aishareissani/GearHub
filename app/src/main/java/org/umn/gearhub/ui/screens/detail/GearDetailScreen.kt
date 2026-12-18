package org.umn.gearhub.ui.screens.detail

import android.content.Intent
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.umn.gearhub.data.model.GPSLocation
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Review
import org.umn.gearhub.util.ReviewPolicy
import org.umn.gearhub.ui.animation.rememberGearPhotoRequest
import org.umn.gearhub.ui.animation.sharedGearImage
import org.umn.gearhub.ui.components.AvailabilityCalendarDialog
import org.umn.gearhub.ui.components.PrimaryButton
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.formatRupiah
import org.umn.gearhub.util.gearDistanceLabel
import org.umn.gearhub.util.initialsOf

private val tabs = listOf("Ringkasan", "Spesifikasi", "Kelengkapan")

@Composable
fun GearDetailScreen(
    uiState: GearDetailUiState,
    onBack: () -> Unit,
    onRentClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    userLocation: GPSLocation? = null,
    selectedLocation: String = "",
    isUsingGPS: Boolean = false,
    previewGear: Gear? = null,
    currentUserId: String? = null
) {
    // The tapped card's gear renders while the ViewModel loads, so the photo can morph in.
    val gear = uiState.gear ?: previewGear.takeIf { uiState.isLoading }
    if (gear == null && uiState.isLoading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (gear == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Gear tidak ditemukan", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onBack) { Text("Kembali") }
            }
        }
        return
    }

    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAvailability by remember { mutableStateOf(false) }

    val priceStyle = MaterialTheme.typography.headlineLarge.toSpanStyle()
    val perDayStyle = MaterialTheme.typography.bodyLarge.toSpanStyle()

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                val isOwnGear = currentUserId != null && gear.ownerId == currentUserId
                PrimaryButton(
                    text = if (isOwnGear) "Ini gear milikmu" else "Ajukan sewa",
                    onClick = { onRentClick(gear.id) },
                    enabled = !isOwnGear
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .verticalScroll(rememberScrollState())
        ) {
            ImageHeader(gear = gear, onBack = onBack)

            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(gear.name, style = MaterialTheme.typography.titleLarge)

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(priceStyle) {
                                append(formatRupiah(gear.pricePerDay))
                            }
                            withStyle(perDayStyle) {
                                append("/hari")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Default.Star, null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(ReviewPolicy.ratingLabel(gear.rating, gear.reviewCount), style = MaterialTheme.typography.titleMedium)
                }

                Text(
                    "Cek ketersediaan",
                    style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable { showAvailability = true }
                )
            }

            HorizontalDivider(
                Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                thickness = 2.dp
            )

            OwnerRow(
                gear = gear,
                userLocation = userLocation,
                selectedLocation = selectedLocation,
                isUsingGPS = isUsingGPS,
                onShare = {
                    val shareText = "Cek ${gear.name} di GearHub (${formatRupiah(gear.pricePerDay)}/hari, ${gear.location}) milik ${gear.ownerName}."
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, gear.name)
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, "Bagikan gear"))
                }
            )

            HorizontalDivider(
                Modifier.padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                thickness = 2.dp
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { index, label ->
                    DetailTab(label = label, selected = selectedTab == index) { selectedTab = index }
                }
            }

            val items = when (selectedTab) {
                0 -> gear.description
                1 -> gear.specs
                else -> gear.included
            }

            Column(
                Modifier
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items.forEach { BulletItem(it) }
            }

            HorizontalDivider(
                Modifier.padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                thickness = 2.dp
            )

            ReviewsSection(state = uiState.reviews)
        }
    }

    if (showAvailability) {
        AvailabilityCalendarDialog(
            gear = gear,
            bookings = uiState.bookings,
            onDismiss = { showAvailability = false }
        )
    }
}

@Composable
private fun ImageHeader(gear: Gear, onBack: () -> Unit) {
    val pageCount = gear.images.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val headerShape = MaterialTheme.shapes.large.copy(
        topStart = ZeroCornerSize,
        topEnd = ZeroCornerSize
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(350.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, headerShape)
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            gear.images.getOrNull(page)?.let { res ->
                AsyncImage(
                    model = if (page == 0) rememberGearPhotoRequest(res) else res,
                    contentDescription = gear.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 90.dp, vertical = 64.dp)
                        .then(if (page == 0) Modifier.sharedGearImage(gear.id) else Modifier)
                )
            }
        }

        Surface(
            onClick = onBack,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 8.dp, top = 8.dp)
                .size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
        }

        if (pageCount > 1) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(pageCount) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        Modifier
                            .size(width = 24.dp, height = 4.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                PillShape
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerRow(
    gear: Gear,
    userLocation: GPSLocation?,
    selectedLocation: String,
    isUsingGPS: Boolean,
    onShare: () -> Unit
) {
    val initials = initialsOf(gear.ownerName)
    val distanceLabel = gearDistanceLabel(gear, selectedLocation, userLocation, isUsingGPS)
    val distanceText = if (distanceLabel == "Di area ini") distanceLabel else "±$distanceLabel"

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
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
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(gear.ownerName, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "${gear.location} ($distanceText)",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        IconButton(onClick = onShare) {
            Icon(Icons.Outlined.Share, contentDescription = "Bagikan gear")
        }
    }
}

@Composable
private fun DetailTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ReviewsSection(state: GearReviewsState) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Ulasan", style = MaterialTheme.typography.titleMedium)
        when {
            state.isLoading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            state.errorMessage != null -> Text(
                state.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.reviews.isEmpty() -> Text(
                "Belum ada ulasan. Jadi penyewa pertama yang mengulas gear ini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> state.reviews.forEach { ReviewItem(it) }
        }
    }
}

@Composable
private fun ReviewItem(review: Review) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                review.authorName?.takeIf { it.isNotBlank() } ?: "Penyewa",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            ReviewPolicy.dateLabel(review.createdAt)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row {
            for (star in 1..5) {
                Icon(
                    Icons.Default.Star, null,
                    tint = if (star <= review.rating) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        review.body?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun BulletItem(text: String) {
    Row {
        Text("•", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}