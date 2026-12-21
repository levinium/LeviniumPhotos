package com.levinium.photos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.Hsv

internal const val DEGREES = 360f
internal const val HUE_MAX = 359

private val SQUARE = 168.dp
private val STRIP = 24.dp
private val MARK_RADIUS = 9.dp

/** The hues round the colour wheel, top to bottom of the strip. */
private val HUES = listOf(
    Color.Red, Color.Magenta, Color.Blue, Color.Cyan, Color.Green, Color.Yellow, Color.Red,
)

/** The rainbow round the More colours swatch. */
val RAINBOW = Brush.sweepGradient(HUES.reversed())

/** What the picker panel shows. */
class PickerUi(val hsv: Hsv, val start: Int, val recent: List<Int>)

/** What the picker panel's controls do. */
class PickerActions(
    val change: (Hsv) -> Unit,
    val eyedropper: () -> Unit,
    val cancel: () -> Unit,
    val use: () -> Unit,
)

/**
 * A Photoshop-style colour picker in place of the tools, so the photo stays in view: a
 * saturation and brightness square beside a hue strip, the new colour over the one it opened
 * on (tap that to go back to it), HSB, RGB and hex fields, the eyedropper, and the colours used
 * lately.
 */
@Composable
fun ColorPickerPanel(ui: PickerUi, act: PickerActions, modifier: Modifier = Modifier) {
    val hsv = ui.hsv
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row {
            SaturationSquare(hsv, act.change)
            Spacer(Modifier.width(10.dp))
            HueStrip(hsv, act.change)
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NewAndCurrent(hsv.toRgb(), ui.start) { act.change(hsv.withRgb(ui.start)) }
                    Spacer(Modifier.weight(1f))
                    FilledTonalIconButton(onClick = act.eyedropper) {
                        Icon(Icons.Outlined.Colorize, contentDescription = "Take a colour from the photo")
                    }
                }
                ColorFields(hsv, act.change)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RecentColors(ui.recent, { act.change(hsv.withRgb(it)) }, Modifier.weight(1f))
            TextButton(onClick = act.cancel) { Text("Cancel") }
            Button(onClick = act.use) { Text("Use colour") }
        }
    }
}

/** Shown while the eyedropper waits for a touch on the photo. */
@Composable
fun EyedropperBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Colorize, contentDescription = null)
        Text(
            "Touch the photo and slide to the colour you want",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onBack) { Text("Back to picker") }
    }
}

/** Follows one finger from [down], calling [onAt] where it is, until it lifts. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.follow(
    down: PointerInputChange,
    onAt: (Offset) -> Unit,
) {
    var change: PointerInputChange? = down
    while (change != null && change.pressed) {
        change.consume()
        onAt(change.position)
        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
    }
}

@Composable
private fun SaturationSquare(hsv: Hsv, onChange: (Hsv) -> Unit) {
    val current by rememberUpdatedState(hsv)
    val change by rememberUpdatedState(onChange)
    val hue = Color(Hsv(hsv.h, 1f, 1f).toRgb())
    Canvas(
        Modifier
            .size(SQUARE)
            .clip(RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    follow(awaitFirstDown()) { p ->
                        val s = (p.x / size.width).coerceIn(0f, 1f)
                        val v = 1f - (p.y / size.height).coerceIn(0f, 1f)
                        change(current.copy(s = s, v = v))
                    }
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, hue)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val at = Offset(hsv.s * size.width, (1 - hsv.v) * size.height)
        val r = MARK_RADIUS.toPx()
        drawCircle(Color.Black, r + 1.5f, at, style = Stroke(1.5f))
        drawCircle(Color.White, r, at, style = Stroke(3f))
    }
}

@Composable
private fun HueStrip(hsv: Hsv, onChange: (Hsv) -> Unit) {
    val current by rememberUpdatedState(hsv)
    val change by rememberUpdatedState(onChange)
    Canvas(
        Modifier
            .width(STRIP)
            .height(SQUARE)
            .clip(RoundedCornerShape(6.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    follow(awaitFirstDown()) { p ->
                        val h = (1f - (p.y / size.height).coerceIn(0f, 1f)) * DEGREES
                        change(current.copy(h = h.coerceAtMost(HUE_MAX.toFloat())))
                    }
                }
            },
    ) {
        drawRect(Brush.verticalGradient(HUES))
        val y = (1 - hsv.h / DEGREES) * size.height
        drawRect(Color.Black, Offset(0f, y - 3f), Size(size.width, 6f), style = Stroke(1.5f))
        drawRect(Color.White, Offset(1.5f, y - 1.5f), Size(size.width - 3f, 3f))
    }
}

/** The new colour over the one the picker opened on; tapping that one goes back to it. */
@Composable
private fun NewAndCurrent(new: Int, start: Int, onRevert: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            Modifier
                .width(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
        ) {
            Box(Modifier.fillMaxWidth().height(22.dp).background(Color(new)))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .background(Color(start))
                    .clickable(onClickLabel = "Go back to this colour", onClick = onRevert),
            )
        }
        Column {
            Text("New", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
            Text("Current", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RecentColors(colors: List<Int>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (colors.isEmpty()) {
        Text(
            "Colours you use appear here",
            modifier,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        colors.forEach { c ->
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.Gray, CircleShape)
                    .background(Color(c))
                    .clickable(onClickLabel = "#" + Hsv.hex(c)) { onPick(c) },
            )
        }
    }
}
