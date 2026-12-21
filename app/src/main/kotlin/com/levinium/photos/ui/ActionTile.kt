package com.levinium.photos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val TILE_SHAPE = RoundedCornerShape(12.dp)
private const val DISABLED_ALPHA = 0.38f

/** A compact button: an icon over a short label, the same size as every other tile in a row. */
@Composable
fun ActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
) {
    TileBody(
        icon, label, picked = false, toggle = false, iconRotation,
        modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(TILE_SHAPE)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

/** A tile that is on or off, like a check box: tinted and edged when on. */
@Composable
fun ToggleTile(
    icon: ImageVector,
    label: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    TileBody(
        icon, label, picked = on, toggle = true, iconRotation = 0f,
        modifier.clip(TILE_SHAPE).toggleable(value = on, role = Role.Checkbox, onValueChange = onChange),
    )
}

/** A tile that is one of a set, like a radio button. */
@Composable
fun ChoiceTile(
    icon: ImageVector,
    label: String,
    picked: Boolean,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TileBody(
        icon, label, picked = picked, toggle = true, iconRotation = 0f,
        modifier.clip(TILE_SHAPE).clickable(role = Role.RadioButton, onClick = onPick),
    )
}

@Composable
private fun TileBody(
    icon: ImageVector,
    label: String,
    picked: Boolean,
    toggle: Boolean,
    iconRotation: Float,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val fill = when {
        picked -> colors.secondaryContainer
        toggle -> colors.surfaceContainerLow
        else -> colors.surfaceContainerHighest
    }
    Column(
        modifier
            .height(TILE_HEIGHT.dp)
            .widthIn(min = TILE_MIN_WIDTH.dp)
            .background(fill, TILE_SHAPE)
            .border(
                if (picked) 2.dp else 1.dp,
                if (picked) colors.primary else colors.outlineVariant,
                TILE_SHAPE,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (picked) colors.onSecondaryContainer else colors.onSurface,
            modifier = Modifier.size(22.dp).rotate(iconRotation),
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (picked) colors.onSecondaryContainer else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

private const val TILE_HEIGHT = 56
private const val TILE_MIN_WIDTH = 64
