package com.levinium.photos.model

import kotlin.math.roundToInt

private const val DEGREES = 360f
private const val SIXTH = 60f
private const val BYTE = 255f
private const val OPAQUE = 0xFF000000.toInt()
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val MASK = 0xFF
private const val RGB_MASK = 0xFFFFFF
private const val HEX_DIGITS = 6
private const val SHORT_HEX = 3
private const val HEX_RADIX = 16
private const val SECTORS = 6
private const val RED_AT = 5
private const val GREEN_AT = 3
private const val BLUE_AT = 1

/**
 * A colour as Photoshop's picker shows it: hue in degrees (0 to 360), saturation and brightness
 * from 0 to 1. Kept as HSB while the picker is open, so the hue survives dragging through grey
 * and black, where RGB would lose it.
 */
data class Hsv(val h: Float, val s: Float, val v: Float) {

    /** The opaque ARGB colour. */
    fun toRgb(): Int {
        val hh = (((h % DEGREES) + DEGREES) % DEGREES) / SIXTH
        // Each channel is v less as much of v * s as its distance round the wheel calls for.
        fun channel(at: Int): Int {
            val k = (at + hh) % SECTORS
            return byte(v - v * s * minOf(k, SECTORS - 2 - k, 1f).coerceAtLeast(0f))
        }
        return rgb(channel(RED_AT), channel(GREEN_AT), channel(BLUE_AT))
    }

    /**
     * [rgb] as HSB, keeping this hue where [rgb] has none (a grey) and this saturation where it
     * is black, so typing 0 into a field and back does not lose them.
     */
    fun withRgb(rgb: Int): Hsv {
        val o = of(rgb)
        return Hsv(
            h = if (o.s > 0f && o.v > 0f) o.h else h,
            s = if (o.v > 0f) o.s else s,
            v = o.v,
        )
    }

    companion object {
        fun of(rgb: Int): Hsv {
            val r = red(rgb) / BYTE
            val g = green(rgb) / BYTE
            val b = blue(rgb) / BYTE
            val max = maxOf(r, g, b)
            val d = max - minOf(r, g, b)
            val h = when {
                d == 0f -> 0f
                max == r -> SIXTH * (((g - b) / d + SECTORS) % SECTORS)
                max == g -> SIXTH * ((b - r) / d + 2)
                else -> SIXTH * ((r - g) / d + SECTORS - 2)
            }
            return Hsv(h, if (max == 0f) 0f else d / max, max)
        }

        fun red(c: Int) = (c shr RED_SHIFT) and MASK
        fun green(c: Int) = (c shr GREEN_SHIFT) and MASK
        fun blue(c: Int) = c and MASK
        fun rgb(r: Int, g: Int, b: Int): Int {
            val red = r.coerceIn(0, MASK) shl RED_SHIFT
            val green = g.coerceIn(0, MASK) shl GREEN_SHIFT
            return OPAQUE or red or green or b.coerceIn(0, MASK)
        }

        /** Six hex digits, upper case, no #. */
        fun hex(c: Int) = "%06X".format(c and RGB_MASK)

        /** The colour typed as hex: 6 digits or 3 (each doubled), with or without #; null if neither. */
        fun parseHex(text: String): Int? {
            var t = text.trim().removePrefix("#")
            if (t.length == SHORT_HEX) t = t.map { "$it$it" }.joinToString("")
            if (t.length != HEX_DIGITS) return null
            return t.toIntOrNull(HEX_RADIX)?.let { OPAQUE or it }
        }

        private fun byte(f: Float) = (f * BYTE).roundToInt()
    }
}
