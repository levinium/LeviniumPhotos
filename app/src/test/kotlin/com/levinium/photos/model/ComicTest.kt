package com.levinium.photos.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ComicTest {

    private val noGaps = ComicStyle(gap = ComicGap.NONE)

    private fun near(want: R, got: R) {
        listOf(want.l to got.l, want.t to got.t, want.r to got.r, want.b to got.b)
            .forEach { (a, b) -> assertEquals(a, b, 0.01f) }
    }

    @Test
    fun gridStretchesTheLastRow() {
        assertEquals(listOf(2, 1), Comic.rows(ComicLayout.GRID, 3))
        assertEquals(listOf(3, 2), Comic.rows(ComicLayout.GRID, 5))
        assertEquals(listOf(3, 3, 3), Comic.rows(ComicLayout.GRID, 9))
        val page = Comic.page(noGaps.copy(layout = ComicLayout.GRID), listOf(1f, 1f, 1f))
        assertEquals(2000f, page.width)
        // The lone last square panel would be 2000 wide: its row is 2000 high.
        near(R(0f, 1000f, 2000f, 3000f), page.panels[2])
    }

    @Test
    fun rowsFitTheirPhotosWithoutCutting() {
        // A wide 2:1 photo beside a square: one row 2000 wide, so 2000 / 3 high.
        val page = Comic.page(noGaps.copy(layout = ComicLayout.ROW), listOf(2f, 1f))
        val h = 2000f / 3
        near(R(0f, 0f, 2 * h, h), page.panels[0])
        near(R(2 * h, 0f, 2000f, h), page.panels[1])
        assertEquals(h, page.height, 0.01f)
    }

    @Test
    fun autoPicksTheBestShapedPage() {
        // Two tall phone shots side by side; two wide photos stacked.
        assertEquals(ComicLayout.ROW, Comic.page(noGaps, listOf(0.5f, 0.5f)).layout)
        assertEquals(ComicLayout.COLUMN, Comic.page(noGaps, listOf(1.6f, 1.6f)).layout)
        assertEquals(ComicLayout.GRID, Comic.page(noGaps, listOf(1f, 1f, 1f, 1f)).layout)
    }

    @Test
    fun panelShapesComeFromThePhotosUnlessFixed() {
        val frames = listOf(PhotoFrame(), PhotoFrame(shape = PhotoShape.SQUARE))
        assertEquals(listOf(1.5f, 1f), Comic.panelAspects(noGaps, listOf(1.5f, 0.75f), frames))
        val fixed = noGaps.copy(shape = PanelShape.TALL)
        assertEquals(listOf(0.75f, 0.75f), Comic.panelAspects(fixed, listOf(1.5f, 0.75f), frames))
    }

    @Test
    fun gapsSurroundEveryPanel() {
        val page = Comic.page(ComicStyle(ComicLayout.ROW, gap = ComicGap.WIDE), listOf(1f, 1f))
        val g = Comic.PANEL * ComicGap.WIDE.fraction
        assertEquals(2 * Comic.PANEL + 3 * g, page.width, 0.01f)
        assertEquals(g, page.panels[0].l, 0.01f)
        assertEquals(page.width - g, page.panels[1].r, 0.01f)
        assertEquals(page.height - g, page.panels[1].b, 0.01f)
    }

    @Test
    fun coverCropFollowsTheFrameAndZoom() {
        // A 2000 x 1000 photo in a square panel: a 1000 x 1000 square, middle, left or right.
        near(R(500f, 0f, 1500f, 1000f), Comic.coverCrop(2000f, 1000f, 300f, 300f, PhotoFrame()))
        near(R(0f, 0f, 1000f, 1000f), Comic.coverCrop(2000f, 1000f, 300f, 300f, PhotoFrame(x = -1f)))
        near(R(1000f, 0f, 2000f, 1000f), Comic.coverCrop(2000f, 1000f, 300f, 300f, PhotoFrame(x = 1f)))
        // Zoomed twice: half of that square, still centred.
        near(R(750f, 250f, 1250f, 750f), Comic.coverCrop(2000f, 1000f, 300f, 300f, PhotoFrame(zoom = 2f)))
    }

    @Test
    fun draggingMovesThePhotoWithTheFingerUntilItsEdge() {
        // Shown 600 wide in a 300 panel: 300 to spare. Dragging right by 150 shows more of the left.
        val moved = Comic.reframed(2000f, 1000f, 300f, 300f, PhotoFrame(), 150f, 40f)
        assertEquals(-1f, moved.x, 0.001f)
        assertEquals(0f, moved.y, 0.001f)
        assertEquals(1f, Comic.reframed(2000f, 1000f, 300f, 300f, PhotoFrame(), -900f, 0f).x, 0.001f)
    }

    @Test
    fun bigComicsAreScaledDown() {
        val page = Comic.page(noGaps.copy(layout = ComicLayout.ROW), List(9) { 1f })
        assertEquals(Comic.MAX_SIDE / 9000f, Comic.exportScale(page), 0.0001f)
    }

    @Test
    fun aCustomCropIsThePanelsWholePhoto() {
        // The right half of a 2000 x 1000 photo: a 1000 x 1000 square panel, showing just that.
        val frame = PhotoFrame(crop = R(0.5f, 0f, 1f, 1f))
        assertEquals(listOf(1f), Comic.panelAspects(noGaps, listOf(2f), listOf(frame)))
        near(R(1000f, 0f, 2000f, 1000f), Comic.coverCrop(2000f, 1000f, 300f, 300f, frame))
        near(R(1250f, 250f, 1750f, 750f), Comic.coverCrop(2000f, 1000f, 300f, 300f, frame.copy(zoom = 2f)))
    }
}
