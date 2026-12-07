package org.umn.gearhub.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.umn.gearhub.data.model.RentalStatus
import org.umn.gearhub.util.BadgeTone
import org.umn.gearhub.util.rentalBadge
import java.time.LocalDate

@Composable
fun StatusBadge(
    rentalStatus: RentalStatus,
    returnDate: LocalDate,
    modifier: Modifier = Modifier
) {
    val badge = rentalBadge(rentalStatus, returnDate, LocalDate.now())
    val colors = MaterialTheme.colorScheme
    val (targetContainer, targetContent) = when (badge.tone) {
        BadgeTone.ACTIVE -> colors.primaryContainer to colors.onPrimaryContainer
        BadgeTone.WAITING -> colors.secondaryContainer to colors.onSecondaryContainer
        BadgeTone.DONE -> colors.surfaceVariant to colors.onSurfaceVariant
        BadgeTone.OVERDUE, BadgeTone.CANCELLED -> colors.errorContainer to colors.onErrorContainer
    }
    val container by animateColorAsState(targetContainer, label = "badgeContainer")
    val content by animateColorAsState(targetContent, label = "badgeContent")
    Surface(
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.animateContentSize()
    ) {
        AnimatedContent(
            targetState = badge.text,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "badgeText"
        ) { text ->
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
