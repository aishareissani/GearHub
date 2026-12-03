package org.umn.gearhub.ui.screens.addgear

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.dummy.DummyLocations
import org.umn.gearhub.ui.theme.Blue
import org.umn.gearhub.ui.theme.Darker
import org.umn.gearhub.util.DateUtils
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GearDatePickerDialog(
    isStart: Boolean,
    startDay: Long?,
    endDay: Long?,
    today: Long,
    onDismiss: () -> Unit,
    onStartPicked: (Long) -> Unit,
    onEndPicked: (Long) -> Unit
) {
    val minDay = if (isStart) today else maxOf(today, startDay ?: today)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (if (isStart) startDay else endDay)?.times(DateUtils.DAY_MILLIS),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() >= minDay
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val day = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        if (isStart) onStartPicked(day) else onEndPicked(day)
                    }
                    onDismiss()
                }
            ) { Text("Pilih") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocationSheet(
    selected: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = DummyLocations.list.ifEmpty { listOf(DummyLocations.DEFAULT) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "Pilih lokasi pengambilan",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        LazyColumn(Modifier.navigationBarsPadding()) {
            items(options) { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(option) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Default.LocationOn, null, tint = Darker)
                    Text(option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (selected == option) {
                        Icon(Icons.Default.Check, null, tint = Blue)
                    }
                }
            }
        }
    }
}