package com.levinium.photos.ui

import com.levinium.photos.Removal
import com.levinium.photos.io.MediaImage

/** What the gallery can ask the activity to do. */
class GalleryActions(
    val share: (List<MediaImage>) -> Unit,
    val remove: (List<MediaImage>, Removal) -> Unit,
    val askAccess: () -> Unit,
    val pickWithSystem: () -> Unit,
    val browseFiles: () -> Unit,
    val openPermissions: () -> Unit,
    val makeComic: (List<MediaImage>) -> Unit,
)

/** What the Permissions page can open. */
class PermissionActions(
    val changePhotoAccess: () -> Unit,
    val openMediaManagement: () -> Unit,
    val openAppSettings: () -> Unit,
)
