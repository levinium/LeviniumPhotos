package com.levinium.photos.render

import android.graphics.Bitmap
import android.graphics.Color
import com.levinium.photos.model.R
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Picks black or white text for what lies under it. The darkest and lightest parts count, not the
 * average: text over half sky, half forest has to read over both. Where neither reads well (a
 * mid-blue sky, or light and dark together), the letters also get an outline.
 */
object Legible {
    /** The colour, and whether its letters need an outline to read. */
    data class Pick(val white: Boolean, val outline: Boolean) {
        val color get() = if (white) Color.WHITE else Color.BLACK
    }

    /** Below this contrast (WCAG's minimum for body text) the letters are outlined. */
    private const val READS = 4.5f
    /** About this many samples a side, however big the area. */
    private const val SAMPLES = 24
    private const val SHADE = 0.1f
    private const val LIGHT = 0.9f
    private const val FLARE = 0.05f

    /** Linear light of each 8-bit sRGB level. */
    @Suppress("MagicNumber")
    private val LINEAR = FloatArray(256) { i ->
        val c = i / 255f
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }

    /** Black or white, whichever reads better over [area] (bitmap pixels) of [bitmap]. */
    fun over(bitmap: Bitmap, area: R): Pick {
        val l = area.l.roundToInt().coerceIn(0, bitmap.width - 1)
        val t = area.t.roundToInt().coerceIn(0, bitmap.height - 1)
        val r = area.r.roundToInt().coerceIn(l + 1, bitmap.width)
        val b = area.b.roundToInt().coerceIn(t + 1, bitmap.height)
        val step = max(1, max(r - l, b - t) / SAMPLES)
        val lums = ArrayList<Float>()
        for (y in t until b step step) {
            for (x in l until r step step) lums += luminance(bitmap.getPixel(x, y))
        }
        return pick(lums.toFloatArray())
    }

    /**
     * Black or white over these linear luminances: each is judged by its contrast with the part of
     * the area least kind to it, and the better one is outlined if even it falls short.
     */
    fun pick(lums: FloatArray): Pick {
        if (lums.isEmpty()) return Pick(white = false, outline = false)
        val sorted = lums.sortedArray()
        val shade = sorted[(sorted.size * SHADE).toInt()]
        val light = sorted[((sorted.size - 1) * LIGHT).toInt()]
        val blackContrast = (shade + FLARE) / FLARE
        val whiteContrast = (1f + FLARE) / (light + FLARE)
        val white = whiteContrast > blackContrast
        return Pick(white, outline = maxOf(whiteContrast, blackContrast) < READS)
    }

    @Suppress("MagicNumber")
    private fun luminance(c: Int) =
        0.2126f * LINEAR[Color.red(c)] + 0.7152f * LINEAR[Color.green(c)] + 0.0722f * LINEAR[Color.blue(c)]
}
