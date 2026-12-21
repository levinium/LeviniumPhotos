package com.levinium.photos.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import com.levinium.photos.io.ImageIo
import com.levinium.photos.model.Comic
import com.levinium.photos.model.ComicStyle
import com.levinium.photos.model.ComicPage
import com.levinium.photos.model.PhotoFrame
import kotlin.math.max
import kotlin.math.roundToInt

/** Draws a comic at full size for saving. */
object ComicRender {

    /** The background and outline colours of a comic in [style]. */
    fun background(style: ComicStyle) = if (style.dark) Color.BLACK else Color.WHITE
    fun outline(style: ComicStyle) = if (style.dark) Color.WHITE else Color.BLACK

    /**
     * The comic of the photos at [uris], laid out as [page] and each framed by the matching
     * [frames], in [style]. Photos
     * are read one at a time, only as large as their panel needs, to keep memory low.
     */
    fun export(
        context: Context,
        uris: List<Uri>,
        frames: List<PhotoFrame>,
        page: ComicPage,
        style: ComicStyle,
    ): Bitmap {
        val scale = Comic.exportScale(page)
        val out = Bitmap.createBitmap(
            (page.width * scale).roundToInt().coerceAtLeast(1),
            (page.height * scale).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(out)
        canvas.drawColor(background(style))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        page.panels.forEachIndexed { i, cell ->
            val dst = RectF(cell.l * scale, cell.t * scale, cell.r * scale, cell.b * scale)
            // Twice the panel's size is plenty for a sharp cut of any part of the photo.
            val photo = ImageIo.decode(context, uris[i], (max(dst.width(), dst.height()) * 2).roundToInt())
            val crop = Comic.coverCrop(
                photo.width.toFloat(), photo.height.toFloat(), dst.width(), dst.height(), frames[i],
            )
            val src = Rect(crop.l.roundToInt(), crop.t.roundToInt(), crop.r.roundToInt(), crop.b.roundToInt())
            canvas.drawBitmap(photo, src, dst, paint)
            photo.recycle()
        }
        if (style.outlines) {
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = outline(style)
                this.style = Paint.Style.STROKE
                strokeWidth = Comic.PANEL * Comic.OUTLINE * scale
            }
            page.panels.forEach { canvas.drawRect(it.l * scale, it.t * scale, it.r * scale, it.b * scale, line) }
        }
        return out
    }
}
