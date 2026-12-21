package com.levinium.photos.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.CropMath
import com.levinium.photos.model.R
import kotlin.math.min
import kotlin.math.roundToInt

/** The smallest crop box, as a share of the photo's width or height. */
private const val SMALLEST = 0.08f

/** Free space round the photo, in dp, where a touch still takes the nearest edge. */
private const val MARGIN = 32

private val WHOLE = R(0f, 0f, 1f, 1f)

/** Where the photo sits in the crop screen: [scale] photo pixels to screen pixels, from [origin]. */
private class CropFit(val w: Float, val h: Float, val scale: Float, val origin: Offset) {
    fun toScreen(fx: Float, fy: Float) = Offset(origin.x + fx * w * scale, origin.y + fy * h * scale)
}

/**
 * A crop box over the whole of [photo]: drag an edge or corner to resize it, or inside it to move it.
 * [initial] and the result are fractions of the photo's width and height.
 */
@Composable
fun ComicCropBox(
    photo: Bitmap,
    initial: R?,
    onApply: (R?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCancel)
    var box by remember(photo) { mutableStateOf(initial ?: WHOLE) }
    val fitNow = remember { arrayOfNulls<CropFit>(1) }
    val grab = 36.dp
    Column(modifier.fillMaxSize().background(Color.Black)) {
        Text(
            "Drag any edge or corner to crop this photo, or drag inside the box to move it.",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.statusBarsPadding().padding(16.dp),
        )
        // The margin round the photo is part of the touch area, so an edge on the photo's border can
        // be taken from outside it.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(photo) {
                    cropGestures(grab.toPx(), { fitNow[0] }, { box }, { box = it })
                },
            ) {
                val margin = MARGIN.dp.toPx()
                val scale = min((size.width - 2 * margin) / photo.width, (size.height - 2 * margin) / photo.height)
                val origin = Offset((size.width - photo.width * scale) / 2, (size.height - photo.height * scale) / 2)
                val fit = CropFit(photo.width.toFloat(), photo.height.toFloat(), scale, origin)
                fitNow[0] = fit
                drawImage(
                    photo.asImageBitmap(),
                    dstOffset = IntOffset(origin.x.roundToInt(), origin.y.roundToInt()),
                    dstSize = IntSize((photo.width * scale).roundToInt(), (photo.height * scale).roundToInt()),
                )
                drawBox(fit, box)
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End),
        ) {
            TextButton(onClick = { box = WHOLE }) { Text("Reset crop") }
            TextButton(onClick = onCancel) { Text("Cancel") }
            Button(onClick = { onApply(box.takeUnless { it == WHOLE }) }) { Text("Apply crop") }
        }
    }
}

private fun DrawScope.drawBox(fit: CropFit, box: R) {
    val tl = fit.toScreen(box.l, box.t)
    val br = fit.toScreen(box.r, box.b)
    val image = Pair(fit.toScreen(0f, 0f), fit.toScreen(1f, 1f))
    val scrim = Color.Black.copy(alpha = 0.6f)
    val (it0, it1) = image
    drawRect(scrim, it0, Size(it1.x - it0.x, tl.y - it0.y))
    drawRect(scrim, Offset(it0.x, br.y), Size(it1.x - it0.x, it1.y - br.y))
    drawRect(scrim, Offset(it0.x, tl.y), Size(tl.x - it0.x, br.y - tl.y))
    drawRect(scrim, Offset(br.x, tl.y), Size(it1.x - br.x, br.y - tl.y))
    drawRect(Color.White, tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(2.dp.toPx()))
    drawThirds(tl, br)
    drawGrips(tl, br)
}

/** Faint lines at the thirds, to line things up by. */
private fun DrawScope.drawThirds(tl: Offset, br: Offset) {
    val line = Color.White.copy(alpha = THIRDS_ALPHA)
    for (i in 1..2) {
        val x = tl.x + (br.x - tl.x) * i / THIRDS
        val y = tl.y + (br.y - tl.y) * i / THIRDS
        drawLine(line, Offset(x, tl.y), Offset(x, br.y), 1.dp.toPx())
        drawLine(line, Offset(tl.x, y), Offset(br.x, y), 1.dp.toPx())
    }
}

/** Thick brackets at the corners and bars at the middle of each edge: every one can be dragged. */
private fun DrawScope.drawGrips(tl: Offset, br: Offset) {
    val w = GRIP_WIDTH.dp.toPx()
    val arm = min(GRIP_ARM.dp.toPx(), min(br.x - tl.x, br.y - tl.y) / ARM_SHARE)
    val bar = min(GRIP_BAR.dp.toPx(), min(br.x - tl.x, br.y - tl.y) / BAR_SHARE)
    val shade = Color.Black.copy(alpha = 0.5f)
    val cx = (tl.x + br.x) / 2
    val cy = (tl.y + br.y) / 2
    val lines = listOf(
        // Corners: each a horizontal arm and a vertical one.
        Offset(tl.x, tl.y) to Offset(tl.x + arm, tl.y), Offset(tl.x, tl.y) to Offset(tl.x, tl.y + arm),
        Offset(br.x, tl.y) to Offset(br.x - arm, tl.y), Offset(br.x, tl.y) to Offset(br.x, tl.y + arm),
        Offset(br.x, br.y) to Offset(br.x - arm, br.y), Offset(br.x, br.y) to Offset(br.x, br.y - arm),
        Offset(tl.x, br.y) to Offset(tl.x + arm, br.y), Offset(tl.x, br.y) to Offset(tl.x, br.y - arm),
        // Edges.
        Offset(cx - bar, tl.y) to Offset(cx + bar, tl.y), Offset(cx - bar, br.y) to Offset(cx + bar, br.y),
        Offset(tl.x, cy - bar) to Offset(tl.x, cy + bar), Offset(br.x, cy - bar) to Offset(br.x, cy + bar),
    )
    lines.forEach { (a, b) -> drawLine(shade, a, b, w + 2.dp.toPx(), StrokeCap.Round) }
    lines.forEach { (a, b) -> drawLine(Color.White, a, b, w, StrokeCap.Round) }
}

private const val THIRDS = 3
private const val THIRDS_ALPHA = 0.35f
private const val GRIP_WIDTH = 5
private const val GRIP_ARM = 26
private const val GRIP_BAR = 18
/** On a small box the grips shrink to a third (corners) and a quarter (edges) of its shorter side. */
private const val ARM_SHARE = 3
private const val BAR_SHARE = 4

/**
 * Moves the edge or corner the touch is near, as the editor's crop does (`CropMath.hit`): an
 * edge anywhere along its length, a corner where two edges meet, the whole box from inside, and
 * from outside the box the edges the touch is beyond. The box follows the finger from where it
 * went down, so it never drifts. [fit] says where the photo is on screen.
 */
private suspend fun PointerInputScope.cropGestures(
    reach: Float,
    fit: () -> CropFit?,
    box: () -> R,
    setBox: (R) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val f = fit() ?: return@awaitEachGesture
    val start = box()
    val tl = f.toScreen(start.l, start.t)
    val br = f.toScreen(start.r, start.b)
    val handle = CropMath.hit(R(tl.x, tl.y, br.x, br.y), down.position.x, down.position.y, reach)
    down.consume()
    do {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change != null && change.pressed) {
            change.consume()
            val dx = (change.position.x - down.position.x) / (f.w * f.scale)
            val dy = (change.position.y - down.position.y) / (f.h * f.scale)
            setBox(CropMath.drag(start, handle, dx, dy, WHOLE, SMALLEST))
        }
    } while (change != null && change.pressed)
}
