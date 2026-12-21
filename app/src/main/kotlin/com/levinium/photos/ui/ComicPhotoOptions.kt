package com.levinium.photos.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.Comic
import com.levinium.photos.model.PhotoFrame
import com.levinium.photos.model.PhotoShape
import com.levinium.photos.model.R

/** The photo picked in a comic: its [frame], whether it may change [shapes], its place [index] of [count]. */
class PhotoChoice(val frame: PhotoFrame, val shapes: Boolean, val index: Int, val count: Int)

/** What the picked photo's controls do. */
class PhotoActions(
    val move: (Int) -> Unit,
    val adjust: ((PhotoFrame) -> PhotoFrame) -> Unit,
    val done: () -> Unit,
    val crop: () -> Unit,
    val applyCrop: (R?) -> Unit,
    val cancelCrop: () -> Unit,
)

/** Controls for the one photo picked in a comic: its place, its shape and its zoom. */
@Composable
fun PhotoOptions(choice: PhotoChoice, actions: PhotoActions, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.navigationBarsPadding().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Photo ${choice.index + 1} of ${choice.count}", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = actions.done) { Text("Back to layout") }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = actions.crop) {
                    Icon(Icons.Filled.Crop, contentDescription = null)
                    Text(if (choice.frame.crop == null) "Crop" else "Recrop", Modifier.padding(start = 6.dp))
                }
                FilledTonalButton(onClick = { actions.move(-1) }, enabled = choice.index > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Text("Earlier", Modifier.padding(start = 6.dp))
                }
                FilledTonalButton(onClick = { actions.move(1) }, enabled = choice.index < choice.count - 1) {
                    Text("Later", Modifier.padding(end = 6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
            if (choice.shapes) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PhotoShape.entries.forEach { shape ->
                        FilterChip(
                            // A custom crop gives the photo its own shape: no preset is chosen then.
                            selected = choice.frame.shape == shape && choice.frame.crop == null,
                            onClick = { actions.adjust { it.copy(shape = shape, crop = null) } },
                            label = { Text(shape.label) },
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Zoom", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(56.dp))
                Slider(
                    value = choice.frame.zoom,
                    onValueChange = { z -> actions.adjust { it.copy(zoom = z) } },
                    valueRange = 1f..Comic.MAX_ZOOM,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
