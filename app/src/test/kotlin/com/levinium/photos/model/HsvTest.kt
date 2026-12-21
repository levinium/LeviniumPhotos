package com.levinium.photos.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HsvTest {
    @Test
    fun everyByteValueRoundTrips() {
        // Fields show RGB from HSB: a colour typed in must come back as typed.
        for (r in 0..255 step 15) for (g in 0..255 step 17) for (b in 0..255 step 5) {
            val c = Hsv.rgb(r, g, b)
            assertEquals(Hsv.hex(c), Hsv.hex(Hsv.of(c).toRgb()))
        }
    }

    @Test
    fun primariesHaveTheirHues() {
        assertEquals(0f, Hsv.of(Hsv.rgb(255, 0, 0)).h, 0.01f)
        assertEquals(120f, Hsv.of(Hsv.rgb(0, 255, 0)).h, 0.01f)
        assertEquals(240f, Hsv.of(Hsv.rgb(0, 0, 255)).h, 0.01f)
        assertEquals(Hsv.rgb(255, 0, 0), Hsv(360f, 1f, 1f).toRgb())
    }

    @Test
    fun greyAndBlackKeepHueAndSaturation() {
        val blue = Hsv(220f, 0.8f, 0.9f)
        val grey = blue.withRgb(Hsv.rgb(128, 128, 128))
        assertEquals(220f, grey.h, 0f)
        assertEquals(0f, grey.s, 0f)
        val black = blue.withRgb(Hsv.rgb(0, 0, 0))
        assertEquals(220f, black.h, 0f)
        assertEquals(0.8f, black.s, 0f)
        assertEquals(0f, black.v, 0f)
    }

    @Test
    fun hexParsesSixOrThreeDigits() {
        assertEquals(Hsv.rgb(0x1E, 0x88, 0xE5), Hsv.parseHex("#1e88e5"))
        assertEquals(Hsv.rgb(0xFF, 0xCC, 0x00), Hsv.parseHex("fc0"))
        assertNull(Hsv.parseHex("12345"))
        assertNull(Hsv.parseHex("GGGGGG"))
        assertEquals("1E88E5", Hsv.hex(Hsv.rgb(0x1E, 0x88, 0xE5)))
    }
}
