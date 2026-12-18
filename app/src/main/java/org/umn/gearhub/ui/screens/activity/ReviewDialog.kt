package org.umn.gearhub.ui.screens.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.umn.gearhub.util.ReviewPolicy

/** Star rating plus text; text becomes required at 3 stars or below, mirroring submit_review. */
@Composable
internal fun ReviewDialog(
    isOwnerReview: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (rating: Int, body: String) -> Unit
) {
    var rating by rememberSaveable { mutableIntStateOf(0) }
    var body by rememberSaveable { mutableStateOf("") }
    val bodyRequired = rating in 1..5 && ReviewPolicy.requiresBody(rating)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isOwnerReview) "Ulas penyewa" else "Ulas gear ini") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (isOwnerReview) "Bagaimana pengalaman kamu dengan penyewa ini?"
                    else "Bagaimana kondisi gear dan pengalaman sewanya?",
                    style = MaterialTheme.typography.bodyMedium
                )
                StarPicker(rating = rating, onRatingChange = { rating = it })
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(ReviewPolicy.MAX_BODY_LENGTH) },
                    label = { Text(if (bodyRequired) "Ceritakan alasannya (wajib)" else "Ulasan (opsional)") },
                    supportingText = { Text("${body.length}/${ReviewPolicy.MAX_BODY_LENGTH}") },
                    isError = bodyRequired && body.isBlank(),
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(rating, body) },
                enabled = ReviewPolicy.isSubmittable(rating, body)
            ) { Text("Kirim") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun StarPicker(rating: Int, onRatingChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (star in 1..5) {
            val filled = star <= rating
            IconButton(onClick = { onRatingChange(star) }) {
                Icon(
                    if (filled) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "$star bintang",
                    tint = if (filled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}
