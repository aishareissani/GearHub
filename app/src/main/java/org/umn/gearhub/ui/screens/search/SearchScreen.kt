package org.umn.gearhub.ui.screens.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.dummy.DummyLocations
import org.umn.gearhub.data.model.GPSLocation
import org.umn.gearhub.data.model.GearCategory
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.navigation.Routes
import org.umn.gearhub.ui.components.BottomNavBar
import org.umn.gearhub.ui.components.CategoryChip
import org.umn.gearhub.ui.components.EmptyStateView
import org.umn.gearhub.ui.components.GearCard
import org.umn.gearhub.ui.components.SyncStatusChip
import org.umn.gearhub.ui.theme.GearHubTheme
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.GearAvailabilityFilter
import org.umn.gearhub.util.GearSearchCriteria
import org.umn.gearhub.util.GearSearchEngine
import org.umn.gearhub.util.GearSortOption
import org.umn.gearhub.util.gearDistanceKm
import org.umn.gearhub.util.gearDistanceLabel
import java.time.LocalDate

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    selectedLocation: String,
    onLocationClick: () -> Unit,
    onGearClick: (Int) -> Unit,
    onBottomNav: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialCategory: String? = null,
    activeLocation: GPSLocation? = null,
    isUsingGPS: Boolean = false,
    isVerified: Boolean = true,
    onUnverifiedClick: () -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var today by remember { mutableStateOf(LocalDate.now()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                today = LocalDate.now()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategoryName by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }
    var sortOptionName by rememberSaveable { mutableStateOf(GearSortOption.NEAREST.name) }
    var maxPricePerDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var minRating by rememberSaveable { mutableStateOf<Double?>(null) }
    var availabilityName by rememberSaveable { mutableStateOf(GearAvailabilityFilter.ANY.name) }
    var customStartEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var customEndEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }

    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var showSortSheet by rememberSaveable { mutableStateOf(false) }

    val selectedCategory = GearCategory.entries.firstOrNull { it.name == selectedCategoryName }
    val sortBy = GearSortOption.entries.firstOrNull { it.name == sortOptionName } ?: GearSortOption.NEAREST
    val rawAvailability = GearAvailabilityFilter.entries.firstOrNull { it.name == availabilityName }
        ?: GearAvailabilityFilter.ANY
    val rawCustomStart = customStartEpochDay?.let(LocalDate::ofEpochDay)
    val rawCustomEnd = customEndEpochDay?.let(LocalDate::ofEpochDay)
    val isCustomDateExpired = rawAvailability == GearAvailabilityFilter.CUSTOM &&
        rawCustomStart != null &&
        rawCustomStart.isBefore(today)

    LaunchedEffect(isCustomDateExpired) {
        if (isCustomDateExpired) {
            availabilityName = GearAvailabilityFilter.ANY.name
            customStartEpochDay = null
            customEndEpochDay = null
        }
    }

    val availability = if (isCustomDateExpired) GearAvailabilityFilter.ANY else rawAvailability
    val customStartDate = if (isCustomDateExpired) null else rawCustomStart
    val customEndDate = if (isCustomDateExpired) null else rawCustomEnd

    val criteria = GearSearchCriteria(
        query = query,
        category = selectedCategory,
        sortBy = sortBy,
        maxPricePerDay = maxPricePerDay,
        minRating = minRating,
        availability = availability,
        customStartDate = customStartDate,
        customEndDate = customEndDate
    )

    fun applyCriteria(updated: GearSearchCriteria) {
        query = updated.query
        selectedCategoryName = updated.category?.name
        sortOptionName = updated.sortBy.name
        maxPricePerDay = updated.maxPricePerDay
        minRating = updated.minRating
        availabilityName = updated.availability.name
        customStartEpochDay = updated.customStartDate?.toEpochDay()
        customEndEpochDay = updated.customEndDate?.toEpochDay()
    }

    val results = remember(uiState.gears, uiState.bookings, criteria, activeLocation, today) {
        GearSearchEngine.filterAndSort(
            gears = uiState.gears,
            bookings = uiState.bookings,
            criteria = criteria,
            today = today,
            distanceKmOf = { gearDistanceKm(activeLocation, it) }
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            BottomNavBar(
                currentRoute = Routes.SEARCH,
                onNavigate = onBottomNav,
                isVerified = isVerified,
                onUnverifiedClick = onUnverifiedClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
        ) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Pencarian",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        SyncStatusChip(state = uiState.syncState)
                    }

                    Row(
                        modifier = Modifier.clickable(onClick = onLocationClick),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedLocation, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Ganti lokasi")
                    }
                }

                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    decorationBox = { innerTextField ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text(
                                        "Cari gear, spek, atau kelengkapan…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                                innerTextField()
                            }
                            if (query.isNotEmpty()) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Hapus",
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { query = "" }
                                )
                            }
                        }
                    }
                )
            }

            LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    CategoryChip(
                        label = "Semua",
                        selected = selectedCategory == null,
                        onClick = { selectedCategoryName = null }
                    )
                }
                items(GearCategory.entries) { category ->
                    CategoryChip(
                        label = category.label,
                        selected = selectedCategory == category,
                        onClick = { selectedCategoryName = category.name }
                    )
                }
            }

            FilterControlRow(
                criteria = criteria,
                onOpenFilter = { showFilterSheet = true },
                onOpenSort = { showSortSheet = true },
                onClearAvailability = {
                    availabilityName = GearAvailabilityFilter.ANY.name
                    customStartEpochDay = null
                    customEndEpochDay = null
                },
                onClearMaxPrice = { maxPricePerDay = null },
                onClearMinRating = { minRating = null }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (criteria.hasAnyActiveFilter) {
                        "${results.size} gear ditemukan"
                    } else {
                        "${results.size} gear tersedia"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (criteria.hasAnyActiveFilter) {
                    Text(
                        text = "Reset semua",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { applyCriteria(criteria.resetAll()) }
                    )
                }
            }

            if (results.isEmpty()) {
                if (criteria.hasAnyActiveFilter) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SearchOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Gear tidak ditemukan",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (criteria.activeSheetFilterCount > 0) {
                                    "Coba longgarkan filter harga, rating, atau tanggal sewa"
                                } else {
                                    "Coba kata kunci atau kategori lain"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = { applyCriteria(criteria.resetAll()) },
                                shape = PillShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Text(
                                    text = "Reset semua filter",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                } else {
                    EmptyStateView(
                        title = "Gear tidak ditemukan",
                        subtitle = "Coba kata kunci atau kategori lain",
                        icon = Icons.Outlined.SearchOff
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(results, key = { it.gear.clientId.ifBlank { it.gear.id.toString() } }) { item ->
                        GearCard(
                            gear = item.gear,
                            onClick = { onGearClick(item.gear.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(),
                            distanceLabel = gearDistanceLabel(
                                gear = item.gear,
                                selectedLocation = selectedLocation,
                                activeLocation = activeLocation,
                                isUsingGPS = isUsingGPS
                            ),
                            matchHint = item.matchHint
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        SearchFilterSheet(
            currentCriteria = criteria,
            gears = uiState.gears,
            bookings = uiState.bookings,
            today = today,
            onApply = { updated ->
                applyCriteria(updated)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    if (showSortSheet) {
        SearchSortSheet(
            selectedSort = sortBy,
            onSelectSort = { option ->
                sortOptionName = option.name
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
private fun FilterControlRow(
    criteria: GearSearchCriteria,
    onOpenFilter: () -> Unit,
    onOpenSort: () -> Unit,
    onClearAvailability: () -> Unit,
    onClearMaxPrice: () -> Unit,
    onClearMinRating: () -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            ControlPill(
                label = "Filter",
                icon = Icons.Default.Tune,
                active = criteria.activeSheetFilterCount > 0,
                badgeCount = criteria.activeSheetFilterCount,
                onClick = onOpenFilter
            )
        }
        item {
            ControlPill(
                label = criteria.sortBy.label,
                icon = Icons.Default.SwapVert,
                active = criteria.sortBy != GearSortOption.NEAREST,
                showDropdownArrow = true,
                onClick = onOpenSort
            )
        }
        if (criteria.hasActiveAvailability) {
            val availabilityLabel = when (criteria.availability) {
                GearAvailabilityFilter.CUSTOM ->
                    customDateLabel(criteria.customStartDate, criteria.customEndDate)
                        ?: criteria.availability.label
                else -> criteria.availability.label
            }
            item {
                ActiveFilterTag(
                    label = availabilityLabel,
                    onRemove = onClearAvailability
                )
            }
        }
        criteria.maxPricePerDay?.let { maxPrice ->
            item {
                ActiveFilterTag(
                    label = "≤ ${formatShortRupiah(maxPrice)}",
                    onRemove = onClearMaxPrice
                )
            }
        }
        criteria.minRating?.let { minRating ->
            item {
                ActiveFilterTag(
                    label = "★ ${minRating}+",
                    onRemove = onClearMinRating
                )
            }
        }
    }
}

@Composable
private fun ControlPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    badgeCount: Int = 0,
    showDropdownArrow: Boolean = false
) {
    val container = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }

    Surface(
        onClick = onClick,
        shape = PillShape,
        color = container,
        contentColor = content,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            if (showDropdownArrow) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveFilterTag(
    label: String,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onRemove,
        shape = PillShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Hapus filter $label",
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun SearchScreenPreview() {
    GearHubTheme {
        SearchScreen(
            uiState = SearchUiState(syncState = SyncIndicatorState.Synced),
            selectedLocation = DummyLocations.DEFAULT,
            onLocationClick = {},
            onGearClick = {},
            onBottomNav = {}
        )
    }
}
