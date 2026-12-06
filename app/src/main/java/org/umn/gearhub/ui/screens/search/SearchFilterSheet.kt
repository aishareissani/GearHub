package org.umn.gearhub.ui.screens.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.model.Booking
import org.umn.gearhub.data.model.Gear
import org.umn.gearhub.ui.theme.PillShape
import org.umn.gearhub.util.DateUtils
import org.umn.gearhub.util.GearAvailabilityFilter
import org.umn.gearhub.util.GearSearchCriteria
import org.umn.gearhub.util.GearSearchEngine
import org.umn.gearhub.util.GearSortOption
import org.umn.gearhub.util.formatDate
import org.umn.gearhub.util.formatDateRange
import org.umn.gearhub.util.formatRupiah
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

private val budgetPresets = listOf(100_000, 250_000, 500_000)
private val ratingOptions: List<Pair<Double?, String>> = listOf(
    null to "Semua",
    4.0 to "4.0+",
    4.5 to "4.5+"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchFilterSheet(
    currentCriteria: GearSearchCriteria,
    gears: List<Gear>,
    bookings: List<Booking>,
    today: LocalDate,
    onApply: (GearSearchCriteria) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftMaxPrice by rememberSaveable { mutableStateOf(currentCriteria.maxPricePerDay) }
    var draftMinRating by rememberSaveable { mutableStateOf(currentCriteria.minRating) }
    var draftAvailabilityName by rememberSaveable { mutableStateOf(currentCriteria.availability.name) }
    var draftCustomStartEpochDay by rememberSaveable {
        mutableStateOf(currentCriteria.customStartDate?.toEpochDay())
    }
    var draftCustomEndEpochDay by rememberSaveable {
        mutableStateOf(currentCriteria.customEndDate?.toEpochDay())
    }
    var showDateRangeDialog by rememberSaveable { mutableStateOf(false) }

    val draftAvailability = GearAvailabilityFilter.entries.firstOrNull { it.name == draftAvailabilityName }
        ?: GearAvailabilityFilter.ANY
    val draft = currentCriteria.copy(
        maxPricePerDay = draftMaxPrice,
        minRating = draftMinRating,
        availability = draftAvailability,
        customStartDate = draftCustomStartEpochDay?.let(LocalDate::ofEpochDay),
        customEndDate = draftCustomEndEpochDay?.let(LocalDate::ofEpochDay)
    )

    fun updateDraft(updated: GearSearchCriteria) {
        draftMaxPrice = updated.maxPricePerDay
        draftMinRating = updated.minRating
        draftAvailabilityName = updated.availability.name
        draftCustomStartEpochDay = updated.customStartDate?.toEpochDay()
        draftCustomEndEpochDay = updated.customEndDate?.toEpochDay()
    }

    val priceCeiling = remember(gears) { GearSearchEngine.priceCeilingFor(gears) }
    val sliderSteps = remember(priceCeiling) {
        ((priceCeiling - GearSearchEngine.MIN_PRICE_SLIDER) / GearSearchEngine.PRICE_SLIDER_STEP - 1)
            .coerceAtLeast(0)
    }

    val previewCount = remember(gears, bookings, draft, today) {
        GearSearchEngine.filterAndSort(
            gears = gears,
            bookings = bookings,
            criteria = draft,
            today = today
        ).size
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter pencarian",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (draft.activeSheetFilterCount > 0) {
                    TextButton(onClick = { updateDraft(draft.clearSheetFilters()) }) {
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            )

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                AvailabilityFilterSection(
                    draft = draft,
                    onSelectPreset = { preset ->
                        updateDraft(
                            draft.copy(
                                availability = preset,
                                customStartDate = null,
                                customEndDate = null
                            )
                        )
                    },
                    onPickCustomDates = { showDateRangeDialog = true }
                )

                PriceFilterSection(
                    maxPrice = draft.maxPricePerDay,
                    priceCeiling = priceCeiling,
                    sliderSteps = sliderSteps,
                    onPriceChange = { updateDraft(draft.copy(maxPricePerDay = it)) }
                )

                RatingFilterSection(
                    minRating = draft.minRating,
                    onRatingChange = { updateDraft(draft.copy(minRating = it)) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Button(
                onClick = { onApply(draft) },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .height(50.dp)
            ) {
                Text(
                    text = "Tampilkan $previewCount gear",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showDateRangeDialog) {
        AvailabilityDateRangeDialog(
            initialStart = draft.customStartDate,
            initialEnd = draft.customEndDate,
            onConfirm = { start, end ->
                updateDraft(
                    draft.copy(
                        availability = GearAvailabilityFilter.CUSTOM,
                        customStartDate = start,
                        customEndDate = end
                    )
                )
                showDateRangeDialog = false
            },
            onDismiss = { showDateRangeDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AvailabilityFilterSection(
    draft: GearSearchCriteria,
    onSelectPreset: (GearAvailabilityFilter) -> Unit,
    onPickCustomDates: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Ketersediaan tanggal",
            style = MaterialTheme.typography.titleMedium
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                GearAvailabilityFilter.ANY,
                GearAvailabilityFilter.TODAY,
                GearAvailabilityFilter.THIS_WEEKEND,
                GearAvailabilityFilter.NEXT_3_DAYS
            ).forEach { option ->
                FilterOptionPill(
                    label = option.label,
                    selected = draft.availability == option,
                    onClick = { onSelectPreset(option) }
                )
            }

            val customLabel = customDateLabel(draft.customStartDate, draft.customEndDate)
            FilterOptionPill(
                label = customLabel ?: GearAvailabilityFilter.CUSTOM.label,
                selected = draft.availability == GearAvailabilityFilter.CUSTOM && draft.customStartDate != null,
                onClick = onPickCustomDates,
                leadingIcon = { tint ->
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PriceFilterSection(
    maxPrice: Int?,
    priceCeiling: Int,
    sliderSteps: Int,
    onPriceChange: (Int?) -> Unit
) {
    val sliderValue = (maxPrice ?: priceCeiling)
        .coerceIn(GearSearchEngine.MIN_PRICE_SLIDER, priceCeiling)
        .toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Harga maksimal per hari",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = maxPrice?.let { "≤ ${formatRupiah(it)}" } ?: "Semua harga",
                style = MaterialTheme.typography.labelLarge,
                color = if (maxPrice != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterOptionPill(
                label = "Semua",
                selected = maxPrice == null,
                onClick = { onPriceChange(null) }
            )
            budgetPresets.filter { it < priceCeiling }.forEach { preset ->
                FilterOptionPill(
                    label = "≤ ${formatShortRupiah(preset)}",
                    selected = maxPrice == preset,
                    onClick = {
                        onPriceChange(if (maxPrice == preset) null else preset)
                    }
                )
            }
        }

        Slider(
            value = sliderValue,
            onValueChange = { raw ->
                val snapped = ((raw / GearSearchEngine.PRICE_SLIDER_STEP).roundToInt() *
                    GearSearchEngine.PRICE_SLIDER_STEP)
                    .coerceIn(GearSearchEngine.MIN_PRICE_SLIDER, priceCeiling)
                onPriceChange(if (snapped >= priceCeiling) null else snapped)
            },
            valueRange = GearSearchEngine.MIN_PRICE_SLIDER.toFloat()..priceCeiling.toFloat(),
            steps = sliderSteps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatRupiah(GearSearchEngine.MIN_PRICE_SLIDER),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatRupiah(priceCeiling)}+",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RatingFilterSection(
    minRating: Double?,
    onRatingChange: (Double?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Rating minimal",
            style = MaterialTheme.typography.titleMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ratingOptions.forEach { (value, label) ->
                FilterOptionPill(
                    label = label,
                    selected = minRating == value,
                    onClick = { onRatingChange(value) },
                    leadingIcon = if (value != null) {
                        {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSortSheet(
    selectedSort: GearSortOption,
    onSelectSort: (GearSortOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "Urutkan gear",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            GearSortOption.entries.forEach { option ->
                val isSelected = option == selectedSort
                Surface(
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSort(option) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Spacer(Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Dipilih",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AvailabilityDateRangeDialog(
    initialStart: LocalDate?,
    initialEnd: LocalDate?,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val todayMillis = remember { DateUtils.todayUtcMillis() }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        initialSelectedEndDateMillis = initialEnd?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayMillis
        }
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val startMillis = state.selectedStartDateMillis ?: return@TextButton
                    val endMillis = state.selectedEndDateMillis ?: startMillis
                    onConfirm(DateUtils.toLocalDate(startMillis), DateUtils.toLocalDate(endMillis))
                }
            ) {
                Text("Pilih")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.height(460.dp),
            title = {
                Text(
                    text = "Pilih rentang tanggal sewa",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 24.dp)
                )
            }
        )
    }
}

@Composable
private fun FilterOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: (@Composable (Color) -> Unit)? = null
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            leadingIcon?.invoke(content)
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

internal fun formatShortRupiah(amount: Int): String = when {
    amount >= 1_000_000 && amount % 1_000_000 == 0 -> "Rp${amount / 1_000_000}jt"
    amount in 1_000 until 1_000_000 && amount % 1_000 == 0 -> "Rp${amount / 1_000}rb"
    else -> formatRupiah(amount)
}

internal fun customDateLabel(start: LocalDate?, end: LocalDate?): String? {
    if (start == null) return null
    val effectiveEnd = end ?: start
    return if (effectiveEnd == start) {
        formatDate(start)
    } else {
        formatDateRange(start, effectiveEnd)
    }
}
