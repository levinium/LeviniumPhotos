package com.levinium.photos.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.Hsv
import kotlin.math.roundToInt

private const val PERCENT = 100f
private const val BYTE_MAX = 255
private const val HEX_LENGTH = 6
private const val NUMBER_LENGTH = 3
private val FIELD_HEIGHT = 34.dp

private fun percent(f: Float) = (f * PERCENT).roundToInt()

/** HSB and RGB side by side, as in Photoshop, then hex. */
@Composable
internal fun ColorFields(hsv: Hsv, onChange: (Hsv) -> Unit) {
    val rgb = hsv.toRgb()
    fun setRgb(r: Int = Hsv.red(rgb), g: Int = Hsv.green(rgb), b: Int = Hsv.blue(rgb)) =
        onChange(hsv.withRgb(Hsv.rgb(r, g, b)))
    val hueShown = hsv.h.roundToInt() % DEGREES.toInt()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NumberField("H", "°", hueShown, HUE_MAX) { onChange(hsv.copy(h = it.toFloat())) }
            NumberField("S", "%", percent(hsv.s), PERCENT.toInt()) { onChange(hsv.copy(s = it / PERCENT)) }
            NumberField("B", "%", percent(hsv.v), PERCENT.toInt()) { onChange(hsv.copy(v = it / PERCENT)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NumberField("R", "", Hsv.red(rgb), BYTE_MAX) { setRgb(r = it) }
            NumberField("G", "", Hsv.green(rgb), BYTE_MAX) { setRgb(g = it) }
            NumberField("B", "", Hsv.blue(rgb), BYTE_MAX) { setRgb(b = it) }
        }
    }
    HexField(rgb) { onChange(hsv.withRgb(it)) }
    }
}

@Composable
private fun NumberField(label: String, unit: String, value: Int, max: Int, onValue: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(14.dp), style = MaterialTheme.typography.labelMedium)
        SmallField(
            text,
            { typed ->
                val digits = typed.filter(Char::isDigit).take(NUMBER_LENGTH)
                text = digits
                digits.toIntOrNull()?.takeIf { it <= max }?.let(onValue)
            },
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            40.dp,
            "$label value",
        )
        Text(unit, Modifier.width(12.dp).padding(start = 2.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun HexField(rgb: Int, onColor: (Int) -> Unit) {
    var text by remember(rgb) { mutableStateOf(Hsv.hex(rgb)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("#", Modifier.width(14.dp), style = MaterialTheme.typography.labelMedium)
        SmallField(
            text,
            { typed ->
                text = typed.filter { it.isLetterOrDigit() }.take(HEX_LENGTH).uppercase()
                Hsv.parseHex(text)?.let(onColor)
            },
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            88.dp,
            "Hex colour",
        )
    }
}

@Composable
private fun SmallField(
    text: String,
    onText: (String) -> Unit,
    keyboard: KeyboardOptions,
    width: Dp,
    description: String,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = text,
        onValueChange = onText,
        singleLine = true,
        keyboardOptions = keyboard,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface, textAlign = TextAlign.End),
        cursorBrush = SolidColor(colors.primary),
        modifier = Modifier
            .width(width)
            .height(FIELD_HEIGHT)
            .semantics { contentDescription = description },
        decorationBox = { inner ->
            Box(
                Modifier
                    .border(1.dp, colors.outline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { inner() }
        },
    )
}

