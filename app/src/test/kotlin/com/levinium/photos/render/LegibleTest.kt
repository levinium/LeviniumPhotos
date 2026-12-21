package com.levinium.photos.render

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegibleTest {
    private fun pick(vararg runs: Pair<Int, Float>) =
        Legible.pick(runs.flatMap { (n, l) -> List(n) { l } }.toFloatArray())

    @Test
    fun whiteOnDarkAndBlackOnLightNeedNoOutline() {
        val dark = pick(100 to 0.02f)
        assertTrue(dark.white)
        assertFalse(dark.outline)
        val light = pick(100 to 0.8f)
        assertFalse(light.white)
        assertFalse(light.outline)
    }

    @Test
    fun aMidBlueSkyIsOutlined() {
        // A mid-blue sky is about 0.15 to 0.2 linear: neither colour reaches 4.5:1 on its own.
        val sky = pick(50 to 0.12f, 50 to 0.2f)
        assertTrue(sky.outline)
    }

    @Test
    fun lightAndDarkTogetherAreOutlined() {
        // A light sky over a dark forest: whichever colour is picked vanishes on part of it.
        val half = pick(40 to 0.01f, 60 to 0.6f)
        assertTrue(half.white)
        assertTrue(half.outline)
    }

    @Test
    fun nothingUnderneathMeansPlainBlack() {
        val none = Legible.pick(FloatArray(0))
        assertFalse(none.white)
        assertFalse(none.outline)
    }
}
