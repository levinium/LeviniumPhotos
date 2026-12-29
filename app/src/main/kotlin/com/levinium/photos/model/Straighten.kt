package com.levinium.photos.model

import kotlin.math.roundToInt

private const val MAX_STRAIGHTEN = 45f
private const val TENTHS = 10f

/**
 * These ops with the photo ([w] x [h] pixels) straightened to [degrees], to the nearest tenth.
 * Annotations move with the photo; the crop frame stays where it is. [newId] is asked for an id
 * only when there was no straighten step yet.
 */
fun List<Op>.straightenedTo(degrees: Float, w: Float, h: Float, newId: () -> Long): List<Op> {
    val deg = (degrees.coerceIn(-MAX_STRAIGHTEN, MAX_STRAIGHTEN) * TENTHS).roundToInt() / TENTHS
    val old = straightenDegrees()
    if (deg == old) return this
    val t = Affine.straighten(w, h, old).inverse().then(Affine.straighten(w, h, deg))
    val rest = mapNotNull { op ->
        when (op) {
            is StraightenOp -> null
            is DrawOp -> op.mapped(t)
            else -> op
        }
    }
    if (deg == 0f) return rest
    val id = filterIsInstance<StraightenOp>().firstOrNull()?.id ?: newId()
    return listOf(StraightenOp(id, deg)) + rest
}
