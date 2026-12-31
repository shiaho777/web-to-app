package com.webtoapp.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.ResultReceiver
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.IntentCompat
import com.webtoapp.core.i18n.StringsE
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.shell.DownloadSaveActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.lang.ref.WeakReference

internal sealed interface SaveChoice {
    data class Document(val uri: Uri) : SaveChoice
    data class Folder(val uri: Uri) : SaveChoice
    data object PublicDownloads : SaveChoice
}

object DownloadSavePrompter {
    private val queue = Mutex()
    private const val RECEIVER = "com.webtoapp.DOWNLOAD_RECEIVER"
    private const val STARTED = 1
    private const val DOCUMENT = 2
    private const val FOLDER = 3
    private const val PUBLIC = 4
    private const val FAILED = 5

    private class Request : ResultReceiver(null) {
        val started = CompletableDeferred<Unit>()
        val result = CompletableDeferred<SaveChoice?>()

        override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
            started.complete(Unit)
            if (resultCode == STARTED) return
            val uri = resultData?.getString("uri")?.let(Uri::parse)
            when {
                resultCode == DOCUMENT && uri != null -> result.complete(SaveChoice.Document(uri))
                resultCode == FOLDER && uri != null -> result.complete(SaveChoice.Folder(uri))
                resultCode == PUBLIC -> result.complete(SaveChoice.PublicDownloads)
                resultCode == Activity.RESULT_CANCELED -> result.complete(null)
                else -> result.completeExceptionally(IOException(StringsE.downloadPickerFailed))
            }
        }
    }

    internal fun owner(context: Context): WeakReference<Activity> {
        var current = context
        while (current is ContextWrapper && current !is Activity) current = current.baseContext ?: break
        return WeakReference(current as? Activity)
    }

    internal suspend fun choose(
        context: Context,
        name: String,
        mime: String,
        folder: String? = null,
        retry: Boolean = false
    ): SaveChoice? = queue.withLock {
        val request = Request()
        withContext(Dispatchers.Main.immediate) {
            val activity = owner(context).get()?.takeUnless { it.isFinishing || it.isDestroyed }
            val launcher = activity ?: context.applicationContext
            val intent = Intent(launcher, DownloadSaveActivity::class.java)
                .putExtra(RECEIVER, request)
                .putExtra(DownloadSaveActivity.EXTRA_TITLE, name)
                .putExtra(DownloadSaveActivity.EXTRA_MIME, mime)
                .putExtra(DownloadSaveActivity.EXTRA_FOLDER, folder)
                .putExtra(DownloadSaveActivity.EXTRA_RETRY, retry)
            if (activity == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                launcher.startActivity(intent)
            } catch (e: RuntimeException) {
                throw IOException(StringsE.downloadPickerFailed, e)
            }
        }
        if (withTimeoutOrNull(15000) { request.started.await() } == null) {
            throw IOException(StringsE.downloadPickerFailed)
        }
        request.result.await()
    }

    private fun receiver(intent: Intent) =
        IntentCompat.getParcelableExtra(intent, RECEIVER, ResultReceiver::class.java)

    internal fun started(intent: Intent): Boolean {
        val request = receiver(intent) ?: return false
        request.send(STARTED, null)
        return true
    }

    internal fun complete(intent: Intent, choice: SaveChoice?, failure: Exception? = null) {
        val data = Bundle()
        val code = when (choice) {
            is SaveChoice.Document -> DOCUMENT.also { data.putString("uri", choice.uri.toString()) }
            is SaveChoice.Folder -> FOLDER.also { data.putString("uri", choice.uri.toString()) }
            SaveChoice.PublicDownloads -> PUBLIC
            null -> if (failure == null) Activity.RESULT_CANCELED else FAILED
        }
        if (failure != null) AppLogger.w("DownloadSave", "Could not launch picker", failure)
        receiver(intent)?.send(code, data)
    }

    internal fun retain(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            AppLogger.w("DownloadSave", "Provider granted temporary access only", e)
        }
    }
}

class CreateDownloadDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = input.first.ifBlank { "application/octet-stream" }
            putExtra(Intent.EXTRA_TITLE, input.second)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        if (resultCode != Activity.RESULT_OK) return null
        return intent?.data
    }
}
