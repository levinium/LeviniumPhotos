package com.levinium.photos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.levinium.photos.EditorViewModel
import com.levinium.photos.TextDraft
import com.levinium.photos.model.Op
import com.levinium.photos.model.TextOp
import com.levinium.photos.model.withReplaced
import com.levinium.photos.render.Legible
import com.levinium.photos.render.Renderer
import com.levinium.photos.render.placeBubble

/** Stands in for the id of a new mark while it is being typed; it gets a real one when added. */
private const val PREVIEW_ID = -1L

/** Drawn where the cursor is, so the mark shows where the next letter goes. */
private const val CARET = "|"

/**
 * Typing a text or bubble: the mark is already on the photo, drawn as it will be, and fills in as
 * the user types in this bar, which sits above the keyboard in place of the tools.
 */
@Composable
fun TextEntryBar(
    draft: TextDraft,
    onType: (TextDraft, Int) -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var value by remember(draft.editingId, draft.at) {
        mutableStateOf(TextFieldValue(draft.text, TextRange(draft.text.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val typed by rememberUpdatedState(onType)
    LaunchedEffect(value) {
        typed(draft.copy(text = value.text), value.selection.end)
    }
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            placeholder = { Text("Type here") },
            maxLines = 4,
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        TextButton(onClick = onCancel) { Text("Cancel") }
        Button(onClick = onDone) { Text(if (draft.editingId != null) "Done" else "Add") }
    }
}

/**
 * Keeps [draft] as typed so far and shows it on the photo: the mark with its text, a caret at
 * [caretAt], over the rest.
 */
fun EditorViewModel.typeText(draft: TextDraft, caretAt: Int = draft.text.length) {
    textDraft = draft
    val at = caretAt.coerceIn(0, draft.text.length)
    showTextPreview(draft.copy(text = draft.text.substring(0, at) + CARET + draft.text.substring(at)))
}

private fun EditorViewModel.showTextPreview(draft: TextDraft) {
    val editing = editedOp(draft)
    setLive(
        when {
            editing != null -> ops.withReplaced(editing.copy(text = draft.text))
            else -> ops + newTextOp(draft, PREVIEW_ID)
        },
    )
}

/** Adds, updates or (when emptied) deletes the mark being typed, and closes the bar. */
fun EditorViewModel.finishText() {
    val draft = textDraft ?: return
    textDraft = null
    val text = draft.text
    val editing = editedOp(draft)
    when {
        editing != null && text.isBlank() -> delete(editing.id)
        editing != null && text != editing.text -> replace(editing.copy(text = text))
        editing == null && text.isNotBlank() -> add(newTextOp(draft, newId()))
        else -> setLive(null)
    }
}

/** Closes the bar and leaves the photo as it was. */
fun EditorViewModel.cancelText() {
    textDraft = null
    setLive(null)
}

/**
 * [op] in black or white, whichever reads over the photo under it, and outlined too where even
 * that is weak; unchanged when there is no photo.
 */
fun EditorViewModel.legible(op: TextOp): TextOp {
    val bmp = image?.bitmap ?: return op
    val pick = Legible.over(bmp, Renderer.bodyBounds(op))
    return op.copy(color = pick.color, outlineLetters = op.outlineLetters || pick.outline)
}

private fun EditorViewModel.editedOp(draft: TextDraft): TextOp? =
    draft.editingId?.let { id -> ops.firstOrNull { it.id == id } as? TextOp }

/** A new text or bubble from [draft] in the current style; a bubble is placed beside its spot. */
private fun EditorViewModel.newTextOp(draft: TextDraft, id: Long): Op {
    val style = TextOp(id, draft.at, draft.text, color, textSize, draft.lin, textBackground)
    if (!draft.bubble) {
        val text = style.copy(outlineLetters = toolStyle.textOutline)
        return if (toolStyle.textAuto) legible(text) else text
    }
    val bmp = image?.bitmap
    val bubble = style.copy(outline = toolStyle.bubbleOutline, shadow = toolStyle.bubbleShadow, kind = draft.kind)
    val w = bmp?.width?.toFloat() ?: Float.MAX_VALUE
    val h = bmp?.height?.toFloat() ?: Float.MAX_VALUE
    return placeBubble(id, draft.at, draft.text, bubble, w, h)
}
