package com.levinium.photos.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.levinium.photos.model.BubbleKind
import com.levinium.photos.model.P
import com.levinium.photos.model.TextOp
import com.levinium.photos.render.Renderer
import kotlin.math.ceil

/** Each kind as a small drawing of itself, with its name as the text: tap one to choose it. */
@Composable
fun BubbleKindChoice(kind: BubbleKind, onKind: (BubbleKind) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val density = LocalDensity.current.density
        BubbleKind.entries.forEach { k ->
            val picked = kind == k
            val preview = remember(k, density) { bubblePreview(k, density) }
            val shape = RoundedCornerShape(12.dp)
            Box(
                Modifier
                    .height(TILE_HEIGHT.dp)
                    .clip(shape)
                    .background(
                        if (picked) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    .border(
                        if (picked) 2.dp else 1.dp,
                        if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape,
                    )
                    .selectable(selected = picked, role = Role.RadioButton, onClick = { onKind(k) })
                    .semantics { contentDescription = k.label }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    preview.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size((preview.width / density).dp, (preview.height / density).dp),
                )
            }
        }
    }

/**
 * [kind] drawn as the renderer draws it, round its own name, at a size that fits a [TILE_HEIGHT]
 * button. Plain (no outline or shadow) so the shape reads; a sound is yellow lettering.
 */
private fun bubblePreview(kind: BubbleKind, density: Float): Bitmap {
    val size = PREVIEW_TEXT * density / if (kind == BubbleKind.SOUND) PREVIEW_SOUND_SHRINK else 1f
    val color = if (kind == BubbleKind.SOUND) PREVIEW_SOUND_COLOR else AndroidColor.BLACK
    val probe = TextOp(0, P(0f, 0f), kind.label, color, size, tail = P(0f, 0f), outline = false, kind = kind)
    val box = Renderer.textBox(probe)
    // The point reaches down and to the left, as a bubble over a speaker's head would.
    val op = probe.copy(tail = P(box.l + box.width * TAIL_ACROSS, box.b + size * TAIL_DOWN))
    val bounds = Renderer.textBounds(op)
    val margin = PREVIEW_MARGIN * density
    val bitmap = createBitmap(
        ceil(bounds.width + 2 * margin).toInt(),
        ceil(bounds.height + 2 * margin).toInt(),
    )
    val canvas = Canvas(bitmap)
    canvas.translate(margin - bounds.l, margin - bounds.t)
    Renderer.drawOp(canvas, op)
    return bitmap
}

private const val TILE_HEIGHT = 64
private const val PREVIEW_TEXT = 12f
private const val PREVIEW_MARGIN = 2f
/** A sound's letters are drawn larger than the text size; this brings them back to the others'. */
private const val PREVIEW_SOUND_SHRINK = 1.5f
private const val PREVIEW_SOUND_COLOR = 0xFFFFD43B.toInt()
private const val TAIL_ACROSS = 0.25f
private const val TAIL_DOWN = 1.2f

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
