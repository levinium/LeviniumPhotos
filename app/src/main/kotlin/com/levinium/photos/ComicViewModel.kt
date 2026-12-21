package com.levinium.photos

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.levinium.photos.io.ImageIo
import com.levinium.photos.io.MediaImage
import com.levinium.photos.model.Comic
import com.levinium.photos.model.ComicPage
import com.levinium.photos.model.ComicStyle
import com.levinium.photos.model.PhotoFrame
import com.levinium.photos.model.PhotoShape
import com.levinium.photos.model.R
import com.levinium.photos.render.ComicRender
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Small copies of the photos for the comic's preview: enough for a phone screen. */
private const val PREVIEW_SIDE = 800

private const val KEY_URIS = "comicUris"

/** A comic being put together from several photos; [active] while its screen shows. */
class ComicViewModel(app: Application, private val state: SavedStateHandle) : AndroidViewModel(app) {

    /** The photos in panel order. Kept across process death so the comic screen comes back. */
    val uris = mutableStateListOf<Uri>()

    /** Their preview copies, null while loading or when one could not be read. */
    val previews = mutableStateListOf<Bitmap?>()

    /** How each photo sits in its panel. */
    val frames = mutableStateListOf<PhotoFrame>()

    var style by mutableStateOf(ComicStyle())

    /** The panel picked for adjusting; null when none. */
    var picked by mutableStateOf<Int?>(null)

    /** Whether the crop box shows for the picked photo. */
    var cropping by mutableStateOf(false)

    var saving by mutableStateOf(false)
        private set

    /** A short note for the user, shown once; null when none. */
    var message by mutableStateOf<String?>(null)

    val active get() = uris.isNotEmpty()

    /** The page for the photos as they are now: laid out again whenever a photo's shape changes. */
    val page: ComicPage by derivedStateOf {
        val own = previews.map { b -> b?.let { it.width.toFloat() / it.height } ?: 1f }
        Comic.page(style, Comic.panelAspects(style, own, frames))
    }

    init {
        state.get<ArrayList<Uri>>(KEY_URIS)?.let(::begin)
    }

    fun start(images: List<MediaImage>) = begin(images.take(Comic.MOST).map { it.uri })

    private fun begin(list: List<Uri>) {
        uris.clear()
        uris.addAll(list)
        previews.clear()
        previews.addAll(List(list.size) { null })
        frames.clear()
        frames.addAll(List(list.size) { PhotoFrame() })
        picked = null
        style = ComicStyle()
        state[KEY_URIS] = ArrayList(list)
        list.forEachIndexed { i, uri ->
            viewModelScope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching { ImageIo.decode(getApplication(), uri, PREVIEW_SIDE) }.getOrNull()
                }
                if (i < uris.size && uris[i] == uri) previews[i] = bmp
            }
        }
    }

    fun close() {
        cropping = false
        uris.clear()
        previews.clear()
        frames.clear()
        picked = null
        state.remove<ArrayList<Uri>>(KEY_URIS)
    }

    /** Picks panel [i] for adjusting, or lets it go when it was picked already. */
    fun tap(i: Int) {
        picked = if (picked == i) null else i
    }

    /** Moves the picked photo [by] places earlier (negative) or later in the comic. */
    fun move(by: Int) {
        val a = picked ?: return
        val b = a + by
        if (b !in uris.indices) return
        uris[a] = uris[b].also { uris[b] = uris[a] }
        previews[a] = previews[b].also { previews[b] = previews[a] }
        frames[a] = frames[b].also { frames[b] = frames[a] }
        picked = b
        state[KEY_URIS] = ArrayList(uris)
    }

    /** Changes the picked photo's frame (its shape or zoom). */
    fun adjust(change: (PhotoFrame) -> PhotoFrame) {
        val i = picked ?: return
        frames[i] = change(frames[i])
    }

    /** Zooms the photo in panel [i] by [zoomBy] (a pinch) and moves it by [dx], [dy] page pixels. */
    fun transform(i: Int, dx: Float, dy: Float, zoomBy: Float) {
        val bmp = previews.getOrNull(i) ?: return
        val cell = page.panels.getOrNull(i) ?: return
        val zoomed = frames[i].let { it.copy(zoom = (it.zoom * zoomBy).coerceIn(1f, Comic.MAX_ZOOM)) }
        val w = bmp.width.toFloat()
        frames[i] = Comic.reframed(w, bmp.height.toFloat(), cell.width, cell.height, zoomed, dx, dy)
    }

    /** Sets the picked photo's custom crop ([crop] in fractions; null for none) and closes the crop box. */
    fun applyCrop(crop: R?) {
        cropping = false
        adjust { it.copy(crop = crop, shape = PhotoShape.ORIGINAL, x = 0f, y = 0f, zoom = 1f) }
    }

    /** Saves the comic to Pictures/Edited and hands its Uri to [onSaved]. */
    fun save(onSaved: (Uri) -> Unit) {
        if (saving) return
        saving = true
        val list = uris.toList()
        val framing = frames.toList()
        val layout = page
        val look = style
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = ComicRender.export(getApplication(), list, framing, layout, look)
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    ImageIo.saveNew(getApplication(), bmp, "Comic_$stamp.jpg", "image/jpeg").also { bmp.recycle() }
                }
            }
            saving = false
            result.onSuccess(onSaved).onFailure {
                message = "Could not save the comic: ${it.message ?: it.javaClass.simpleName}"
            }
        }
    }
}
