package com.levinium.photos.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TurnTest {

    private fun near(want: P, got: P) {
        assertEquals("x of $got", want.x, got.x, 0.01f)
        assertEquals("y of $got", want.y, got.y, 0.01f)
    }

    private fun near(want: R, got: R) {
        near(P(want.l, want.t), P(got.l, got.t))
        near(P(want.r, want.b), P(got.r, got.b))
    }

    @Test
    fun aQuarterTurnIsClockwiseWithYDown() {
        // Right of the pivot goes below it.
        near(P(0f, 10f), Turn(P(0f, 0f), 1f, 90f).map(P(10f, 0f)))
        near(P(0f, 20f), Turn(P(0f, 0f), 2f, 90f).map(P(10f, 0f)))
    }

    @Test
    fun aShapeKeepsItsCentreAndTurns() {
        val op = RectOp(1, R(0f, 0f, 40f, 20f), 0, 4f)
        val t = Shapes.turned(op, Turn(P(20f, 10f), 2f, 30f)) as RectOp
        near(R(-20f, -10f, 60f, 30f), t.rect)
        assertEquals(30f, t.angle, 0.01f)
        assertEquals(4f, t.width, 0.01f)
    }

    @Test
    fun aBlurAreaOnlyScales() {
        val op = RegionOp(1, R(0f, 0f, 40f, 20f), RegionMode.BOX)
        near(R(10f, 5f, 30f, 15f), (Shapes.turned(op, Turn(P(20f, 10f), 0.5f, 45f)) as RegionOp).rect)
    }

    @Test
    fun textScalesBySizeAndTurnsItsAxes() {
        val op = TextOp(1, P(10f, 0f), "Hi", 0, 20f)
        val t = Shapes.turned(op, Turn(P(0f, 0f), 1.5f, 90f)) as TextOp
        assertEquals(30f, t.size, 0.01f)
        near(P(0f, 15f), t.at)
        // Text space's x axis now points down the image.
        assertEquals(0f, t.lin[0], 0.001f)
        assertEquals(1f, t.lin[2], 0.001f)
    }

    @Test
    fun aBubblesPointStaysPut() {
        val op = TextOp(1, P(10f, 0f), "Hi", 0, 20f, tail = P(50f, 60f))
        assertEquals(P(50f, 60f), (Shapes.turned(op, Turn(P(0f, 0f), 2f, 30f)) as TextOp).tail)
    }

    @Test
    fun aCornerDragHoldsTheOppositeCorner() {
        val r = R(0f, 0f, 40f, 20f)
        near(R(0f, 0f, 60f, 50f), Shapes.resized(r, 0f, 2, P(60f, 50f), 1f))
        // Dragging the top-left corner past the bottom-right stops at the smallest size.
        near(R(39f, 19f, 40f, 20f), Shapes.resized(r, 0f, 0, P(100f, 100f), 1f))
    }

    @Test
    fun aCornerDragOnATurnedShapeWorksInItsOwnAxes() {
        // A 40 x 20 shape turned a quarter: its bottom-right corner is at bottom-left on the image.
        val r = R(0f, 0f, 40f, 20f)
        val corners = Shapes.corners(r, 90f)
        near(P(10f, 30f), corners[2])
        val grown = Shapes.resized(r, 90f, 2, P(0f, 40f), 1f)
        near(corners[0], Shapes.corners(grown, 90f)[0])
        assertEquals(50f, grown.width, 0.01f)
        assertEquals(30f, grown.height, 0.01f)
    }

    @Test
    fun anglesSnapToQuarterTurns() {
        assertEquals(90f, Angles.snapped(87f, 4f), 0f)
        assertEquals(80f, Angles.snapped(80f, 4f), 0f)
        assertEquals(-170f, Angles.normalized(190f), 0.001f)
    }

    @Test
    fun straighteningTurnsAShapeWithThePhoto() {
        val op = RectOp(1, R(0f, 0f, 40f, 20f), 0, 4f)
        val t = op.mapped(Affine.straighten(100f, 100f, 10f))
        assertEquals(10f, t.angle, 0.01f)
    }
}
