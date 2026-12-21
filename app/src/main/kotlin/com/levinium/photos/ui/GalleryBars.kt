package com.levinium.photos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.levinium.photos.PendingRemoval
import com.levinium.photos.Removal
import com.levinium.photos.io.MediaImage
import com.levinium.photos.io.MediaLibrary
import com.levinium.photos.model.Comic

/** The gallery's top bar: where you are, the way back, and the menu. A null way is not offered. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryBar(
    title: String,
    onBack: (() -> Unit)?,
    onTrash: (() -> Unit)?,
    actions: GalleryActions,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }

    @Composable
    fun Entry(icon: ImageVector, text: String, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            menuOpen = false
            onClick()
        },
    )

    TopAppBar(
        modifier = modifier,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            onBack?.let { BarButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", it) }
        },
        actions = {
            BarButton(Icons.Filled.FolderOpen, "Browse files", actions.browseFiles)
            Box {
                BarButton(Icons.Filled.MoreVert, "More options") { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    onTrash?.let { Entry(Icons.Outlined.Delete, "Trash", it) }
                    Entry(Icons.Outlined.PhotoLibrary, "Pick with Android's photo picker", actions.pickWithSystem)
                    Entry(Icons.Outlined.VerifiedUser, "Permissions", actions.openPermissions)
                    Entry(Icons.Outlined.Info, "About") { aboutOpen = true }
                }
            }
        },
    )
    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
}

/** Replaces the top bar while photos are [selected]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(
    selected: List<MediaImage>,
    inTrash: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    actions: GalleryActions,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = { Text("${selected.size} selected") },
        navigationIcon = { BarButton(Icons.Filled.Close, "Stop selecting", onClear) },
        actions = {
            BarButton(Icons.Filled.SelectAll, "Select all", onSelectAll)
            if (inTrash) {
                BarButton(Icons.Filled.RestoreFromTrash, "Restore") { actions.remove(selected, Removal.RESTORE) }
                BarButton(Icons.Filled.DeleteForever, "Delete permanently") {
                    actions.remove(selected, Removal.FOREVER)
                }
            } else {
                IconButton(onClick = { actions.makeComic(selected) }, enabled = selected.size in 2..Comic.MOST) {
                    Icon(Icons.Filled.AutoAwesomeMosaic, contentDescription = "Make a comic")
                }
                BarButton(Icons.Filled.Share, "Share") { actions.share(selected) }
                BarButton(Icons.Filled.Delete, "Move to trash") { actions.remove(selected, Removal.TRASH) }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    )
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
}

/**
 * Asks before moving photos to the trash or deleting them for good, with a button that says which.
 * [onSkipAndroid], when given, opens the setting that spares the user Android's own second dialog.
 */
@Composable
fun RemoveDialog(
    removal: PendingRemoval,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onSkipAndroid: (() -> Unit)?,
) {
    val count = removal.images.size
    val them = if (count == 1) "this photo" else "%,d photos".format(count)
    val forever = removal.kind == Removal.FOREVER
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (forever) "Permanently delete $them?" else "Move $them to the trash?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when {
                        !forever -> "You can restore it from Trash for about 30 days.".plural(count)
                        MediaLibrary.hasTrash -> "It cannot be restored afterwards.".plural(count)
                        else -> "This version of Android has no trash, so it cannot be restored.".plural(count)
                    },
                )
                if (removal.androidAsksToo) {
                    Text(
                        "Android then asks once more in its own dialog. Its button says Allow.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                onSkipAndroid?.let { TextButton(onClick = it) { Text("Stop Android asking too") } }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (forever) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(if (forever) "Delete permanently" else "Move to trash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "It ... " in the singular becomes "They ..." for several photos. */
private fun String.plural(count: Int) = if (count == 1) this else replaceFirst("It ", "They ").replace(" it ", " them ")
