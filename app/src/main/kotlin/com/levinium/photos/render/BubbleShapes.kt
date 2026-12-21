package com.levinium.photos.render

import android.graphics.Path
import com.levinium.photos.model.BubbleKind
import com.levinium.photos.model.P
import com.levinium.photos.model.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Padding round the text of a speech or whisper bubble, a caption and a sound, times the text size. */
private const val SPEECH_PAD = 0.6f
private const val CAPTION_PAD = 0.5f
private const val SOUND_PAD = 0.3f

/**
 * A thought or shout bubble is an ellipse round the text. An ellipse of the text box's shape that
 * holds its corners is root 2 times its size, so each side grows by this share of the text's width.
 */
private const val ROUND_GROW = 0.21f
private const val THOUGHT_PAD = 0.8f

/** A shout's spikes reach out to its ellipse and in to this share of it; the text fits inside. */
private const val BURST_INNER = 0.8f
private const val BURST_GROW = 0.39f
private const val SHOUT_PAD = 0.5f
/** Every other spike is this much shorter, which reads as a burst, not a cog. */
private const val BURST_SHORT = 0.9f
/** Points go out, in, out short, in: the short one is the third of each four. */
private const val SPIKE_CYCLE = 4
private const val SHORT_SPIKE = 2
/** About one spike per this many text sizes of the ellipse's edge, and never fewer than [BURST_MIN]. */
private const val BURST_STEP = 1.4f
private const val BURST_MIN = 10
/** Half the angle (radians) where a shout's point leaves the burst. */
private const val BURST_BASE = 0.2f

/** A thought cloud's bumps: radius times the text size, at most this share of the shorter half. */
private const val CLOUD_BUMP = 0.7f
private const val CLOUD_BUMP_MAX = 0.6f
/** Bumps sit this many bump radii apart round the cloud, and there are at least [CLOUD_MIN]. */
private const val CLOUD_STEP = 1.3f
private const val CLOUD_MIN = 7
/** A thought's trail: three shrinking dots (radii times the bump) out to what it points at. */
@Suppress("MagicNumber")
private val TRAIL_SIZE = floatArrayOf(0.45f, 0.3f, 0.18f)
/** The smallest gap between dots, and between the first dot and the cloud, times the first dot. */
private const val TRAIL_GAP = 0.5f

/** A caption's corners, times the text size. */
private const val CAPTION_CORNER = 0.12f

/** The outlines of the comic bubbles that are not plain speech, in text space. */
object BubbleShapes {
    /** The box round [text] (text space) that a bubble of [kind] fills, for text of [size]. */
    fun box(kind: BubbleKind, text: R, size: Float): R = when (kind) {
        BubbleKind.SPEECH, BubbleKind.WHISPER -> text.inflate(size * SPEECH_PAD)
        BubbleKind.CAPTION -> text.inflate(size * CAPTION_PAD)
        BubbleKind.SOUND -> text.inflate(size * SOUND_PAD)
        BubbleKind.THOUGHT -> grown(text, ROUND_GROW, size * THOUGHT_PAD)
        BubbleKind.SHOUT -> grown(text, BURST_GROW, size * SHOUT_PAD)
    }

    private fun grown(text: R, share: Float, pad: Float) =
        R(text.l - text.width * share - pad, text.t - text.height * share - pad,
            text.r + text.width * share + pad, text.b + text.height * share + pad)

    fun caption(box: R, size: Float): Path = Path().apply {
        val c = size * CAPTION_CORNER
        addRoundRect(box.l, box.t, box.r, box.b, c, c, Path.Direction.CW)
    }

    /** A cloud of bumps filling [box], with a trail of shrinking circles towards [tip] if it is outside. */
    fun cloud(box: R, tip: P?, size: Float): Path {
        val cx = (box.l + box.r) / 2
        val cy = (box.t + box.b) / 2
        val bump = min(size * CLOUD_BUMP, min(box.width, box.height) / 2 * CLOUD_BUMP_MAX)
        val a = box.width / 2 - bump
        val b = box.height / 2 - bump
        val path = Path().apply { addOval(cx - a, cy - b, cx + a, cy + b, Path.Direction.CW) }
        val n = max(CLOUD_MIN, (perimeter(a, b) / (bump * CLOUD_STEP)).roundToInt())
        for (i in 0 until n) {
            val t = 2 * PI * i / n
            val circle = Path().apply {
                addCircle(cx + a * cos(t).toFloat(), cy + b * sin(t).toFloat(), bump, Path.Direction.CW)
            }
            path.op(circle, Path.Op.UNION)
        }
        if (tip == null || box.contains(tip)) return path
        val angle = atan2((tip.y - cy) / box.height, (tip.x - cx) / box.width)
        val ex = cx + box.width / 2 * cos(angle)
        val ey = cy + box.height / 2 * sin(angle)
        addTrail(path, P(ex, ey), tip, bump)
        return path
    }

    /**
     * Separate dots from the cloud's edge [from] to [tip], the last ending at the tip, with even
     * gaps so none touches the cloud or another dot. A short way shrinks the dots to fit.
     */
    private fun addTrail(path: Path, from: P, tip: P, bump: Float) {
        val length = hypot(tip.x - from.x, tip.y - from.y)
        if (length <= 0f) return
        var radii = TRAIL_SIZE.map { it * bump }
        val needed = radii.sum() * 2 + radii.size * radii[0] * TRAIL_GAP
        if (needed > length) radii = radii.map { it * length / needed }
        val gap = (length - radii.sum() * 2) / radii.size
        val dx = (tip.x - from.x) / length
        val dy = (tip.y - from.y) / length
        var along = 0f
        for (radius in radii) {
            along += gap + radius
            path.addCircle(from.x + dx * along, from.y + dy * along, radius, Path.Direction.CW)
            along += radius
        }
    }

    /** A spiky burst filling [box], with a sharp point out to [tip] if it is outside. */
    fun burst(box: R, tip: P?, size: Float): Path {
        val cx = (box.l + box.r) / 2
        val cy = (box.t + box.b) / 2
        val a = box.width / 2
        val b = box.height / 2
        val n = max(BURST_MIN, (perimeter(a, b) / (size * BURST_STEP)).roundToInt())
        val path = Path()
        for (i in 0 until 2 * n) {
            val t = PI * i / n - PI / 2
            val r = when {
                i % 2 == 1 -> BURST_INNER
                i % SPIKE_CYCLE == SHORT_SPIKE -> BURST_SHORT
                else -> 1f
            }
            val x = cx + a * r * cos(t).toFloat()
            val y = cy + b * r * sin(t).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (tip == null || box.contains(tip)) return path
        val angle = atan2((tip.y - cy) / b, (tip.x - cx) / a)
        val point = Path().apply {
            moveTo(cx + a * BURST_INNER * cos(angle - BURST_BASE), cy + b * BURST_INNER * sin(angle - BURST_BASE))
            lineTo(tip.x, tip.y)
            lineTo(cx + a * BURST_INNER * cos(angle + BURST_BASE), cy + b * BURST_INNER * sin(angle + BURST_BASE))
            close()
        }
        path.op(point, Path.Op.UNION)
        return path
    }

    /** Close enough to an ellipse's edge length to share out its bumps and spikes. */
    private fun perimeter(a: Float, b: Float) = (2 * PI * sqrt((a * a + b * b) / 2)).toFloat()
}
