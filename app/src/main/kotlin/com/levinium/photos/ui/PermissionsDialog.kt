package com.levinium.photos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.levinium.photos.io.MediaAccess

/**
 * What the app may do with photos, and a way to change each. [mediaManaged] is null where Android
 * has no Media management setting (before Android 12). The page is read again when the user comes
 * back from Android's settings.
 */
@Composable
fun PermissionsDialog(
    access: MediaAccess,
    mediaManaged: Boolean?,
    actions: PermissionActions,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions") },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Permission(
                    name = "Photos",
                    ok = access == MediaAccess.ALL,
                    status = when (access) {
                        MediaAccess.ALL -> "All photos"
                        MediaAccess.PARTIAL -> "Only the photos you chose"
                        MediaAccess.NONE -> "Not allowed"
                    },
                    about = "Lets the gallery show your photos. The app has no network permission, " +
                        "so they never leave the phone.",
                    button = if (access == MediaAccess.ALL) null else "Change photo access",
                    onClick = actions.changePhotoAccess,
                )
                mediaManaged?.let { on ->
                    HorizontalDivider()
                    Permission(
                        name = "Media management",
                        ok = on && access == MediaAccess.ALL,
                        status = if (on) "On" else "Off",
                        about = when {
                            !on -> "Off: after this app asks before deleting, Android asks again in its " +
                                "own dialog with an Allow button. Turn it on to skip that."
                            access != MediaAccess.ALL -> "Android ignores it until the app may see all " +
                                "photos, so it still asks again before deleting."
                            else -> "Android does not ask again after this app asks before deleting."
                        },
                        button = "Open Media management",
                        onClick = actions.openMediaManagement,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = actions.openAppSettings) { Text("All app settings") } },
    )
}

@Composable
private fun Permission(name: String, ok: Boolean, status: String, about: String, button: String?, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(status, style = MaterialTheme.typography.labelLarge)
        }
        Text(
            about,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 28.dp),
        )
        button?.let {
            FilledTonalButton(onClick = onClick, modifier = Modifier.padding(start = 28.dp)) { Text(it) }
        }
    }
}
