package com.levinium.photos.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.levinium.photos.ComicViewModel
import com.levinium.photos.model.Comic
import com.levinium.photos.model.ComicPage
import com.levinium.photos.model.ComicStyle
import com.levinium.photos.model.P
import com.levinium.photos.model.PanelShape
import com.levinium.photos.model.PhotoFrame
import com.levinium.photos.render.ComicRender
import kotlin.math.min
import kotlin.math.roundToInt

/** What the comic screen shows and what its controls do. */
class ComicUi(
    val previews: List<Bitmap?>,
    val frames: List<PhotoFrame>,
    val page: ComicPage,
    val style: ComicStyle,
    val picked: Int?,
    val saving: Boolean,
)

class ComicActions(
    val back: () -> Unit,
    val save: () -> Unit,
    val tap: (Int) -> Unit,
    val drag: (Int, Float, Float) -> Unit,
    val restyle: (ComicStyle) -> Unit,
    val photo: PhotoActions,
)

/** Puts several photos together as a comic: a live preview over the layout choices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicScreen(ui: ComicUi, actions: ComicActions, modifier: Modifier = Modifier) {
    BackHandler(onBack = actions.back)
    val ready = ui.previews.none { it == null } && !ui.saving
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        TopAppBar(
            title = { Text("Comic") },
            navigationIcon = {
                IconButton(onClick = actions.back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close comic")
                }
            },
            actions = {
                Button(onClick = actions.save, enabled = ready, modifier = Modifier.padding(end = 8.dp)) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Text(if (ui.saving) "Saving…" else "Save comic", Modifier.padding(start = 6.dp))
                }
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            ComicPreview(ui, actions.tap, actions.drag, Modifier.fillMaxSize())
        }
        val picked = ui.picked
        if (picked == null) {
            ComicOptions(ui.style, actions.restyle)
        } else {
            val choice = PhotoChoice(ui.frames[picked], ui.style.shape == PanelShape.FIT, picked, ui.frames.size)
            PhotoOptions(choice, actions.photo)
        }
    }
}

/** Where the page sits in the preview: [scale] page pixels to screen pixels, from [origin]. */
private class PreviewFit(val page: ComicPage, val scale: Float, val origin: Offset) {
    fun panelAt(at: Offset): Int? {
        val x = (at.x - origin.x) / scale
        val y = (at.y - origin.y) / scale
        return page.panels.indexOfFirst { it.contains(P(x, y)) }.takeIf { it >= 0 }
    }

    companion object {
        fun of(page: ComicPage, size: Size): PreviewFit {
            val scale = min(size.width / page.width, size.height / page.height)
            val origin = Offset((size.width - page.width * scale) / 2, (size.height - page.height * scale) / 2)
            return PreviewFit(page, scale, origin)
        }
    }
}

@Composable
private fun ComicPreview(
    ui: ComicUi,
    onTap: (Int) -> Unit,
    onDrag: (Int, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val page = ui.page
    val tap by rememberUpdatedState(onTap)
    val drag by rememberUpdatedState(onDrag)
    // Set by each draw, read by the gestures: where the page is on screen now.
    val fitNow = remember { arrayOfNulls<PreviewFit>(1) }
    val pickedColor = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .pointerInput(page) {
                detectTapGestures { at -> fitNow[0]?.panelAt(at)?.let(tap) }
            }
            .pointerInput(page) {
                var panel: Int? = null
                detectDragGestures(
                    onDragStart = { at -> panel = fitNow[0]?.panelAt(at) },
                    onDragEnd = { panel = null },
                    onDragCancel = { panel = null },
                ) { change, amount ->
                    val i = panel ?: return@detectDragGestures
                    val f = fitNow[0] ?: return@detectDragGestures
                    change.consume()
                    drag(i, amount.x / f.scale, amount.y / f.scale)
                }
            },
    ) {
        val f = PreviewFit.of(page, size)
        fitNow[0] = f
        drawPage(ui, f, pickedColor)
    }
}

private fun DrawScope.drawPage(ui: ComicUi, f: PreviewFit, pickedColor: Color) {
    val s = f.scale
    fun screen(x: Float, y: Float) = Offset(f.origin.x + x * s, f.origin.y + y * s)
    drawRect(Color(ComicRender.background(ui.style)), f.origin, Size(f.page.width * s, f.page.height * s))
    f.page.panels.forEachIndexed { i, cell ->
        val tl = screen(cell.l, cell.t)
        val dstSize = IntSize(
            (cell.width * s).roundToInt().coerceAtLeast(1),
            (cell.height * s).roundToInt().coerceAtLeast(1),
        )
        val bmp = ui.previews.getOrNull(i)
        if (bmp == null) {
            drawRect(Color.Gray.copy(alpha = 0.3f), tl, Size(cell.width * s, cell.height * s))
        } else {
            val crop = Comic.coverCrop(bmp.width.toFloat(), bmp.height.toFloat(), cell.width, cell.height, ui.frames[i])
            drawImage(
                bmp.asImageBitmap(),
                srcOffset = IntOffset(crop.l.roundToInt(), crop.t.roundToInt()),
                srcSize = IntSize(crop.width.roundToInt().coerceAtLeast(1), crop.height.roundToInt().coerceAtLeast(1)),
                dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = dstSize,
            )
        }
        if (ui.style.outlines) {
            drawRect(
                Color(ComicRender.outline(ui.style)), tl, Size(cell.width * s, cell.height * s),
                style = Stroke(Comic.PANEL * Comic.OUTLINE * s),
            )
        }
        if (ui.picked == i) {
            drawRect(pickedColor, tl, Size(cell.width * s, cell.height * s), style = Stroke(4.dp.toPx()))
        }
    }
}

/** The comic screen's state, read from [vm]. */
fun comicUi(vm: ComicViewModel) =
    ComicUi(vm.previews.toList(), vm.frames.toList(), vm.page, vm.style, vm.picked, vm.saving)

/** The comic screen's controls, acting on [vm]; [onSaved] gets the saved comic. */
fun comicActions(vm: ComicViewModel, onSaved: (android.net.Uri) -> Unit) = ComicActions(
    back = { if (vm.picked != null) vm.picked = null else vm.close() },
    save = { vm.save(onSaved) },
    tap = vm::tap,
    drag = vm::reframe,
    restyle = { vm.style = it },
    photo = PhotoActions(
        move = vm::move,
        adjust = vm::adjust,
        done = { vm.picked = null },
    ),
)
