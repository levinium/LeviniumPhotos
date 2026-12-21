package com.levinium.photos.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val HALF_TURN = 180f

/**
 * Turns by [degrees] (clockwise on an upright view, y pointing down) and scales by [scale], both
 * about [pivot]. All in source pixels.
 */
data class Turn(val pivot: P, val scale: Float = 1f, val degrees: Float = 0f) {
    private val cs = cos(degrees * PI / HALF_TURN).toFloat()
    private val sn = sin(degrees * PI / HALF_TURN).toFloat()

    fun map(p: P): P {
        val dx = p.x - pivot.x
        val dy = p.y - pivot.y
        return P(pivot.x + scale * (cs * dx - sn * dy), pivot.y + scale * (sn * dx + cs * dy))
    }

    /** The turn (not the scale) applied to [lin] (a, b, c, d as in [TextOp.lin]). */
    fun turnLinear(lin: List<Float>): List<Float> {
        val (a, b) = lin.take(2)
        val (c, d) = lin.drop(2)
        return listOf(cs * a - sn * c, cs * b - sn * d, sn * a + cs * c, sn * b + cs * d)
    }
}

/** Selection maths: the frame an op is picked up by, and turning, scaling and resizing it. */
object Shapes {

    /** The four corners of [r] turned by [degrees] about its centre: top-left, top-right, bottom-right, bottom-left. */
    fun corners(r: R, degrees: Float): List<P> {
        val c = center(r)
        val t = Turn(c, 1f, degrees)
        return listOf(P(r.l, r.t), P(r.r, r.t), P(r.r, r.b), P(r.l, r.b)).map(t::map)
    }

    fun center(r: R) = P((r.l + r.r) / 2, (r.t + r.b) / 2)

    /** The middle of [corners]. */
    fun middle(corners: List<P>) = P(corners.sumOf { it.x.toDouble() }.toFloat() / corners.size,
        corners.sumOf { it.y.toDouble() }.toFloat() / corners.size)

    /** The axis-aligned bounds of [points]. */
    fun bounds(points: List<P>) =
        R(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })

    /**
     * [op] turned and scaled by [t]. A shape keeps its own angle; a blur area stays upright (a
     * redaction is never turned) and only scales. A speech bubble's point stays on what it points at.
     */
    fun turned(op: DrawOp, t: Turn): DrawOp = when (op) {
        is StrokeOp -> op.copy(points = op.points.map(t::map), width = op.width * t.scale)
        is ArrowOp -> op.copy(from = t.map(op.from), to = t.map(op.to), width = op.width * t.scale)
        is TextOp -> op.copy(
            at = t.map(op.at),
            size = op.size * t.scale,
            lin = t.turnLinear(op.lin),
        )
        is StepOp -> op.copy(at = t.map(op.at), radius = op.radius * t.scale, lin = t.turnLinear(op.lin))
        is RectOp -> op.copy(rect = sized(t.map(center(op.rect)), op.rect.width * t.scale, op.rect.height * t.scale),
            angle = Angles.normalized(op.angle + t.degrees))
        is RegionOp -> op.copy(rect = sized(t.map(center(op.rect)), op.rect.width * t.scale, op.rect.height * t.scale))
    }

    /**
     * [rect] turned by [degrees], with its corner [corner] (as in [corners]) dragged to [to] and the
     * opposite corner held still. Width and height never go below [min].
     */
    fun resized(rect: R, degrees: Float, corner: Int, to: P, min: Float): R {
        val opposite = corners(rect, degrees)[OPPOSITE.getValue(corner)]
        val rad = degrees * PI / HALF_TURN
        val ux = cos(rad).toFloat()
        val uy = sin(rad).toFloat()
        val dx = to.x - opposite.x
        val dy = to.y - opposite.y
        // The drag in the shape's own axes, kept on the side of the opposite corner it started on.
        val signW = if (corner in RIGHT_CORNERS) 1f else -1f
        val signH = if (corner in BOTTOM_CORNERS) 1f else -1f
        val w = maxOf(min, (dx * ux + dy * uy) * signW)
        val h = maxOf(min, (-dx * uy + dy * ux) * signH)
        val cx = opposite.x + (ux * w * signW - uy * h * signH) / 2
        val cy = opposite.y + (uy * w * signW + ux * h * signH) / 2
        return sized(P(cx, cy), w, h)
    }

    /** The rectangle of [w] x [h] centred on [c]. */
    fun sized(c: P, w: Float, h: Float) = R(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)

    fun distance(a: P, b: P) = hypot(b.x - a.x, b.y - a.y)
}

/** Corners, numbered as [Shapes.corners] numbers them, on the right and on the bottom. */
private val RIGHT_CORNERS = setOf(1, 2)

@Suppress("MagicNumber") // corner numbers, as listed above
private val BOTTOM_CORNERS = setOf(2, 3)

/** Each corner's opposite one. */
@Suppress("MagicNumber")
private val OPPOSITE = mapOf(0 to 2, 1 to 3, 2 to 0, 3 to 1)

/** Angles in degrees, clockwise with y pointing down. */
object Angles {
    /** The angle of the line from [a] to [b], in degrees clockwise from pointing right. */
    fun angle(a: P, b: P): Float = (atan2(b.y - a.y, b.x - a.x) * HALF_TURN / PI).toFloat()

    /** [d] in -180..180. */
    fun normalized(d: Float): Float {
        var x = d % (2 * HALF_TURN)
        if (x > HALF_TURN) x -= 2 * HALF_TURN
        if (x < -HALF_TURN) x += 2 * HALF_TURN
        return x
    }

    /** [degrees] pulled to the nearest quarter turn when within [snap] of it. */
    fun snapped(degrees: Float, snap: Float): Float {
        val quarter = HALF_TURN / 2
        val nearest = Math.round(degrees / quarter) * quarter
        return if (abs(degrees - nearest) <= snap) nearest else degrees
    }
}
