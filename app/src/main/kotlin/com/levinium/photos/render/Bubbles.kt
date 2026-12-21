package com.levinium.photos.render

import com.levinium.photos.model.P
import com.levinium.photos.model.R
import com.levinium.photos.model.TextOp

/**
 * A new speech bubble with [text] pointing at [tail]: its box goes above the point, or below it
 * when there is no room above, then slides sideways (and up or down) to stay inside the [w] x [h]
 * image. The point stretches to keep reaching [tail].
 */
fun placeBubble(id: Long, tail: P, text: String, style: TextOp, w: Float, h: Float): TextOp {
    val probe = style.copy(id = id, at = P(0f, 0f), text = text, tail = tail)
    val box = Renderer.textBox(probe)
    if (!probe.kind.pointed) return centred(probe, box, w, h)
    val gap = probe.size * BUBBLE_GAP
    val linear = Renderer.textMatrix(probe)
    fun at(oy: Float): P {
        val v = floatArrayOf(-box.width * TAIL_AT - box.l, oy)
        linear.mapVectors(v)
        return P(tail.x + v[0], tail.y + v[1])
    }
    val above = probe.copy(at = at(-gap - box.b))
    val placed = if (Renderer.bodyBounds(above).t >= 0) above else probe.copy(at = at(gap - box.t))
    val b = Renderer.bodyBounds(placed)
    return placed.copy(at = placed.at + P(inside(b.l, b.r, w), inside(b.t, b.b, h)))
}

/** A caption or sound has no point: its box goes where the tap was, kept inside the image. */
private fun centred(probe: TextOp, box: R, w: Float, h: Float): TextOp {
    val v = floatArrayOf(-(box.l + box.r) / 2, -(box.t + box.b) / 2)
    Renderer.textMatrix(probe).mapVectors(v)
    val placed = probe.copy(at = probe.at + P(probe.tail!!.x + v[0], probe.tail.y + v[1]))
    val b = Renderer.bodyBounds(placed)
    return placed.copy(at = placed.at + P(inside(b.l, b.r, w), inside(b.t, b.b, h)))
}

/** How far to shift [lo]..[hi] to lie within 0..[size]; a span too big for it starts at 0. */
private fun inside(lo: Float, hi: Float, size: Float): Float = when {
    lo < 0 || hi - lo > size -> -lo
    hi > size -> size - hi
    else -> 0f
}

/** How far a new bubble's box sits from what it points at, times the text size. */
private const val BUBBLE_GAP = 1.4f

/** Where along a new bubble's width its point sits: a fifth of the way in from one side. */
private const val TAIL_AT = 0.2f
