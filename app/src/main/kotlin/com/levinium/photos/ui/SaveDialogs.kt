package com.levinium.photos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.levinium.photos.io.LoadedImage
import com.levinium.photos.model.OverwriteBlock
import kotlin.math.max

/** Asks before [image]'s own file is replaced, naming it and everything that is lost. */
@Composable
fun OverwriteDialog(image: LoadedImage, onOverwrite: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        title = { Text("Overwrite the original?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(image.displayName, fontWeight = FontWeight.Bold)
                Text(
                    "Your edited photo replaces it. The unedited photo is gone for good: no copy is kept, " +
                        "and you cannot undo this.",
                )
                smallerSize(image)?.let { Text(it) }
                if (image.original.mime == "image/jpeg") {
                    Text(
                        "The date it was taken is kept. Camera and location details are removed.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOverwrite,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text("Overwrite original") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Says so when the photo was too large to edit at full size, since overwriting then loses detail. */
private fun smallerSize(image: LoadedImage): String? {
    val side = max(image.bitmap.width, image.bitmap.height)
    val before = max(image.original.width, image.original.height)
    return "It also gets smaller: its long side goes from %,d to %,d pixels or less.".format(before, side)
        .takeIf { before > side }
}

/** Shown while the original is being written, so that nothing is edited or closed meanwhile. */
@Composable
fun OverwritingDialog() {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Overwriting the original…") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = {},
    )
}

/** What the buttons of [CloseDialog] do. */
class CloseActions(
    val saveCopy: () -> Unit,
    val overwrite: () -> Unit,
    val discard: () -> Unit,
    val dismiss: () -> Unit,
)

/** Asks what to do with unsaved edits when the photo is closed. */
@Composable
fun CloseDialog(block: OverwriteBlock?, actions: CloseActions) {
    AlertDialog(
        onDismissRequest = actions.dismiss,
        title = { Text("Save your changes?") },
        text = { Text("This photo has edits that are not saved yet.") },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                Button(onClick = actions.saveCopy, Modifier.fillMaxWidth()) { Text("Save copy") }
                if (block == null) {
                    Button(
                        onClick = actions.overwrite,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) { Text("Overwrite original…") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = actions.discard) { Text("Discard edits") }
                    TextButton(onClick = actions.dismiss) { Text("Cancel") }
                }
            }
        },
    )
}
