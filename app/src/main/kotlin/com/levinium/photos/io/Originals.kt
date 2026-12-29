package com.levinium.photos.io

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.levinium.photos.model.OriginalInfo
import java.io.File
import java.io.IOException

/** Whether the original may be written now, or what has to be asked first. */
sealed interface WriteAccess {
    data object Granted : WriteAccess
    data object NeedsStoragePermission : WriteAccess
    data class Ask(val sender: IntentSender) : WriteAccess
    data object Refused : WriteAccess
}

/** The photo's own file: what it is, whether it may be written, and writing over it. */
object Originals {

    /** The dates an overwritten photo keeps, so it stays in its place in a gallery sorted by date taken. */
    private val DATE_TAGS = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    )

    /** Reads the type from the file itself: a name or a provider may claim another. */
    fun info(context: Context, uri: Uri, claimedMime: String): OriginalInfo {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        val mime = bounds.outMimeType ?: claimedMime
        return OriginalInfo(mime, bounds.outWidth, bounds.outHeight, writable(context, uri))
    }

    private fun writable(context: Context, uri: Uri): Boolean = if (uri.authority == MediaStore.AUTHORITY) {
        // The system photo picker lends photos for reading only.
        uri.pathSegments.none { it.startsWith("picker") }
    } else {
        val write = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.checkUriPermission(uri, Process.myPid(), Process.myUid(), write) == PackageManager.PERMISSION_GRANTED
    }

    /** Tries to open [uri] for writing, without changing it, to learn whether Android must ask first. */
    fun access(context: Context, uri: Uri): WriteAccess {
        if (uri.authority != MediaStore.AUTHORITY) {
            return if (writable(context, uri)) WriteAccess.Granted else WriteAccess.Refused
        }
        return try {
            context.contentResolver.openFileDescriptor(uri, "rw")?.close()
            WriteAccess.Granted
        } catch (e: SecurityException) {
            ask(context, uri, e)
        }
    }

    private fun ask(context: Context, uri: Uri, e: SecurityException): WriteAccess = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            runCatching { MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender }
                .fold({ WriteAccess.Ask(it) }, { WriteAccess.Refused })
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            if (e is RecoverableSecurityException) {
                WriteAccess.Ask(e.userAction.actionIntent.intentSender)
            } else {
                WriteAccess.Refused
            }
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED -> WriteAccess.NeedsStoragePermission
        else -> WriteAccess.Refused
    }

    /**
     * Writes [bitmap] over [uri] as [mime]. The new file is made in full before the original is
     * touched, and the original is put back if writing it fails, as on a full disk.
     */
    fun overwrite(context: Context, uri: Uri, bitmap: Bitmap, mime: String) {
        val resolver = context.contentResolver
        val dir = File(context.cacheDir, "overwrite").apply { mkdirs() }
        val fresh = File(dir, "new")
        val backup = File(dir, "original")
        fun put(file: File) {
            val out = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open the original for writing")
            out.use { to -> file.inputStream().use { it.copyTo(to) } }
        }
        try {
            fresh.outputStream().use { ImageIo.compress(bitmap, mime, it) }
            val old = resolver.openInputStream(uri) ?: throw IOException("Cannot read the original")
            old.use { from -> backup.outputStream().use { from.copyTo(it) } }
            // A photo without readable dates is still worth saving.
            runCatching { copyDates(backup, fresh) }
            try {
                put(fresh)
            } catch (e: IOException) {
                runCatching { put(backup) }
                throw e
            }
        } finally {
            fresh.delete()
            backup.delete()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) rescanLegacy(context, uri)
    }

    private fun copyDates(from: File, to: File) {
        val old = ExifInterface(from)
        val dates = DATE_TAGS.mapNotNull { tag -> old.getAttribute(tag)?.let { tag to it } }
        if (dates.isEmpty()) return
        ExifInterface(to).apply {
            dates.forEach { (tag, value) -> setAttribute(tag, value) }
            saveAttributes()
        }
    }

    /** Before Android 10 the media store does not notice a changed file, and keeps the old thumbnail. */
    @Suppress("DEPRECATION")
    private fun rescanLegacy(context: Context, uri: Uri) {
        if (uri.authority != MediaStore.AUTHORITY) return
        val resolver = context.contentResolver
        val id = uri.lastPathSegment ?: return
        runCatching {
            val thumbs = MediaStore.Images.Thumbnails.EXTERNAL_CONTENT_URI
            resolver.delete(thumbs, "${MediaStore.Images.Thumbnails.IMAGE_ID} = ?", arrayOf(id))
        }
        val path = resolver.query(uri, arrayOf(MediaStore.Images.Media.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: return
        MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
    }
}
