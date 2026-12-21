package com.levinium.photos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.levinium.photos.model.DrawOp
import com.levinium.photos.model.Hsv
import com.levinium.photos.model.withReplaced

private const val MAX_RECENT = 8

/**
 * The full colour picker is open on [start]. It recolours the picked mark [opId], or sets the
 * tool's colour when that is null.
 */
class ColorPick(val start: Int, val opId: Long?)

/** The full colour picker's state, kept by the editor. */
class ColorPickerState {
    /** Set while the picker is open. */
    var pick by mutableStateOf<ColorPick?>(null)

    /** The colour the picker shows, kept as HSB so the hue survives grey and black. */
    var hsv by mutableStateOf(Hsv(0f, 0f, 0f))

    /** The next touch on the photo takes its colour for the picker. */
    var eyedropping by mutableStateOf(false)

    /** Colours used from the picker, newest first, for this run of the app. */
    val recent = mutableStateListOf<Int>()

    fun close() {
        pick = null
        eyedropping = false
    }

    fun remember(color: Int) {
        recent.remove(color)
        recent.add(0, color)
        while (recent.size > MAX_RECENT) recent.removeAt(recent.lastIndex)
    }
}

/** Opens the full picker on [current], for the picked mark if there is one, else the tool. */
fun EditorViewModel.openColorPicker(current: Int) {
    val picked = ops.firstOrNull { it.id == selectedId } as? DrawOp
    picker.pick = ColorPick(current, picked?.id)
    picker.hsv = Hsv.of(current)
}

/** Shows [hsv] in the picker, and on the picked mark as a live preview. */
fun EditorViewModel.previewPickerColor(hsv: Hsv) {
    picker.hsv = hsv
    val op = pickedForPicker() ?: return
    setLive(ops.withReplaced(op.recolored(hsv.toRgb())))
}

/** The eyedropper took [color] from the photo: the picker comes back showing it. */
fun EditorViewModel.dropColor(color: Int) {
    picker.eyedropping = false
    previewPickerColor(picker.hsv.withRgb(color))
}

/** Uses the picker's colour, as one undo step for a picked mark, and closes it. */
fun EditorViewModel.usePickerColor() {
    val pick = picker.pick ?: return
    val c = picker.hsv.toRgb()
    val op = pickedForPicker()
    when {
        op != null && op.recolored(c) != op -> replace(op.recolored(c))
        op != null -> setLive(null)
        pick.opId == null -> color = c
        else -> setLive(null) // The mark went away (undone) while the picker was open.
    }
    if (c != pick.start) picker.remember(c)
    picker.close()
}

/** Closes the picker and leaves the colour as it was. */
fun EditorViewModel.cancelColorPicker() {
    if (picker.pick?.opId != null) setLive(null)
    picker.close()
}

private fun EditorViewModel.pickedForPicker(): DrawOp? {
    val id = picker.pick?.opId ?: return null
    return ops.firstOrNull { it.id == id } as? DrawOp
}

