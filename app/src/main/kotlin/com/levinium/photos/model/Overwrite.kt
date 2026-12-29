package com.levinium.photos.model

/** What the file behind the open photo is, as far as writing over it goes. Sizes are in pixels, as stored. */
data class OriginalInfo(val mime: String, val width: Int, val height: Int, val writable: Boolean)

/** Why the open photo cannot be overwritten; [reason] is shown under the greyed-out choice. */
enum class OverwriteBlock(val reason: String) {
    NO_EDITS("There are no edits yet"),
    READ_ONLY("This photo was opened as read-only"),
    FORMAT("Only JPEG and PNG photos can be overwritten"),
}

/** The first thing in the way of overwriting [original], or null when nothing is. */
fun overwriteBlock(original: OriginalInfo, edited: Boolean): OverwriteBlock? = when {
    !original.writable -> OverwriteBlock.READ_ONLY
    // Android cannot write HEIC, and PNG data under a .heic or .webp name breaks other apps.
    original.mime != "image/jpeg" && original.mime != "image/png" -> OverwriteBlock.FORMAT
    !edited -> OverwriteBlock.NO_EDITS
    else -> null
}
