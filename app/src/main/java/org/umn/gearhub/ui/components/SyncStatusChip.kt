package org.umn.gearhub.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.sync.SyncIndicatorState
import org.umn.gearhub.ui.theme.PillShape

/**
 * Compact status chip driven by ConnectivityManager + Room pending count.
 */
@Composable
fun SyncStatusChip(
    state: SyncIndicatorState,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val (label, icon, container, content) = when (state) {
        SyncIndicatorState.Synced -> Quad(
            "Tersinkron",
            Icons.Outlined.CloudDone,
            colors.tertiary.copy(alpha = 0.16f),
            colors.tertiary
        )
        is SyncIndicatorState.Syncing -> Quad(
            if (state.pendingCount > 0) "Sinkron (${state.pendingCount})..." else "Menyinkronkan...",
            Icons.Outlined.CloudSync,
            colors.primaryContainer,
            colors.onPrimaryContainer
        )
        is SyncIndicatorState.Pending -> Quad(
            if (state.isOnline) "Tertunda (${state.count})" else "Offline • ${state.count} tertunda",
            if (state.isOnline) Icons.Outlined.Schedule else Icons.Outlined.CloudOff,
            colors.secondaryContainer,
            colors.onSecondaryContainer
        )
        SyncIndicatorState.Offline -> Quad(
            "Offline",
            Icons.Outlined.CloudOff,
            colors.surfaceVariant,
            colors.onSurfaceVariant
        )
        is SyncIndicatorState.Error -> Quad(
            if (state.pendingCount > 0) "Gagal (${state.pendingCount})" else "Gagal sinkron",
            Icons.Outlined.ErrorOutline,
            colors.errorContainer,
            colors.onErrorContainer
        )
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = PillShape,
            color = container,
            contentColor = content,
            modifier = modifier
        ) {
            SyncChipContent(icon = icon, label = label)
        }
    } else {
        Surface(
            shape = PillShape,
            color = container,
            contentColor = content,
            modifier = modifier
        ) {
            SyncChipContent(icon = icon, label = label)
        }
    }
}

@Composable
private fun SyncChipContent(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
