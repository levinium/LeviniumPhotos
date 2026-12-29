package com.levinium.photos.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {
    private val a = listOf<Op>(FlipOp(1, true))
    private val b = a + RotateOp(2, true)
    private val c = b + RotateOp(3, true)

    /** One step made, then a tool opened. */
    private fun inTool() = History().apply {
        push(a)
        beginTool()
    }

    @Test
    fun cancelDropsOnlyTheToolsStepsAndRedoBringsThemBack() {
        val h = inTool()
        h.push(b)
        h.push(c)
        assertEquals(a, h.cancelTool())
        assertTrue(h.canUndo)
        h.redo()
        assertEquals(c, h.redo())
    }

    @Test
    fun cancelWithNothingChangedAddsNoStep() {
        val h = inTool()
        h.cancelTool()
        assertEquals(a, h.current)
        assertEquals(1, h.index)
        assertFalse(h.canRedo)
    }

    @Test
    fun cancelAfterUndoingPastTheStartGoesForwardToIt() {
        val h = inTool()
        h.undo()
        assertEquals(a, h.cancelTool())
        assertEquals(1, h.index)
    }

    @Test
    fun cancelStillReturnsToAStartThatWasEditedAway() {
        val h = inTool()
        h.undo()
        h.push(listOf(RotateOp(9, false)))
        assertEquals(null, h.toolStart)
        assertEquals(a, h.cancelTool())
        assertTrue(h.canUndo)
    }

    @Test
    fun theToolsStartSurvivesASession() {
        val h = inTool()
        h.push(b)
        val json = Session.of("u", 4, "ROTATE", h, emptyList()).encode()
        assertEquals(a, Session.decode(json)!!.history.cancelTool())
        // A session saved before tools could be cancelled goes back to where it was reopened.
        val old = json.replace(",\"toolStart\":1", "")
        assertTrue(old != json)
        assertEquals(b, Session.decode(old)!!.history.cancelTool())
    }
}
