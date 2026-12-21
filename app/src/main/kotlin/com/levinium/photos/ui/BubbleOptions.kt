package com.levinium.photos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.BubbleKind

/** Speech, Thought, Shout, Whisper, Caption and Sound. */
@Composable
fun BubbleKindChoice(kind: BubbleKind, onKind: (BubbleKind) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BubbleKind.entries.forEach { k ->
            FilterChip(
                selected = kind == k,
                onClick = { onKind(k) },
                label = { Text(k.label) },
                modifier = Modifier.height(44.dp),
            )
        }
    }

/**
 * Outline and Shadow chips for a bubble; [onChange] gets (outline, shadow). A whisper is always
 * dashed and a sound always outlined, so they show Shadow alone.
 */
@Composable
fun BubbleChips(
    kind: BubbleKind,
    outline: Boolean,
    shadow: Boolean,
    onChange: (Boolean, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (kind != BubbleKind.WHISPER && kind != BubbleKind.SOUND) {
        FilterChip(
            selected = outline,
            onClick = { onChange(!outline, shadow) },
            label = { Text("Outline") },
            modifier = Modifier.height(44.dp),
        )
    }
    FilterChip(
        selected = shadow,
        onClick = { onChange(outline, !shadow) },
        label = { Text("Shadow") },
        modifier = Modifier.height(44.dp),
    )
}
