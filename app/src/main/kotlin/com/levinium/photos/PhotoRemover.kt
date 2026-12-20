package com.levinium.photos

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.levinium.photos.io.MediaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The most photos Android takes in one trash or delete request. */
private const val MOST_AT_ONCE = 2000

/** What to do with photos the user wants gone, or back. */
enum class Removal(val done: String) {
    TRASH("moved to trash"),
    RESTORE("restored"),
    FOREVER("deleted"),
}

/** Photos waiting for the user's yes in this app's own dialog, and what will happen to them. */
class PendingRemoval(val images: List<MediaImage>, val kind: Removal, val androidAsksToo: Boolean)

/**
 * Deletes and restores photos. This app asks first ([pending]) in its own words, before moving to
 * the trash or deleting for good. From Android 11 on, Android then asks once more in a dialog of
 * its own whose button just says Allow, unless the user has let this app manage media (Android 12
 * and later). Android keeps trashed photos for about 30 days. Older versions have no trash, and
 * deleting is final.
 */
class PhotoRemover(private val activity: ComponentActivity, private val onChanged: () -> Unit) {

    /** The removal waiting for the user's yes; null when none. */
    var pending by mutableStateOf<PendingRemoval?>(null)
        private set

    private var left: List<MediaImage> = emptyList()
    private var total = 0
    private var kind = Removal.TRASH

    private val systemDialog =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            when {
                result.resultCode != Activity.RESULT_OK -> finish(total - left.size)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    left = left.drop(MOST_AT_ONCE)
                    if (left.isEmpty()) finish(total) else askAboutLeft()
                }
                else -> deleteLeft()
            }
        }

    private val writeAccess =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) deleteLeft() else toast("Cannot delete photos without storage access")
        }

    /** Whether Android shows its own Allow dialog after this app's, on Android 11 and later. */
    private val androidAsks: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(activity))

    /** Whether the Media management setting exists that would let this app skip Android's dialog. */
    val canSkipAndroidsDialog get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && androidAsks

    fun start(images: List<MediaImage>, what: Removal) {
        if (images.isEmpty()) return
        // Without a trash, deleting is final.
        kind = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) Removal.FOREVER else what
        left = images
        total = images.size
        // Putting photos back loses nothing, so it needs no question of this app's own.
        if (kind == Removal.RESTORE) askAboutLeft() else pending = PendingRemoval(images, kind, androidAsks)
    }

    /** Opens Android's Media management page for this app, where it can skip Android's dialog. */
    fun openMediaSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        pending = null
        val page = Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, "package:${activity.packageName}".toUri())
        runCatching { activity.startActivity(page) }.onFailure { toast("This phone has no Media management setting") }
    }

    /** Has Android ask about the photos left, as many at a time as it accepts. */
    private fun askAboutLeft() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val uris = left.take(MOST_AT_ONCE).map { it.uri }
        val resolver = activity.contentResolver
        runCatching {
            val request = when (kind) {
                Removal.TRASH -> MediaStore.createTrashRequest(resolver, uris, true)
                Removal.RESTORE -> MediaStore.createTrashRequest(resolver, uris, false)
                Removal.FOREVER -> MediaStore.createDeleteRequest(resolver, uris)
            }
            ask(request.intentSender)
        }.onFailure {
            toast("Android refused to change these photos")
            finish(total - left.size)
        }
    }

    fun cancel() {
        pending = null
    }

    fun confirm() {
        pending = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return askAboutLeft()
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val mayWrite = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED
        if (mayWrite) deleteLeft() else writeAccess.launch(permission)
    }

    /** Deletes one by one. Android 10 asks the user about each photo another app made. */
    private fun deleteLeft() {
        activity.lifecycleScope.launch {
            while (left.isNotEmpty()) {
                val image = left.first()
                val failure = withContext(Dispatchers.IO) {
                    runCatching { activity.contentResolver.delete(image.uri, null, null) }.exceptionOrNull()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && failure is RecoverableSecurityException) {
                    ask(failure.userAction.actionIntent.intentSender)
                    return@launch
                }
                if (failure != null) break
                left = left.drop(1)
            }
            finish(total - left.size)
        }
    }

    private fun ask(sender: IntentSender) = systemDialog.launch(IntentSenderRequest.Builder(sender).build())

    private fun finish(changed: Int) {
        left = emptyList()
        if (changed > 0) {
            toast(if (changed == 1) "Photo ${kind.done}" else "$changed photos ${kind.done}")
            onChanged()
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}
