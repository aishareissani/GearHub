package org.umn.gearhub.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.sync.SyncIndicatorState

private const val PULSE_MS = 800
private const val PULSE_MIN_ALPHA = 0.4f

/** A grey block that pulses while content loads. */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = PULSE_MIN_ALPHA,
        animationSpec = infiniteRepeatable(
            tween(PULSE_MS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    Box(
        modifier
            .alpha(alpha)
            .background(MaterialTheme.colorScheme.surfaceVariant, shape)
    )
}

@Composable
private fun SkeletonLine(width: Float, height: Dp = 12.dp) {
    SkeletonBlock(Modifier.fillMaxWidth(width).height(height))
}

/** Same footprint as [GearCard], so the list doesn't jump when real cards arrive. */
@Composable
fun GearCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBlock(
                Modifier.fillMaxWidth().height(100.dp),
                shape = MaterialTheme.shapes.medium
            )
            SkeletonLine(width = 0.35f)
            SkeletonLine(width = 0.95f, height = 14.dp)
            SkeletonLine(width = 0.7f, height = 14.dp)
            SkeletonLine(width = 0.6f)
        }
    }
}

/** Placeholder for a rental row on the Aktivitas screen. */
@Composable
fun RentalCardSkeleton(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SkeletonBlock(Modifier.size(72.dp), shape = MaterialTheme.shapes.medium)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SkeletonLine(width = 0.8f, height = 14.dp)
                SkeletonLine(width = 0.5f)
                SkeletonLine(width = 0.35f, height = 20.dp)
            }
        }
    }
}

const val SKELETON_CARD_COUNT = 4

/** True while a list is empty only because its first data or a sync hasn't arrived yet. */
fun isStillLoading(isLoading: Boolean, syncState: SyncIndicatorState): Boolean =
    isLoading || syncState is SyncIndicatorState.Syncing
