package com.webtoapp.util

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.DownloadLocationMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal class DownloadStorage(
    context: Context,
    private val mode: DownloadLocationMode,
    private val configured: String,
    private val album: String = ""
) {
    private val owner = DownloadSavePrompter.owner(context)
    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val preferences get() = app.getSharedPreferences("download_folders", Context.MODE_PRIVATE)

    fun customLocation(): String = preferences.getString(configured, configured) ?: configured

    suspend fun save(
        name: String,
        mime: String,
        gallery: Boolean = true,
        chosen: Uri? = null,
        replayable: Boolean = true,
        source: () -> InputStream
    ): DownloadArtifact? {
        require(name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name)
        if (!replayable && (mode == DownloadLocationMode.CUSTOM || mode == DownloadLocationMode.ASK)) {
            val staged = File.createTempFile("download_", ".part", app.cacheDir)
            try {
                staged.outputStream().use { output -> source().use { it.copyTo(output, BUFFER) } }
                return save(name, mime, gallery, chosen) { staged.inputStream() }
            } finally {
                staged.delete()
            }
        }
        val type = resolveMime(name, mime)
        val write: (OutputStream) -> Unit = { output -> source().use { it.copyTo(output, BUFFER) } }
        if (mode == DownloadLocationMode.CUSTOM) {
            return folderLock.withLock { saveCustom(name, type, write) }
        }
        val target = when {
            chosen != null -> SaveChoice.Document(chosen)
            mode == DownloadLocationMode.ASK -> DownloadSavePrompter.choose(owner.get() ?: app, name, type) ?: return null
            else -> null
        }
        try {
            if (target != null) return saveChoice(target, name, type, write)
            if (mode == DownloadLocationMode.APP_PRIVATE) {
                val directory = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir
                return saveFile(directory, name, write).copy(location = Strings.downloadLocationAppPrivate)
            }
            if (gallery && MediaSaver.isMediaFile(type, name)) {
                val saved = source().use { MediaSaver.saveFromStream(app, it, name, type, album) }
                return when (saved) {
                    is MediaSaver.SaveResult.Success -> DownloadArtifact.fromUri(app, saved.uri, name)
                        .copy(location = saved.path.substringBeforeLast('/'))
                    is MediaSaver.SaveResult.Error -> throw IOException(saved.message)
                }
            }
            return savePublic(name, type, write)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!replayable) throw e
            AppLogger.w(TAG, "Save failed, offering another location", e)
            val alternative = DownloadSavePrompter.choose(owner.get() ?: app, name, type, retry = true) ?: return null
            return saveChoice(alternative, name, type, write)
        }
    }

    private suspend fun saveCustom(name: String, mime: String, write: (OutputStream) -> Unit): DownloadArtifact? {
        val folder = customLocation()
        var retry = false
        if (folder.isNotBlank()) {
            try {
                if (!folder.startsWith("content://")) {
                    val directory = File(folder)
                    if (directory.isAbsolute) return saveFile(directory, name, write, mime)
                } else {
                    val tree = writableTree(Uri.parse(folder))
                    if (tree != null) return saveTree(tree, name, mime, write)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w(TAG, "Could not write to the configured download folder", e)
                retry = true
            }
        }
        while (true) {
            val choice = DownloadSavePrompter.choose(owner.get() ?: app, name, mime, folder, retry) ?: return null
            try {
                val artifact = saveChoice(choice, name, mime, write)
                if (choice is SaveChoice.Folder) {
                    preferences.edit().putString(configured, choice.uri.toString()).apply()
                }
                return artifact
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w(TAG, "The selected download location failed", e)
                retry = true
            }
        }
    }

    private fun writableTree(uri: Uri): DocumentFile? {
        if (Build.VERSION.SDK_INT >= 24 && !DocumentsContract.isTreeUri(uri)) return null
        return DocumentFile.fromTreeUri(app, uri)?.takeIf { it.isDirectory && it.canWrite() }
    }

    private fun saveChoice(
        choice: SaveChoice, name: String, mime: String, write: (OutputStream) -> Unit
    ): DownloadArtifact = when (choice) {
        is SaveChoice.Document -> {
            val output = resolver.openOutputStream(choice.uri, "wt") ?: throw IOException(Strings.cannotWriteFile)
            output.use(write)
            DownloadArtifact.fromUri(app, choice.uri, name)
        }
        is SaveChoice.Folder -> {
            val tree = writableTree(choice.uri) ?: throw IOException(Strings.cannotWriteFile)
            saveTree(tree, name, mime, write)
        }
        SaveChoice.PublicDownloads -> savePublic(name, mime, write)
    }

    private fun savePublic(name: String, mime: String, write: (OutputStream) -> Unit): DownloadArtifact {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return DownloadArtifact.saveToDownloads(app, name, mime, write).copy(location = Environment.DIRECTORY_DOWNLOADS)
        }
        return saveFile(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name, write)
    }

    private fun saveTree(tree: DocumentFile, name: String, mime: String, write: (OutputStream) -> Unit): DownloadArtifact {
        val folderName = tree.name
        val directory = DocumentsContract.buildChildDocumentsUriUsingTree(tree.uri, DocumentsContract.getDocumentId(tree.uri))
        val names = mutableSetOf<String>()
        resolver.query(directory, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            while (it.moveToNext()) it.getString(0)?.let(names::add)
        }
        val candidate = uniqueName(name) { it !in names }
        val document = tree.createFile(mime, candidate) ?: throw IOException(Strings.cannotWriteFile)
        try {
            val output = resolver.openOutputStream(document.uri, "w") ?: throw IOException(Strings.cannotWriteFile)
            output.use(write)
        } catch (e: Exception) {
            if (!document.delete()) AppLogger.w(TAG, "Could not remove incomplete document")
            throw e
        }
        return DownloadArtifact.fromUri(app, document.uri, candidate).copy(location = folderName, folder = tree.uri)
    }

    private inline fun uniqueName(name: String, available: (String) -> Boolean): String {
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var candidate = name
        var index = 1
        while (!available(candidate)) candidate = name.take(dot) + "_${index++}" + name.drop(dot)
        return candidate
    }

    private fun saveFile(
        directory: File, name: String, write: (OutputStream) -> Unit, scanMime: String? = null
    ): DownloadArtifact {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) throw IOException(Strings.cannotWriteFile)
        val target = File(directory, uniqueName(name) { File(directory, it).createNewFile() })
        try {
            target.outputStream().use(write)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        if (scanMime != null) {
            try {
                MediaSaver.scanIntoGallery(app, target, scanMime)
            } catch (e: RuntimeException) {
                AppLogger.w(TAG, "Media scanner unavailable after download", e)
            }
        }
        return DownloadArtifact.fromFile(target).copy(location = directory.absolutePath)
    }

    suspend fun report(
        saved: DownloadArtifact?, name: String, mime: String, notificationId: Int, handoff: ApkDownloadHandoff?
    ) = withContext(Dispatchers.Main) {
        val notifications = DownloadNotificationManager.getInstance(app)
        if (saved == null) {
            notifications.cancelProgress(notificationId)
            Toast.makeText(app, Strings.downloadSaveCancelled, Toast.LENGTH_SHORT).show()
            return@withContext
        }
        Toast.makeText(app, Strings.savedTo.replace("%s", saved.displayPath), Toast.LENGTH_LONG).show()
        notifications.showSaveComplete(
            saved.name, saved.path, resolveMime(saved.name, mime), notificationId, saved.uri?.toString(), handoff,
            saved.displayPath, saved.folder
        )
    }

    companion object {
        private const val TAG = "DownloadStorage"
        private const val BUFFER = 65536
        private val folderLock = Mutex()

        fun resolveMime(name: String, mime: String): String {
            val raw = mime.substringBefore(';').trim()
            val detected = if (raw.isBlank() || raw.equals("application/octet-stream", true)) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                    ?: "application/octet-stream"
            } else raw
            return DownloadArtifact.resolvedMimeType(name, detected)
        }
    }
}
