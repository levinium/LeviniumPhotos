package com.levinium.photos.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.levinium.photos.model.OverwriteBlock

private val ROUND = CornerSize(percent = 50)
private val INNER = CornerSize(4.dp)

/**
 * Save, which always saves a copy, with an arrow joined to it that lists both ways to save.
 * [block] greys out overwriting and says why.
 */
@Composable
fun SaveButton(
    enabled: Boolean,
    block: OverwriteBlock?,
    onSaveCopy: () -> Unit,
    onOverwrite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = onSaveCopy,
            enabled = enabled,
            shape = RoundedCornerShape(ROUND, INNER, INNER, ROUND),
            contentPadding = PaddingValues(start = 16.dp, end = 12.dp),
        ) { Text("Save") }
        Spacer(Modifier.width(2.dp))
        Box {
            // Without this the arrow gets a gap on both sides to make it 48 dp wide.
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Button(
                    onClick = { open = true },
                    enabled = enabled,
                    modifier = Modifier.width(40.dp),
                    shape = RoundedCornerShape(INNER, ROUND, ROUND, INNER),
                    contentPadding = PaddingValues(end = 4.dp),
                ) { Icon(Icons.Filled.ArrowDropDown, contentDescription = "More ways to save") }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Choice("Save as copy", "Keeps the original as it is") },
                    leadingIcon = { Icon(Icons.Outlined.FileCopy, contentDescription = null) },
                    onClick = {
                        open = false
                        onSaveCopy()
                    },
                )
                val red = MaterialTheme.colorScheme.error
                DropdownMenuItem(
                    text = { Choice("Overwrite original…", block?.reason ?: "Replaces it with your edits") },
                    leadingIcon = { Icon(Icons.Outlined.SaveAs, contentDescription = null) },
                    enabled = block == null,
                    colors = MenuDefaults.itemColors(textColor = red, leadingIconColor = red),
                    onClick = {
                        open = false
                        onOverwrite()
                    },
                )
            }
        }
    }
}

@Composable
private fun Choice(title: String, detail: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title)
        Text(detail, style = MaterialTheme.typography.bodySmall)
    }
}
