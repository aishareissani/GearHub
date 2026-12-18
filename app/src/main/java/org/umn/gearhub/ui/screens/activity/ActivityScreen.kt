package org.umn.gearhub.ui.screens.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.umn.gearhub.data.model.DepositStatus
import org.umn.gearhub.data.model.OwnerReview
import org.umn.gearhub.util.OwnerEarnings
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.data.model.Rental
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.navigation.Routes
import org.umn.gearhub.ui.components.GearHubRefreshBox
import org.umn.gearhub.ui.components.RefreshableEmptyState
import org.umn.gearhub.ui.components.EmptyStateView
import org.umn.gearhub.ui.components.QrCodeImage
import org.umn.gearhub.ui.components.RentalCardSkeleton
import org.umn.gearhub.ui.components.SyncStatusChip
import org.umn.gearhub.ui.components.isStillLoading
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.BadgeTone
import org.umn.gearhub.util.PickupPinPolicy
import org.umn.gearhub.util.formatDateRange
import org.umn.gearhub.util.PriceCalculator
import org.umn.gearhub.util.formatRupiah
import org.umn.gearhub.util.rentalBadge
import java.time.LocalDate

private enum class ActivityTab(val label: String) {
    SEMUA("Semua"),
    AKTIF("Aktif"),
    MENUNGGU("Menunggu"),
    SELESAI("Selesai"),
    DISEWAKAN("Disewakan")
}

@Composable
fun ActivityScreen(
    uiState: ActivityUiState,
    onRentalClick: (gearId: Int) -> Unit,
    onConditionClick: (rentalId: Int) -> Unit,
    onCancelRental: (rentalId: Int) -> Unit,
    onReturnRental: (rentalId: Int) -> Unit,
    onClearMessages: () -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier,
    isVerified: Boolean = true,
    onStartVerification: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onIncomingSeen: () -> Unit = {},
    onReviewReturn: (clientId: String, approve: Boolean, note: String?) -> Unit = { _, _, _ -> },
    onResolveDispute: (clientId: String, refundAmount: Int, note: String?) -> Unit = { _, _, _ -> },
    onSubmitReview: (rentalClientId: String, rating: Int, body: String) -> Unit = { _, _, _ -> }
) {

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.feedbackMessage, uiState.errorMessage) {
        val message = uiState.errorMessage ?: uiState.feedbackMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onClearMessages()
        }
    }

    val tabs = ActivityTab.entries
    // KTM verification gates renting only, so an unverified owner lands on the tab they can use.
    var selectedTab by rememberSaveable {
        mutableIntStateOf(if (isVerified) 0 else ActivityTab.DISEWAKAN.ordinal)
    }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var pendingCancelRentalId by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingReturnRentalId by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingDisputeClientId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingApproveClientId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingApproveRefund by rememberSaveable { mutableStateOf(0) }
    var disputeNote by rememberSaveable { mutableStateOf("") }
    var pendingResolveClientId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReviewClientId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReviewIsOwner by rememberSaveable { mutableStateOf(false) }
    var resolveRefundAmount by rememberSaveable { mutableIntStateOf(50_000) }
    var resolveNote by rememberSaveable { mutableStateOf("") }
    val tab = tabs[selectedTab]

    val tabRentals = when (tab) {
        ActivityTab.SEMUA -> uiState.rentals
        ActivityTab.AKTIF -> uiState.rentals.filter { it.status == RentalStatus.BERLANGSUNG }
        ActivityTab.MENUNGGU -> uiState.rentals.filter { it.status == RentalStatus.MENUNGGU }
        ActivityTab.SELESAI -> uiState.rentals.filter {
            it.status == RentalStatus.SELESAI || it.status == RentalStatus.DIBATALKAN
        }
        ActivityTab.DISEWAKAN -> uiState.incomingRentals
    }
    val isOwnerTab = tab == ActivityTab.DISEWAKAN
    LaunchedEffect(isOwnerTab, uiState.incomingRentals) {
        if (isOwnerTab) onIncomingSeen()
    }
    val rentals = if (query.isBlank()) {
        tabRentals
    } else {
        tabRentals.filter { rental ->
            val gear = uiState.gearsById[rental.gearId]
            gear != null && (
                gear.name.contains(query, ignoreCase = true) ||
                    gear.ownerName.contains(query, ignoreCase = true)
                )
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Aktivitas",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                SyncStatusChip(state = uiState.syncState)
                IconButton(onClick = {
                    if (searchActive) query = ""
                    searchActive = !searchActive
                }) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Cari",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            if (searchActive) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Cari gear atau pemilik") },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onBackground
            ) {
                tabs.forEachIndexed { index, item ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        selectedContentColor = MaterialTheme.colorScheme.onBackground,
                        unselectedContentColor = MaterialTheme.colorScheme.outline,
                        text = {
                            val newCount = if (item == ActivityTab.DISEWAKAN) uiState.newIncomingCount else 0
                            BadgedBox(
                                badge = { if (newCount > 0) Badge { Text(newCount.toString()) } }
                            ) {
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    )
                }
            }
            GearHubRefreshBox(
                syncState = uiState.syncState,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            ) {
                if (!isVerified && !isOwnerTab) {
                    KtmVerificationGate(onStartVerification = onStartVerification, onBottomNav = onBottomNav)
                } else if (!isOwnerTab && uiState.rentals.isEmpty() && isStillLoading(uiState.isLoading, uiState.syncState)) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        repeat(SKELETON_RENTAL_COUNT) { RentalCardSkeleton() }
                    }
                } else if (rentals.isEmpty() && isOwnerTab) {
                    RefreshableEmptyState {
                        EmptyStateView(
                            title = emptyMessage(tab),
                            subtitle = uiState.incomingError
                                ?: "Saat orang lain menyewa gear kamu, sewanya muncul di sini. Tarik ke bawah untuk memuat ulang.",
                            icon = Icons.AutoMirrored.Outlined.EventNote
                        )
                    }
                } else if (rentals.isEmpty()) {
                    RefreshableEmptyState {
                        EmptyStateView(
                            title = emptyMessage(tab),
                            subtitle = "Sewa gear yang kamu butuhkan dan pantau statusnya di sini.",
                            icon = Icons.AutoMirrored.Outlined.EventNote,
                            actionLabel = "Cari gear",
                            onAction = { onBottomNav(Routes.SEARCH) }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (isOwnerTab) {
                            item(key = "owner_earnings") { OwnerEarningsCard(uiState.ownerEarnings) }
                        }
                        items(rentals, key = { it.clientId.ifBlank { it.id.toString() } }) { rental ->
                            val gear = uiState.gearsById[rental.gearId]
                            if (gear != null) {
                                Box(Modifier.animateItem()) {
                                    RentalCard(
                                        rental = rental,
                                        gear = gear,
                                        total = if (isOwnerTab) uiState.ownerEarningFor(rental) else uiState.totalFor(rental),
                                        isOwnerView = isOwnerTab,
                                        onClick = { onRentalClick(rental.gearId) },
                                        onConditionClick = { onConditionClick(rental.id) },
                                        onCancelClick = { pendingCancelRentalId = rental.id },
                                        onReturnClick = { pendingReturnRentalId = rental.id },
                                        onApproveReturnClick = {
                                            pendingApproveRefund = (rental.depositRefundAmount ?: PriceCalculator.DEPOSIT)
                                                .coerceIn(0, PriceCalculator.DEPOSIT)
                                            pendingApproveClientId = rental.clientId
                                        },
                                        onDisputeReturnClick = {
                                            disputeNote = ""
                                            pendingDisputeClientId = rental.clientId
                                        },
                                        onResolveDisputeClick = {
                                            resolveRefundAmount = 50_000
                                            resolveNote = ""
                                            pendingResolveClientId = rental.clientId
                                        },
                                        canReview = uiState.canReview(rental),
                                        onWriteReviewClick = {
                                            pendingReviewIsOwner = isOwnerTab
                                            pendingReviewClientId = rental.clientId
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingCancelRentalId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingCancelRentalId = null },
            title = { Text("Batalkan sewa?") },
            text = { Text("Status sewa akan diubah menjadi Dibatalkan dan tanggal booking akan dilepas.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCancelRental(id)
                        pendingCancelRentalId = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Batalkan") }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelRentalId = null }) { Text("Kembali") }
            }
        )
    }

    pendingApproveClientId?.let { clientId ->
        val compensation = PriceCalculator.DEPOSIT - pendingApproveRefund
        AlertDialog(
            onDismissRequest = { pendingApproveClientId = null },
            title = { Text("Setujui pengembalian?") },
            text = {
                Text(
                    buildString {
                        append("Deposit ${formatRupiah(pendingApproveRefund)} dikembalikan ke penyewa")
                        if (compensation > 0) append(" dan ${formatRupiah(compensation)} masuk sebagai kompensasimu")
                        append(". Pendapatan sewa langsung cair ke Saldo GearHub. Keputusan ini tidak bisa dibatalkan.")
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReviewReturn(clientId, true, null)
                        pendingApproveClientId = null
                    }
                ) { Text("Setujui") }
            },
            dismissButton = {
                TextButton(onClick = { pendingApproveClientId = null }) { Text("Cek dulu") }
            }
        )
    }

    pendingDisputeClientId?.let { clientId ->
        AlertDialog(
            onDismissRequest = { pendingDisputeClientId = null },
            title = { Text("Sanggah laporan pengembalian?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Deposit penyewa akan ditandai sengketa. Jelaskan kondisi gear yang kamu terima.")
                    OutlinedTextField(
                        value = disputeNote,
                        onValueChange = { disputeNote = it },
                        placeholder = { Text("Contoh: lensa tergores, tutup lensa hilang") },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReviewReturn(clientId, false, disputeNote)
                        pendingDisputeClientId = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Sanggah") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisputeClientId = null }) { Text("Batal") }
            }
        )
    }

    pendingReviewClientId?.let { clientId ->
        ReviewDialog(
            isOwnerReview = pendingReviewIsOwner,
            onDismiss = { pendingReviewClientId = null },
            onSubmit = { rating, body ->
                onSubmitReview(clientId, rating, body)
                pendingReviewClientId = null
            }
        )
    }

    pendingResolveClientId?.let { clientId ->
        val options = listOf(
            100_000 to "Kembalikan penuh (${formatRupiah(100_000)})",
            50_000 to "Kembalikan sebagian (${formatRupiah(50_000)})",
            0 to "Tahan deposit penuh (${formatRupiah(0)})"
        )
        AlertDialog(
            onDismissRequest = { pendingResolveClientId = null },
            title = { Text("Selesaikan sengketa deposit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pilih nominal deposit yang dikembalikan ke penyewa sesuai kesepakatan akhir.")
                    options.forEach { (amount, label) ->
                        val selected = resolveRefundAmount == amount
                        Surface(
                            onClick = { resolveRefundAmount = amount },
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = resolveNote,
                        onValueChange = { resolveNote = it },
                        placeholder = { Text("Catatan penyelesaian (opsional)") },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResolveDispute(clientId, resolveRefundAmount, resolveNote)
                        pendingResolveClientId = null
                    }
                ) { Text("Selesaikan") }
            },
            dismissButton = {
                TextButton(onClick = { pendingResolveClientId = null }) { Text("Batal") }
            }
        )
    }

    pendingReturnRentalId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingReturnRentalId = null },
            title = { Text("Konfirmasi pengembalian?") },
            text = { Text("Tandai gear ini sudah dikembalikan sehingga status sewa menjadi Selesai.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReturnRental(id)
                        pendingReturnRentalId = null
                    }
                ) { Text("Konfirmasi") }
            },
            dismissButton = {
                TextButton(onClick = { pendingReturnRentalId = null }) { Text("Batal") }
            }
        )
    }
}

private const val SKELETON_RENTAL_COUNT = 3

private fun emptyMessage(tab: ActivityTab) = when (tab) {
    ActivityTab.SEMUA -> "Belum ada aktivitas sewa"
    ActivityTab.AKTIF -> "Belum ada sewa yang berlangsung"
    ActivityTab.MENUNGGU -> "Tidak ada sewa yang menunggu"
    ActivityTab.SELESAI -> "Belum ada sewa yang selesai"
    ActivityTab.DISEWAKAN -> "Gear kamu belum disewa"
}

@Composable
private fun RentalCard(
    rental: Rental,
    gear: Gear,
    total: Int,
    onClick: () -> Unit,
    onConditionClick: () -> Unit,
    onCancelClick: () -> Unit,
    onReturnClick: () -> Unit,
    isOwnerView: Boolean = false,
    onApproveReturnClick: () -> Unit = {},
    onDisputeReturnClick: () -> Unit = {},
    onResolveDisputeClick: () -> Unit = {},
    canReview: Boolean = false,
    onWriteReviewClick: () -> Unit = {}
) {
    val badge = rentalBadge(rental.status, rental.returnDate, LocalDate.now())
    val overdue = badge.tone == BadgeTone.OVERDUE
    val cancelled = rental.status == RentalStatus.DIBATALKAN
    val colors = MaterialTheme.colorScheme

    val statusLabel = when (rental.status) {
        RentalStatus.BERLANGSUNG -> if (overdue) "Terlambat" else "Sedang disewa"
        RentalStatus.MENUNGGU -> "Menunggu"
        RentalStatus.SELESAI -> when {
            isOwnerView && rental.ownerReview == OwnerReview.PENDING -> "Perlu konfirmasi"
            rental.ownerReview == OwnerReview.DISPUTED -> "Sengketa"
            else -> "Selesai"
        }
        RentalStatus.DIBATALKAN -> "Dibatalkan"
    }
    val statusColor = when {
        overdue || cancelled || rental.ownerReview == OwnerReview.DISPUTED -> colors.error
        else -> colors.primary
    }
    val subline = when (rental.status) {
        RentalStatus.BERLANGSUNG -> badge.text
        RentalStatus.MENUNGGU -> if (isOwnerView) "Menunggu diambil penyewa" else "Ambil gear lalu lakukan cek kondisi"
        RentalStatus.SELESAI -> when {
            isOwnerView && rental.ownerReview == OwnerReview.PENDING -> "Dikembalikan · menunggu konfirmasimu"
            isOwnerView && rental.ownerReview == OwnerReview.APPROVED -> "Dikembalikan · kamu konfirmasi"
            isOwnerView && rental.ownerReview == OwnerReview.DISPUTED -> "Dikembalikan · sengketa (belum selesai)"
            isOwnerView && rental.ownerReview == OwnerReview.RESOLVED ->
                rental.depositStatus?.let { "Sengketa selesai · ${it.label}" } ?: "Sengketa selesai"
            !isOwnerView && rental.ownerReview == OwnerReview.PENDING -> "Dikembalikan · menunggu konfirmasi pemilik"
            !isOwnerView && rental.ownerReview == OwnerReview.DISPUTED -> "Disanggah pemilik · Sengketa deposit"
            !isOwnerView && rental.ownerReview == OwnerReview.APPROVED ->
                rental.depositStatus?.let { "Dikonfirmasi pemilik · ${it.label}" } ?: "Dikonfirmasi pemilik"
            !isOwnerView && rental.ownerReview == OwnerReview.RESOLVED ->
                rental.depositStatus?.let { "Sengketa selesai · ${it.label}" } ?: "Sengketa selesai"
            else -> rental.depositStatus?.let { "Sudah dikembalikan · ${it.label}" } ?: "Sudah dikembalikan"
        }
        RentalStatus.DIBATALKAN -> rental.depositStatus?.let { "Sewa dibatalkan · ${it.label}" } ?: "Sewa dibatalkan"
    }
    val sublineColor = when {
        overdue || cancelled || rental.depositStatus == DepositStatus.DISPUTED -> colors.error
        rental.status == RentalStatus.SELESAI -> colors.outline
        else -> colors.onSurfaceVariant
    }
    val actionLabel = when (rental.status) {
        RentalStatus.MENUNGGU -> "Cek kondisi"
        RentalStatus.BERLANGSUNG -> "Kembalikan"
        RentalStatus.SELESAI, RentalStatus.DIBATALKAN -> "Sewa lagi"
    }
    var showDepositDetails by rememberSaveable(rental.clientId) { mutableStateOf(false) }
    var showConditionPhotos by rememberSaveable(rental.clientId) { mutableStateOf(false) }
    val hasConditionPhotos = isOwnerView && (rental.pickupPhotos.isNotEmpty() || rental.returnPhotos.isNotEmpty())
    if (showConditionPhotos) {
        ConditionPhotosDialog(
            pickupPhotos = rental.pickupPhotos,
            returnPhotos = rental.returnPhotos,
            onDismiss = { showConditionPhotos = false }
        )
    }
    if (showDepositDetails) {
        DepositDetailsDialog(
            status = rental.depositStatus,
            notes = rental.returnNotes.orEmpty(),
            onDismiss = { showDepositDetails = false }
        )
    }
    val actionContainer = if (rental.status == RentalStatus.MENUNGGU) colors.secondary else colors.surfaceVariant
    val actionContent = if (rental.status == RentalStatus.MENUNGGU) colors.onSecondary else colors.onSurface

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, colors.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isOwnerView) "Penyewa: ${rental.renterName ?: "pengguna lain"}" else gear.ownerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
            }
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    formatDateRange(rental.pickupDate, rental.returnDate),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.outline
                )
                if (rental.isPendingSync) {
                    Surface(
                        shape = PillShape,
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer
                    ) {
                        Text(
                            "Belum tersinkron",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            HorizontalDivider(
                color = colors.surfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(80.dp)
                        .background(colors.surfaceVariant, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    gear.imageRes?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = gear.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            gear.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            tint = colors.outline,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            subline,
                            style = MaterialTheme.typography.bodySmall,
                            color = sublineColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isOwnerView) "Pendapatan" else "Total",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            formatRupiah(total),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (isOwnerView && rental.status == RentalStatus.MENUNGGU && !rental.pickupCode.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colors.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, colors.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Kode serah-terima",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSecondaryContainer
                            )
                            Text(
                                "Berikan kode ini ke penyewa saat menyerahkan gear",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            PickupPinPolicy.formatForDisplay(rental.pickupCode),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSecondaryContainer
                        )
                    }
                }
                var showQr by rememberSaveable(rental.id) { mutableStateOf(false) }
                TextButton(onClick = { showQr = !showQr }) {
                    Text(if (showQr) "Sembunyikan QR" else "Tampilkan QR")
                }
                if (showQr) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        QrCodeImage(PickupPinPolicy.buildQrPayload(rental.id, rental.pickupCode))
                    }
                }
            }
            val hasOwnerActions = isOwnerView &&
                (rental.ownerReview == OwnerReview.PENDING || rental.ownerReview == OwnerReview.DISPUTED)
            if (!isOwnerView || !rental.returnNotes.isNullOrBlank() || hasConditionPhotos || hasOwnerActions || canReview) {
                HorizontalDivider(
                    color = colors.surfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                val hasInfoRow = !isOwnerView || hasConditionPhotos || !rental.returnNotes.isNullOrBlank()
                if (hasInfoRow) Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        8.dp,
                        if (isOwnerView) Alignment.Start else Alignment.End
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasConditionPhotos) {
                        TextButton(
                            onClick = { showConditionPhotos = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(
                                Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Foto kondisi", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (!rental.returnNotes.isNullOrBlank()) {
                        TextButton(
                            onClick = { showDepositDetails = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("Rincian deposit", style = MaterialTheme.typography.labelLarge)
                        }
                        if (!isOwnerView) Spacer(Modifier.weight(1f))
                    }
                    if (rental.status == RentalStatus.MENUNGGU && !isOwnerView) {
                        OutlinedButton(
                            onClick = onCancelClick,
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("Batalkan", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (!isOwnerView) FilledTonalButton(
                        onClick = {
                            when (rental.status) {
                                RentalStatus.MENUNGGU, RentalStatus.BERLANGSUNG -> onConditionClick()
                                RentalStatus.SELESAI, RentalStatus.DIBATALKAN -> onClick()
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = actionContainer,
                            contentColor = actionContent
                        ),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (hasOwnerActions) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (hasInfoRow) 12.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (rental.ownerReview == OwnerReview.PENDING) {
                            OutlinedButton(
                                onClick = onDisputeReturnClick,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Sanggah", style = MaterialTheme.typography.labelLarge)
                            }
                            FilledTonalButton(
                                onClick = onApproveReturnClick,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.secondary,
                                    contentColor = colors.onSecondary
                                ),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Setujui", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (rental.ownerReview == OwnerReview.DISPUTED) {
                            FilledTonalButton(
                                onClick = onResolveDisputeClick,
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.secondary,
                                    contentColor = colors.onSecondary
                                ),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Selesaikan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (canReview) {
                    OutlinedButton(
                        onClick = onWriteReviewClick,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (hasInfoRow || hasOwnerActions) 12.dp else 0.dp)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Outlined.StarOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isOwnerView) "Beri ulasan penyewa" else "Beri ulasan",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KtmVerificationGate(
    onStartVerification: () -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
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
}

@Composable
private fun ConditionPhotosDialog(
    pickupPhotos: List<String>,
    returnPhotos: List<String>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Foto kondisi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ConditionPhotoSection("Saat diambil", pickupPhotos)
                ConditionPhotoSection("Saat dikembalikan", returnPhotos)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun ConditionPhotoSection(title: String, photos: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (photos.isEmpty()) {
            Text(
                "Belum ada foto",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        photos.forEachIndexed { index, url ->
            AsyncImage(
                model = url,
                contentDescription = "$title, foto ${index + 1}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
                    .clip(MaterialTheme.shapes.medium)
            )
        }
    }
}

@Composable
private fun OwnerEarningsCard(earnings: OwnerEarnings) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Pendapatan dari gear kamu", style = MaterialTheme.typography.labelLarge)
            Text(
                formatRupiah(earnings.received),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                "${earnings.completedCount} sewa sudah cair · ${formatRupiah(earnings.upcoming)} menunggu sewa berjalan & konfirmasimu",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun DepositDetailsDialog(
    status: DepositStatus?,
    notes: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(status?.label ?: "Rincian deposit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                notes.split(". ").map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ActivityScreenPreview() {
    GearHubTheme {
        ActivityScreen(
            uiState = ActivityUiState(syncState = SyncIndicatorState.Synced),
            onRentalClick = {},
            onConditionClick = {},
            onCancelRental = {},
            onReturnRental = {},
            onClearMessages = {},
            onBottomNav = {}
        )
    }
}