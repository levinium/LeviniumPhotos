package com.levinium.photos.ui

import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.ArrowOp
import com.levinium.photos.model.DrawOp
import com.levinium.photos.model.Geometry
import com.levinium.photos.model.P
import com.levinium.photos.model.R
import com.levinium.photos.model.TextOp

/** The turn handle's arrow: its size against the handle's, and where its arc starts and how far it goes. */
private const val TURN_ICON = 0.55f
private const val TURN_ICON_START = -60f
private const val TURN_ICON_SWEEP = 270f

/** The turn handle is a little bigger than the corner handles. */
private const val TURN_HANDLE_GROW = 1.2f

/** A frame's dashed line: dash and gap, and the dark line under it and the white dashes over it, in pixels. */
private const val DASH_ON = 18f
private const val DASH_OFF = 12f
private const val DASH_UNDER = 5f
private const val DASH_OVER = 3f

private val UP = Offset(0f, -1f)

/** Each corner's side of the frame, along its top edge and along its left edge. */
private val CORNER_SIDES = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)

/** [frame] on screen, each corner pushed [pad] outwards along the frame's own sides. */
fun screenFrame(view: SourceView, frame: List<P>, pad: Float): List<Offset> {
    val s = frame.map(view::screen)
    fun unit(o: Offset, fallback: Offset) = o.getDistance().let { if (it < 1f) fallback else o / it }
    val across = unit(s[1] - s[0], Offset(1f, 0f))
    val down = unit(s[CORNER_LAST] - s[0], Offset(0f, 1f))
    return s.mapIndexed { i, p -> p + across * (CORNER_SIDES[i].first * pad) + down * (CORNER_SIDES[i].second * pad) }
}

/** The bottom-left corner's place in a frame. */
private const val CORNER_LAST = 3

/** Where the turn handle is on screen: beyond the middle of the top edge of [pts], the frame on screen. */
internal fun turnHandle(pts: List<Offset>, gap: Float): Offset {
    val c = pts.reduce { a, b -> a + b } / pts.size.toFloat()
    val top = (pts[0] + pts[1]) / 2f
    val d = top - c
    val len = d.getDistance()
    val dir = if (len < 1f) UP else d / len
    return top + dir * gap
}

/** Draws the selected mark's frame, its corner handles and its turn handle. */
fun DrawScope.drawSelection(view: SourceView, op: DrawOp) {
    val r = HANDLE_RADIUS.toPx()
    val frame = frameOf(op)
    if (frame != null) {
        val pts = screenFrame(view, frame, FRAME_PAD.toPx())
        for (i in pts.indices) drawDashedLine(pts[i], pts[(i + 1) % pts.size])
        if (turns(op)) {
            val handle = turnHandle(pts, TURN_GAP.toPx())
            val top = (pts[0] + pts[1]) / 2f
            drawLine(Color.White, top, handle, 2.dp.toPx())
            drawTurnHandle(handle, r * TURN_HANDLE_GROW)
        }
        pts.forEach { drawHandle(it, r) }
    } else {
        opBounds(op)?.let { b -> drawDashedRect(sourceRectOnScreen(view.map, view.g, b)) }
    }
    when (op) {
        is ArrowOp -> listOf(op.from, op.to).forEach { drawHandle(view.screen(it), r) }
        is TextOp -> op.pointer?.let { drawHandle(view.screen(it), r) }
        else -> Unit
    }
}

private fun DrawScope.drawDashedLine(a: Offset, b: Offset) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(DASH_ON, DASH_OFF))
    drawLine(Color.Black, a, b, DASH_UNDER)
    drawLine(Color.White, a, b, DASH_OVER, pathEffect = dash)
}

/** A round handle with a turning arrow drawn in it. */
private fun DrawScope.drawTurnHandle(c: Offset, r: Float) {
    drawHandle(c, r)
    val inner = r * TURN_ICON
    drawArc(
        Color.Black, TURN_ICON_START, TURN_ICON_SWEEP, false, c - Offset(inner, inner), Size(inner * 2, inner * 2),
        style = Stroke(2.dp.toPx()),
    )
}

/** [r] (source pixels) as a screen rectangle. */
fun sourceRectOnScreen(map: ViewMap, g: Geometry, r: R): Rect {
    val rf = RectF(r.l, r.t, r.r, r.b)
    map.sourceMatrix(g).mapRect(rf)
    return Rect(rf.left, rf.top, rf.right, rf.bottom)
}
