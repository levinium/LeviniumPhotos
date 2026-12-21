package com.levinium.photos.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.ComicGap
import com.levinium.photos.model.ComicLayout
import com.levinium.photos.model.ComicStyle
import com.levinium.photos.model.PanelShape

/** The comic's layout choices, under the preview. [picking] is true once a panel was tapped. */
@Composable
fun ComicOptions(style: ComicStyle, onChange: (ComicStyle) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.navigationBarsPadding().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Tap a photo to adjust or move it. Drag a photo to reframe it.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            ChipRow {
                ComicLayout.entries.forEach {
                    Choice(it.label, style.layout == it) { onChange(style.copy(layout = it)) }
                }
            }
            ChipRow {
                PanelShape.entries.forEach { Choice(it.label, style.shape == it) { onChange(style.copy(shape = it)) } }
                ComicGap.entries.forEach { Choice(it.label, style.gap == it) { onChange(style.copy(gap = it)) } }
            }
            ChipRow {
                Choice("Outlines", style.outlines) { onChange(style.copy(outlines = !style.outlines)) }
                Choice("Black background", style.dark) { onChange(style.copy(dark = !style.dark)) }
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    FilterChip(selected = on, onClick = onClick, label = { Text(label) })
}
