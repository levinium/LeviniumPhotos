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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.R
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** The smallest crop box, as a share of the photo's width or height. */
private const val SMALLEST = 0.08f

private val WHOLE = R(0f, 0f, 1f, 1f)

/** Where the photo sits in the crop screen: [scale] photo pixels to screen pixels, from [origin]. */
private class CropFit(val w: Float, val h: Float, val scale: Float, val origin: Offset) {
    fun toScreen(fx: Float, fy: Float) = Offset(origin.x + fx * w * scale, origin.y + fy * h * scale)
}

/**
 * A crop box over the whole of [photo]: drag a corner to resize it, or inside it to move it.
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
    val grab = 28.dp
    Column(modifier.fillMaxSize().background(Color.Black)) {
        Text(
            "Drag the corners to crop this photo, or drag inside the box to move it.",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.statusBarsPadding().padding(16.dp),
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp)) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(photo) {
                    cropGestures(grab.toPx(), { fitNow[0] }, { box }, { box = it })
                },
            ) {
                val scale = min(size.width / photo.width, size.height / photo.height)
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
    val r = 10.dp.toPx()
    listOf(tl, Offset(br.x, tl.y), br, Offset(tl.x, br.y)).forEach {
        drawCircle(Color.Black.copy(alpha = 0.5f), r + 2.dp.toPx(), it)
        drawCircle(Color.White, r, it)
    }
}

/** The corners in the order the gestures list them; [MOVE] moves the whole box. */
private const val TOP_LEFT = 0
private const val TOP_RIGHT = 1
private const val BOTTOM_LEFT = 3
private const val MOVE = 4

/**
 * Resizes [box] by a corner within [reach] pixels of the touch, or moves it from inside.
 * [fit] says where the photo is on screen.
 */
private suspend fun PointerInputScope.cropGestures(
    reach: Float,
    fit: () -> CropFit?,
    box: () -> R,
    setBox: (R) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val f = fit() ?: return@awaitEachGesture
    val b = box()
    val corners = listOf(f.toScreen(b.l, b.t), f.toScreen(b.r, b.t), f.toScreen(b.r, b.b), f.toScreen(b.l, b.b))
    val near = corners.indices.minBy { hypot(corners[it].x - down.position.x, corners[it].y - down.position.y) }
    val d = corners[near]
    val inside = down.position.x in corners[0].x..corners[2].x && down.position.y in corners[0].y..corners[2].y
    val grab = when {
        hypot(d.x - down.position.x, d.y - down.position.y) <= reach -> near
        inside -> MOVE
        else -> return@awaitEachGesture
    }
    down.consume()
    do {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change != null && change.pressed) {
            val move = change.positionChange()
            change.consume()
            setBox(dragged(box(), grab, move.x / (f.w * f.scale), move.y / (f.h * f.scale)))
        }
    } while (change != null && change.pressed)
}

/** [b] with corner [grab] (or the whole box, [MOVE]) moved by [dx], [dy] fractions, kept on the photo. */
private fun dragged(b: R, grab: Int, dx: Float, dy: Float): R = when (grab) {
    MOVE -> {
        val x = dx.coerceIn(-b.l, 1f - b.r)
        val y = dy.coerceIn(-b.t, 1f - b.b)
        R(b.l + x, b.t + y, b.r + x, b.b + y)
    }
    else -> {
        val left = grab == TOP_LEFT || grab == BOTTOM_LEFT
        val top = grab == TOP_LEFT || grab == TOP_RIGHT
        R(
            if (left) (b.l + dx).coerceIn(0f, b.r - SMALLEST) else b.l,
            if (top) (b.t + dy).coerceIn(0f, b.b - SMALLEST) else b.t,
            if (left) b.r else (b.r + dx).coerceIn(b.l + SMALLEST, 1f),
            if (top) b.b else (b.b + dy).coerceIn(b.t + SMALLEST, 1f),
        )
    }
}
