package com.levinium.photos.model

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** How the panels of a comic are arranged. */
enum class ComicLayout(val label: String) {
    /** Whichever of the others gives the best-shaped page for these photos. */
    AUTO("Auto"),
    ROW("Row"),
    COLUMN("Column"),
    GRID("Grid"),

    /** The first photo across the top, the others in a row below it. */
    FEATURE("Big first"),
}

/** The shape of every panel; [FIT] gives each its own photo's shape. [aspect] is width over height. */
enum class PanelShape(val label: String, val aspect: Float) {
    FIT("Fit photos", 0f),
    SQUARE("Square panels", 1f),
    TALL("Tall panels", 3f / 4f),
    WIDE("Wide panels", 4f / 3f),
}

/** The shape one photo is cut to when panels fit their photos. [aspect] 0 keeps its own shape. */
enum class PhotoShape(val label: String, val aspect: Float) {
    ORIGINAL("Original", 0f),
    SQUARE("Square", 1f),
    TALL("Tall", 3f / 4f),
    WIDE("Wide", 16f / 9f),
}

/** The space between panels and round the edge, as a share of a panel's width. */
enum class ComicGap(val label: String, val fraction: Float) {
    NONE("No gaps", 0f),
    THIN("Thin gaps", 0.025f),
    WIDE("Wide gaps", 0.06f),
}

/** Everything about a comic's look except its photos. */
data class ComicStyle(
    val layout: ComicLayout = ComicLayout.AUTO,
    val shape: PanelShape = PanelShape.FIT,
    val gap: ComicGap = ComicGap.THIN,
    val dark: Boolean = false,
    val outlines: Boolean = true,
)

/**
 * How one photo sits in its panel. [x] and [y] (-1 to 1) say which part shows when it is cut:
 * -1 keeps the left or top edge, 0 the middle, 1 the right or bottom. [zoom] (1 and up) shows
 * less of it, larger. [shape] is the shape it is cut to when panels fit their photos. [crop], when
 * set, is the part of the photo the user boxed in, as fractions of its width and height: the
 * panel shows only that, as if it were the whole photo.
 */
data class PhotoFrame(
    val x: Float = 0f,
    val y: Float = 0f,
    val zoom: Float = 1f,
    val shape: PhotoShape = PhotoShape.ORIGINAL,
    val crop: R? = null,
)

/** A comic's size and where each panel goes, in page pixels; [layout] is never AUTO. */
data class ComicPage(val width: Float, val height: Float, val panels: List<R>, val layout: ComicLayout)

/** Comic layout maths, free of Android types so it can be unit tested. */
object Comic {
    /** The most photos one comic takes. */
    const val MOST = 9

    /** A panel's width in page pixels before the page is scaled to [MAX_SIDE]. */
    const val PANEL = 1000f

    /** The longest side of a saved comic, in pixels. */
    const val MAX_SIDE = 4096f

    /** Outline width, times a panel's width. */
    const val OUTLINE = 0.006f

    /** The most a photo can be zoomed in its panel. */
    const val MAX_ZOOM = 4f

    /** The page shape Auto aims for: a little taller than wide, which suits a phone screen and posts. */
    private const val TARGET_ASPECT = 0.8f

    /** The narrowest panel shape allowed, so a sliver of a photo cannot make a page miles high. */
    private const val NARROWEST = 0.05f

    /** Auto picks Big first only when its page is clearly better shaped than a plain grid's. */
    private const val FEATURE_BIAS = 0.3f

    /** The number of panels in each row, top to bottom; [layout] is not AUTO. */
    fun rows(layout: ComicLayout, count: Int): List<Int> = when (layout) {
        ComicLayout.ROW, ComicLayout.AUTO -> listOf(count)
        ComicLayout.COLUMN -> List(count) { 1 }
        ComicLayout.GRID -> {
            val cols = ceil(sqrt(count.toFloat())).toInt()
            (0 until count).chunked(cols).map { it.size }
        }
        ComicLayout.FEATURE -> if (count < 2) listOf(count) else listOf(1, count - 1)
    }.filter { it > 0 }

    /** Photo [i]'s panel shape: its cut shape, or its own ([photoAspects]) when kept whole. */
    fun panelAspects(style: ComicStyle, photoAspects: List<Float>, frames: List<PhotoFrame>): List<Float> =
        photoAspects.mapIndexed { i, own ->
            when {
                style.shape != PanelShape.FIT -> style.shape.aspect
                (frames.getOrNull(i)?.shape?.aspect ?: 0f) > 0f -> frames[i].shape.aspect
                else -> frames.getOrNull(i)?.crop?.let { own * it.width / it.height } ?: own
            }
        }

    /**
     * The page for photos whose panels have [aspects] (width over height). With AUTO, every
     * arrangement is tried and the one whose page is closest to [TARGET_ASPECT] wins.
     */
    fun page(style: ComicStyle, aspects: List<Float>): ComicPage {
        if (aspects.isEmpty()) return ComicPage(1f, 1f, emptyList(), ComicLayout.ROW)
        if (style.layout != ComicLayout.AUTO) return arrange(style.layout, style.gap, aspects)
        val tries = listOf(ComicLayout.ROW, ComicLayout.COLUMN, ComicLayout.GRID, ComicLayout.FEATURE)
            .filter { it != ComicLayout.FEATURE || aspects.size > 2 }
            .map { arrange(it, style.gap, aspects) }
        return tries.minBy {
            abs(ln(it.width / it.height / TARGET_ASPECT)) + if (it.layout == ComicLayout.FEATURE) FEATURE_BIAS else 0f
        }
    }

    /**
     * Lays the panels out in rows. Each row is as wide as the page and as high as makes its
     * panels, side by side at their [aspects], fill that width: rows of wide photos come out low,
     * rows of tall ones high, and nothing is cut to fit the layout.
     */
    private fun arrange(layout: ComicLayout, gap: ComicGap, aspects: List<Float>): ComicPage {
        val rows = rows(layout, aspects.size)
        val g = PANEL * gap.fraction
        val cols = rows.max()
        val width = cols * PANEL + (cols + 1) * g
        val panels = ArrayList<R>(aspects.size)
        var t = g
        var first = 0
        for (n in rows) {
            val row = aspects.subList(first, first + n).map { it.coerceAtLeast(NARROWEST) }
            val h = (width - (n + 1) * g) / row.sum()
            var l = g
            for (a in row) {
                panels += R(l, t, l + a * h, t + h)
                l += a * h + g
            }
            t += h + g
            first += n
        }
        return ComicPage(width, t, panels, layout)
    }

    /** The scale that brings [page] within [MAX_SIDE] pixels on its longest side. */
    fun exportScale(page: ComicPage): Float = minOf(1f, MAX_SIDE / max(page.width, page.height))

    /** The part of a [srcW] x [srcH] photo the panel may show: its custom crop, or all of it. */
    private fun area(srcW: Float, srcH: Float, frame: PhotoFrame): R =
        frame.crop?.let { R(it.l * srcW, it.t * srcH, it.r * srcW, it.b * srcH) } ?: R(0f, 0f, srcW, srcH)

    /** The part of a [srcW] x [srcH] photo that fills a [cellW] x [cellH] panel, framed by [frame]. */
    fun coverCrop(srcW: Float, srcH: Float, cellW: Float, cellH: Float, frame: PhotoFrame): R {
        val a = area(srcW, srcH, frame)
        val scale = max(cellW / a.width, cellH / a.height) * frame.zoom.coerceIn(1f, MAX_ZOOM)
        val w = cellW / scale
        val h = cellH / scale
        val l = a.l + (a.width - w) * (frame.x.coerceIn(-1f, 1f) + 1) / 2
        val t = a.t + (a.height - h) * (frame.y.coerceIn(-1f, 1f) + 1) / 2
        return R(l, t, l + w, t + h)
    }

    /**
     * [frame] after the photo is dragged by [dx], [dy] page pixels in its [cellW] x [cellH] panel:
     * the photo follows the finger as far as it has edges to spare.
     */
    fun reframed(
        srcW: Float,
        srcH: Float,
        cellW: Float,
        cellH: Float,
        frame: PhotoFrame,
        dx: Float,
        dy: Float,
    ): PhotoFrame {
        val a = area(srcW, srcH, frame)
        val scale = max(cellW / a.width, cellH / a.height) * frame.zoom.coerceIn(1f, MAX_ZOOM)
        val spareX = a.width * scale - cellW
        val spareY = a.height * scale - cellH
        val x = if (spareX > 0) frame.x - 2 * dx / spareX else 0f
        val y = if (spareY > 0) frame.y - 2 * dy / spareY else 0f
        return frame.copy(x = x.coerceIn(-1f, 1f), y = y.coerceIn(-1f, 1f))
    }
}
