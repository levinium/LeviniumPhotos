package com.levinium.photos.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.levinium.photos.model.AdjustOp
import com.levinium.photos.model.ArrowOp
import com.levinium.photos.model.BubbleKind
import com.levinium.photos.model.DrawOp
import com.levinium.photos.model.EraseOp
import com.levinium.photos.model.Geometry
import com.levinium.photos.model.Op
import com.levinium.photos.model.P
import com.levinium.photos.model.R
import com.levinium.photos.model.RectOp
import com.levinium.photos.model.RegionMode
import com.levinium.photos.model.RegionOp
import com.levinium.photos.model.ShapeKind
import com.levinium.photos.model.StepOp
import com.levinium.photos.model.StrokeKind
import com.levinium.photos.model.StrokeOp
import com.levinium.photos.model.TextOp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val HIGHLIGHTER_ALPHA = 0x66
private const val ARROW_HEAD_ANGLE = 0.5
private const val ARROW_HEAD_FACTOR = 4.5f
private const val ARROW_HEAD_MIN = 18f
private const val PIXELATE_BLOCKS = 60
private const val BLUR_DOWNSCALE = 8
private const val MIN_BLOCK = 4
private const val ALPHA_SHIFT = 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val BYTE = 0xFF
private const val BLUR_RADIUS = 3
private const val BLUR_PASSES = 3
private const val TEXT_SHADOW_RADIUS = 0.08f
private const val LINE_SPACING = 1.2f
private const val TEXT_PAD = 0.3f
/** Outlined plain text: the outline's width, times the text size. */
private const val TEXT_LINE = 0.14f
/** Speech bubble: corner radius and outline width, times the text size. */
private const val BUBBLE_RADIUS = 0.7f
private const val BUBBLE_LINE = 0.09f
/** The corner radius at most, times the box's shorter side. */
private const val BUBBLE_ROUND_MAX = 0.4f
/** Half the width of a bubble's point where it leaves the box, times the box's shorter side. */
private const val BUBBLE_BASE = 0.15f
/** The same half width's limits, times the text size. */
private const val BUBBLE_BASE_MIN = 0.2f
private const val BUBBLE_BASE_MAX = 0.45f
/** How far the point's base leans from the middle towards the tail, as a share of the distance. */
private const val BUBBLE_LEAN = 0.3f

/** Blur of a bubble's shadow, and half its drop, as a share of the text size. */
private const val BUBBLE_SHADOW = 0.25f
private const val BUBBLE_SHADOW_COLOR = 0x5A000000

/** Paler text colours than this would vanish on a white bubble, so they fall back to black. */
private const val PLAIN_TEXT_MAX_LUMINANCE = 0.8f
/** A whisper's dashes, a sound's slant and its outline, times the text size. */
private const val WHISPER_DASH = 0.35f
private const val WHISPER_GAP = 0.25f
private const val SOUND_SLANT = -0.2f
private const val SOUND_LINE = 0.25f
private const val SOUND_SCALE = 1.8f
/** A caption box is pale yellow unless filled with the colour, as narration is in comics. */
private const val CAPTION_FILL = 0xFFFFF3B0.toInt()
private const val CORNER_FRACTION = 0.18f
private const val STEP_RING = 0.1f
private const val STEP_DIGIT_ONE = 1.1f
private const val STEP_DIGIT_TWO = 0.85f
private const val CONTRAST_SPLIT = 0.6f

/** Renders the edit model. Every call is pure: the source bitmap is never modified. */
object Renderer {

    /**
     * The full oriented image with every op applied except the crop. The editor shows this and
     * frames the crop on top; export crops it with [export].
     *
     * [source] is the original bitmap or a copy of it scaled by [scale]; the result is the
     * oriented image scaled by [scale]. Op coordinates are always full-resolution source pixels.
     * [vignetteArea] (oriented pixels) frames the vignette, normally the crop. [checkCancelled]
     * runs between steps and throws to abandon a render nobody wants any more.
     */
    fun renderOriented(
        source: Bitmap,
        ops: List<Op>,
        geometry: Geometry,
        scale: Float = 1f,
        vignetteArea: R? = null,
        checkCancelled: () -> Unit = {},
    ): Bitmap {
        val out = createBitmap(
            max(1, (geometry.width * scale).roundToInt()),
            max(1, (geometry.height * scale).roundToInt()),
        )
        // Pixel canvas for region effects; scaled canvas for everything in source coordinates.
        val pixels = Canvas(out)
        val canvas = Canvas(out)
        canvas.scale(scale, scale)
        canvas.save()
        canvas.concat(geometry.imageMatrix)
        val srcRect = RectF(0f, 0f, geometry.srcWidth.toFloat(), geometry.srcHeight.toFloat())
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, srcRect, smooth)
        drawErases(canvas, ops, smooth)
        canvas.restore()
        // The colour step applies to the photo, never to annotations drawn on top of it.
        (ops.lastOrNull { it is AdjustOp } as AdjustOp?)?.let { adjust ->
            val area = (vignetteArea ?: R(0f, 0f, geometry.width.toFloat(), geometry.height.toFloat())).scaled(scale)
            Adjuster.apply(out, adjust, area, checkCancelled)
        }
        val shortSide = min(geometry.srcWidth, geometry.srcHeight)
        for (op in ops) {
            checkCancelled()
            when (op) {
                is RegionOp -> {
                    val rect = geometry.toOriented(op.rect).scaled(scale)
                    applyRegion(out, pixels, rect, op.mode, shortSide, scale)
                }
                is DrawOp -> {
                    canvas.save()
                    canvas.concat(geometry.matrix)
                    drawOp(canvas, op)
                    canvas.restore()
                }
                else -> Unit
            }
        }
        return out
    }

    private fun R.scaled(s: Float) = R(l * s, t * s, r * s, b * s)

    /** Erase patches, in source pixels before straightening: they are part of the photo. */
    private fun drawErases(canvas: Canvas, ops: List<Op>, paint: Paint) {
        for (op in ops) {
            if (op !is EraseOp) continue
            canvas.drawBitmap(Patches.bitmap(op), null, RectF(op.rect.l, op.rect.t, op.rect.r, op.rect.b), paint)
        }
    }

    /**
     * [area] (source pixels) of the full-resolution [source] with the erases in [ops] on it, scaled
     * by [scale]: what the object eraser sees. No straighten, colour or annotations.
     */
    fun photoArea(source: Bitmap, ops: List<Op>, area: R, scale: Float): Bitmap {
        val out = createBitmap(max(1, (area.width * scale).roundToInt()), max(1, (area.height * scale).roundToInt()))
        val canvas = Canvas(out)
        canvas.scale(scale, scale)
        canvas.translate(-area.l, -area.t)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, 0f, 0f, smooth)
        drawErases(canvas, ops, smooth)
        return out
    }

    fun export(source: Bitmap, ops: List<Op>): Bitmap {
        val geometry = Geometry(source.width, source.height, ops)
        val c = geometry.orientedCrop(ops)
        val full = renderOriented(source, ops, geometry, 1f, c)
        val l = c.l.roundToInt().coerceIn(0, full.width - 1)
        val t = c.t.roundToInt().coerceIn(0, full.height - 1)
        val w = (c.r.roundToInt() - l).coerceIn(1, full.width - l)
        val h = (c.b.roundToInt() - t).coerceIn(1, full.height - t)
        if (l == 0 && t == 0 && w == full.width && h == full.height) return full
        return Bitmap.createBitmap(full, l, t, w, h)
    }

    /** Draws an annotation op in source coordinates. Region ops are drawn by [applyRegion]. */
    fun drawOp(canvas: Canvas, op: DrawOp) {
        when (op) {
            is StrokeOp -> drawStroke(canvas, op)
            is RectOp -> drawShape(canvas, op)
            is StepOp -> drawStep(canvas, op)
            is ArrowOp -> drawArrow(canvas, op)
            is TextOp -> drawText(canvas, op)
            is RegionOp -> Unit
        }
    }

    fun strokePaint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun drawStroke(canvas: Canvas, op: StrokeOp) {
        val paint = strokePaint(op.color, op.width)
        if (op.kind == StrokeKind.HIGHLIGHTER) {
            paint.alpha = HIGHLIGHTER_ALPHA
            paint.strokeCap = Paint.Cap.SQUARE
        }
        val pts = op.points
        if (pts.isEmpty()) return
        if (pts.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(pts[0].x, pts[0].y, op.width / 2, paint)
            return
        }
        val path = Path()
        path.moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) {
            // Quadratic through midpoints smooths the finger's polyline.
            val prev = pts[i - 1]
            val cur = pts[i]
            path.quadTo(prev.x, prev.y, (prev.x + cur.x) / 2, (prev.y + cur.y) / 2)
        }
        path.lineTo(pts.last().x, pts.last().y)
        canvas.drawPath(path, paint)
    }

    private fun drawShape(canvas: Canvas, op: RectOp) {
        val paint = strokePaint(op.color, op.width)
        if (op.filled) paint.style = Paint.Style.FILL
        val r = op.rect
        canvas.save()
        canvas.rotate(op.angle, (r.l + r.r) / 2, (r.t + r.b) / 2)
        when (op.shape) {
            ShapeKind.RECT -> canvas.drawRect(r.l, r.t, r.r, r.b, paint)
            ShapeKind.ROUNDED -> {
                val corner = min(r.width, r.height) * CORNER_FRACTION
                canvas.drawRoundRect(r.l, r.t, r.r, r.b, corner, corner, paint)
            }
            ShapeKind.ELLIPSE -> canvas.drawOval(r.l, r.t, r.r, r.b, paint)
        }
        canvas.restore()
    }

    private fun drawStep(canvas: Canvas, op: StepOp) {
        val ink = contrast(op.color)
        canvas.save()
        canvas.translate(op.at.x, op.at.y)
        canvas.concat(linearMatrix(op.lin))
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = op.color }
        canvas.drawCircle(0f, 0f, op.radius, fill)
        val ring = strokePaint(ink, op.radius * STEP_RING)
        canvas.drawCircle(0f, 0f, op.radius - ring.strokeWidth / 2, ring)
        val label = op.number.toString()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            textSize = op.radius * if (label.length < 2) STEP_DIGIT_ONE else STEP_DIGIT_TWO
        }
        canvas.drawText(label, 0f, -(text.ascent() + text.descent()) / 2, text)
        canvas.restore()
    }

    private fun linearMatrix(lin: List<Float>) = Matrix().apply {
        setValues(floatArrayOf(lin[0], lin[1], 0f, lin[2], lin[3], 0f, 0f, 0f, 1f))
    }

    /** Black or white, whichever reads better on [c]. */
    fun contrast(c: Int) = if (luminance(c) > CONTRAST_SPLIT) Color.BLACK else Color.WHITE

    private fun drawArrow(canvas: Canvas, op: ArrowOp) {
        val paint = strokePaint(op.color, op.width)
        val angle = atan2((op.to.y - op.from.y).toDouble(), (op.to.x - op.from.x).toDouble())
        val head = max(ARROW_HEAD_MIN, op.width * ARROW_HEAD_FACTOR)
        val back = head * cos(ARROW_HEAD_ANGLE).toFloat()
        // Stop the shaft inside the head so its round cap does not poke through the tip.
        val shaftEndX = op.to.x - (back * cos(angle)).toFloat()
        val shaftEndY = op.to.y - (back * sin(angle)).toFloat()
        canvas.drawLine(op.from.x, op.from.y, shaftEndX, shaftEndY, paint)
        val path = Path().apply {
            moveTo(op.to.x, op.to.y)
            lineTo(
                op.to.x - (head * cos(angle - ARROW_HEAD_ANGLE)).toFloat(),
                op.to.y - (head * sin(angle - ARROW_HEAD_ANGLE)).toFloat(),
            )
            lineTo(
                op.to.x - (head * cos(angle + ARROW_HEAD_ANGLE)).toFloat(),
                op.to.y - (head * sin(angle + ARROW_HEAD_ANGLE)).toFloat(),
            )
            close()
        }
        paint.style = Paint.Style.FILL_AND_STROKE
        canvas.drawPath(path, paint)
    }

    /** The letters' size: a sound effect's are bigger than the text size, as comic lettering is. */
    private fun lettering(op: TextOp) =
        if (op.isBubble && op.kind == BubbleKind.SOUND) op.size * SOUND_SCALE else op.size

    fun textPaint(op: TextOp) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = lettering(op)
        isFakeBoldText = true
        if (op.isBubble && op.kind == BubbleKind.SOUND) {
            color = op.color
            textSkewX = SOUND_SLANT
        } else if (op.isBubble) {
            // In a plain white bubble the colour goes to the text, so choosing one always shows.
            val lined = op.outline || op.kind == BubbleKind.WHISPER
            val plain = !op.background && !lined && luminance(op.color) < PLAIN_TEXT_MAX_LUMINANCE
            color = if (plain) op.color else contrast(bubbleFill(op))
        } else if (op.background) {
            color = contrast(op.color)
        } else if (op.outlineLetters) {
            // The outline (drawLetterLine) does what the glow would.
            color = op.color
        } else {
            color = op.color
            val shadow = if (luminance(op.color) > 0.5f) Color.argb(200, 0, 0, 0) else Color.argb(200, 255, 255, 255)
            setShadowLayer(op.size * TEXT_SHADOW_RADIUS, 0f, 0f, shadow)
        }
    }

    /** The text-space box a text op covers, background included: for drawing and hit testing. */
    fun textBox(op: TextOp): R {
        val paint = textPaint(op)
        val lines = op.text.split('\n')
        val w = lines.maxOf { paint.measureText(it) }
        val box = R(0f, 0f, w, lettering(op) * LINE_SPACING * lines.size)
        return when {
            op.isBubble -> BubbleShapes.box(op.kind, box, op.size)
            op.background -> box.inflate(op.size * TEXT_PAD)
            op.outlineLetters -> box.inflate(op.size * TEXT_LINE / 2)
            else -> box
        }
    }

    /** The bubble's colour: white (a caption pale yellow) unless it is filled with the op's colour. */
    private fun bubbleFill(op: TextOp) = when {
        op.background -> op.color
        op.kind == BubbleKind.CAPTION -> CAPTION_FILL
        else -> Color.WHITE
    }

    /** The source-pixel bounds of a text op, a speech bubble's point included. */
    fun textBounds(op: TextOp): R {
        val r = bodyBounds(op)
        val tail = op.pointer ?: return r
        return R(min(r.l, tail.x), min(r.t, tail.y), max(r.r, tail.x), max(r.b, tail.y))
    }

    /** The source-pixel bounds of the text's box, without a bubble's point. */
    fun bodyBounds(op: TextOp): R {
        val box = textBox(op)
        val rf = RectF(box.l, box.t, box.r, box.b)
        textMatrix(op).mapRect(rf)
        return R(rf.left, rf.top, rf.right, rf.bottom)
    }

    /** [p] (source pixels) in the op's text space. */
    fun toTextSpace(op: TextOp, p: P): P {
        val inv = Matrix()
        textMatrix(op).invert(inv)
        val pts = floatArrayOf(p.x, p.y)
        inv.mapPoints(pts)
        return P(pts[0], pts[1])
    }

    /**
     * A speech bubble's outline in text space: the rounded box, joined by a slim point to the tail.
     * The point leaves the side facing the tail, near the middle, as in Snipium.
     */
    private fun bubblePath(op: TextOp, box: R): Path? {
        val tip = op.pointer?.let { toTextSpace(op, it) }
        return when (op.kind) {
            BubbleKind.SPEECH, BubbleKind.WHISPER -> speechPath(op, box, tip)
            BubbleKind.THOUGHT -> BubbleShapes.cloud(box, tip, op.size)
            BubbleKind.SHOUT -> BubbleShapes.burst(box, tip, op.size)
            BubbleKind.CAPTION -> BubbleShapes.caption(box, op.size)
            BubbleKind.SOUND -> null
        }
    }

    private fun speechPath(op: TextOp, box: R, tip: P?): Path {
        val radius = min(op.size * BUBBLE_RADIUS, min(box.width, box.height) * BUBBLE_ROUND_MAX)
        val body = Path().apply { addRoundRect(box.l, box.t, box.r, box.b, radius, radius, Path.Direction.CW) }
        if (tip == null || box.contains(tip)) return body
        val cx = (box.l + box.r) / 2
        val cy = (box.t + box.b) / 2
        val dx = tip.x - cx
        val dy = tip.y - cy
        val half = (min(box.width, box.height) * BUBBLE_BASE)
            .coerceIn(op.size * BUBBLE_BASE_MIN, op.size * BUBBLE_BASE_MAX)
        val point = Path()
        if (abs(dx) / max(1f, box.width) > abs(dy) / max(1f, box.height)) {
            val x = if (dx > 0) box.r - 1 else box.l + 1
            val y = safeClamp(cy + dy * BUBBLE_LEAN, box.t + radius + half, box.b - radius - half)
            point.moveTo(x, y - half)
            point.lineTo(tip.x, tip.y)
            point.lineTo(x, y + half)
        } else {
            val y = if (dy > 0) box.b - 1 else box.t + 1
            val x = safeClamp(cx + dx * BUBBLE_LEAN, box.l + radius + half, box.r - radius - half)
            point.moveTo(x - half, y)
            point.lineTo(tip.x, tip.y)
            point.lineTo(x + half, y)
        }
        point.close()
        body.op(point, Path.Op.UNION)
        return body
    }

    private fun safeClamp(v: Float, lo: Float, hi: Float) = if (lo > hi) (lo + hi) / 2 else v.coerceIn(lo, hi)

    fun textMatrix(op: TextOp): Matrix = Matrix().apply {
        setValues(floatArrayOf(op.lin[0], op.lin[1], op.at.x, op.lin[2], op.lin[3], op.at.y, 0f, 0f, 1f))
    }

    private fun drawText(canvas: Canvas, op: TextOp) {
        val paint = textPaint(op)
        canvas.save()
        canvas.concat(textMatrix(op))
        val path = if (op.isBubble) bubblePath(op, textBox(op)) else null
        if (op.isBubble && op.kind == BubbleKind.SOUND) {
            drawLetterLine(canvas, op, paint, op.size * SOUND_LINE)
        } else if (!op.isBubble && !op.background && op.outlineLetters) {
            drawLetterLine(canvas, op, paint, op.size * TEXT_LINE)
        } else if (path != null) {
            drawBubble(canvas, op, path)
        } else if (op.background) {
            val box = textBox(op)
            val corner = op.size * TEXT_PAD
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = op.color }
            canvas.drawRoundRect(box.l, box.t, box.r, box.b, corner, corner, fill)
        }
        var y = -paint.ascent()
        for (line in op.text.split('\n')) {
            canvas.drawText(line, 0f, y, paint)
            y += lettering(op) * LINE_SPACING
        }
        canvas.restore()
    }

    /** A bubble's body: filled, with its shadow, and outlined (dashed for a whisper). */
    private fun drawBubble(canvas: Canvas, op: TextOp, path: Path) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bubbleFill(op)
            // A soft shadow lifts the bubble off a busy photo.
            if (op.shadow) {
                setShadowLayer(op.size * BUBBLE_SHADOW, 0f, op.size * BUBBLE_SHADOW / 2, BUBBLE_SHADOW_COLOR)
            }
        }
        canvas.drawPath(path, fill)
        if (!op.background && op.kind == BubbleKind.WHISPER) {
            val dash = floatArrayOf(op.size * WHISPER_DASH, op.size * WHISPER_GAP)
            val line = strokePaint(op.color, max(2f, op.size * BUBBLE_LINE)).apply {
                pathEffect = DashPathEffect(dash, 0f)
            }
            canvas.drawPath(path, line)
        } else if (!op.background && op.outline) {
            canvas.drawPath(path, strokePaint(op.color, max(2f, op.size * BUBBLE_LINE)))
        }
    }

    /**
     * Outlines the letters [width] wide in the colour that stands out from theirs, drawn under them:
     * a sound effect's lettering (with its shadow), or outlined plain text.
     */
    private fun drawLetterLine(canvas: Canvas, op: TextOp, fill: Paint, width: Float) {
        val line = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeJoin = Paint.Join.ROUND
            color = contrast(op.color)
            if (op.shadow) setShadowLayer(op.size * BUBBLE_SHADOW, 0f, op.size * BUBBLE_SHADOW / 2, BUBBLE_SHADOW_COLOR)
        }
        var y = -fill.ascent()
        for (text in op.text.split('\n')) {
            canvas.drawText(text, 0f, y, line)
            y += lettering(op) * LINE_SPACING
        }
    }

    private fun luminance(c: Int) =
        (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

        /**
     * Blurs or pixelates [rectO] (bitmap pixels) of [out] in place. Block size and blur radius
     * follow the full-resolution [shortSide] times [scale], so a preview looks like the export.
     */
    private fun applyRegion(out: Bitmap, canvas: Canvas, rectO: R, mode: RegionMode, shortSide: Int, scale: Float) {
        val l = rectO.l.roundToInt().coerceIn(0, out.width)
        val t = rectO.t.roundToInt().coerceIn(0, out.height)
        val r = rectO.r.roundToInt().coerceIn(0, out.width)
        val b = rectO.b.roundToInt().coerceIn(0, out.height)
        val w = r - l
        val h = b - t
        if (w < 2 || h < 2) return
        if (mode == RegionMode.BOX) {
            canvas.drawRect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat(), Paint().apply { color = Color.BLACK })
            return
        }
        val patch = Bitmap.createBitmap(out, l, t, w, h)
        val processed = when (mode) {
            RegionMode.BOX -> return
            RegionMode.PIXELATE -> {
                val block = max(1, (max(MIN_BLOCK, shortSide / PIXELATE_BLOCKS) * scale).roundToInt())
                patch.copy(Bitmap.Config.ARGB_8888, true).also { pixelate(it, block) }
            }
            RegionMode.BLUR -> {
                val factor = max(1, (BLUR_DOWNSCALE * scale).roundToInt())
                val small = patch.scale(max(1, w / factor), max(1, h / factor), true)
                boxBlur(small)
                small.scale(w, h, true)
            }
        }
        canvas.drawBitmap(processed, null, Rect(l, t, r, b), null)
    }

    /** Replaces each [block] x [block] square of [bmp] with its average colour, in place. */
    private fun pixelate(bmp: Bitmap, block: Int) {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        for (by in 0 until h step block) {
            for (bx in 0 until w step block) {
                fillBlockAverage(px, w, bx, by, min(bx + block, w), min(by + block, h))
            }
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun fillBlockAverage(px: IntArray, stride: Int, x0: Int, y0: Int, x1: Int, y1: Int) {
        var a = 0L
        var r = 0L
        var g = 0L
        var b = 0L
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val c = px[y * stride + x]
                a += c ushr ALPHA_SHIFT
                r += (c shr RED_SHIFT) and BYTE
                g += (c shr GREEN_SHIFT) and BYTE
                b += c and BYTE
            }
        }
        val n = (x1 - x0) * (y1 - y0)
        val avg = ((a / n).toInt() shl ALPHA_SHIFT) or ((r / n).toInt() shl RED_SHIFT) or
            ((g / n).toInt() shl GREEN_SHIFT) or (b / n).toInt()
        for (y in y0 until y1) px.fill(avg, y * stride + x0, y * stride + x1)
    }

    /** In-place separable box blur, several passes, which approximates a Gaussian. */
    private fun boxBlur(bmp: Bitmap) {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(px.size)
        repeat(BLUR_PASSES) {
            blurPass(px, tmp, w, h, horizontal = true)
            blurPass(tmp, px, w, h, horizontal = false)
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        for (line in 0 until lines) {
            for (i in 0 until len) {
                var a = 0
                var rr = 0
                var g = 0
                var bb = 0
                var n = 0
                for (k in -BLUR_RADIUS..BLUR_RADIUS) {
                    val j = (i + k).coerceIn(0, len - 1)
                    val c = if (horizontal) src[line * w + j] else src[j * w + line]
                    a += c ushr 24
                    rr += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    bb += c and 0xFF
                    n++
                }
                val idx = if (horizontal) line * w + i else i * w + line
                dst[idx] = ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (bb / n)
            }
        }
    }
}
