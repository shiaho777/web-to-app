package com.webtoapp.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.shell.DownloadSaveActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

internal sealed interface SaveChoice {
    data class Document(val uri: Uri) : SaveChoice
    data class Folder(val uri: Uri) : SaveChoice
    data object PublicDownloads : SaveChoice
}

object DownloadSavePrompter {
    private val queue = Mutex()
    private class Request {
        val id = UUID.randomUUID().toString()
        val started = CompletableDeferred<Unit>()
        val result = CompletableDeferred<SaveChoice?>()
    }

    @Volatile private var current: Request? = null

    internal suspend fun choose(
        context: Context,
        name: String,
        mime: String,
        folder: String? = null,
        retry: Boolean = false
    ): SaveChoice? = queue.withLock {
        val request = Request()
        current = request
        try {
            val app = context.applicationContext
            val intent = Intent(app, DownloadSaveActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(DownloadSaveActivity.EXTRA_ID, request.id)
                .putExtra(DownloadSaveActivity.EXTRA_TITLE, name)
                .putExtra(DownloadSaveActivity.EXTRA_MIME, mime)
                .putExtra(DownloadSaveActivity.EXTRA_FOLDER, folder)
                .putExtra(DownloadSaveActivity.EXTRA_RETRY, retry)
            withContext(Dispatchers.Main.immediate) { app.startActivity(intent) }
            if (withTimeoutOrNull(15000) { request.started.await() } == null) {
                throw IOException(Strings.cannotWriteFile)
            }
            request.result.await()
        } finally {
            current = null
        }
    }

    internal fun started(id: String?): Boolean {
        val request = current?.takeIf { it.id == id } ?: return false
        request.started.complete(Unit)
        return true
    }

    internal fun complete(id: String?, choice: SaveChoice?, failure: Exception? = null) {
        val request = current?.takeIf { it.id == id } ?: return
        request.started.complete(Unit)
        if (failure == null) request.result.complete(choice)
        else request.result.completeExceptionally(failure)
    }

    internal fun deliver(uri: Uri?) {
        complete(current?.id, uri?.let { SaveChoice.Document(it) })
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
