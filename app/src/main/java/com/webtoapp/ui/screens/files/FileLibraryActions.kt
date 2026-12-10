package com.webtoapp.ui.screens.files

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.webtoapp.core.host.files.mime
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.host.files.FileLibraryDocumentsProvider
import com.webtoapp.core.host.files.FileProblem
import com.webtoapp.core.host.files.LibraryEntry
import com.webtoapp.core.host.files.LibraryException
import com.webtoapp.core.host.files.ManagedFileLibrary
import com.webtoapp.core.i18n.Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal sealed interface LibraryDialog {
    data class Delete(val entries: List<LibraryEntry>) : LibraryDialog
    data class Transfer(val files: List<File>, val move: Boolean) : LibraryDialog
    data class Name(val folder: File, val existing: File? = null) : LibraryDialog
    data object Storage : LibraryDialog
    data class Details(val entry: LibraryEntry) : LibraryDialog
}

internal class OperationResult(val title: String, val total: Int, val failures: List<Pair<String, String>>) {
    val summary get() = if (total == 1 && failures.isEmpty()) title
        else Strings.fileLibraryResult.format(total - failures.size, total)
}

internal fun Exception.userMessage(): String = when ((this as? LibraryException)?.problem) {
    FileProblem.CONFLICT -> Strings.fileLibraryConflict
    FileProblem.MISSING -> Strings.agentFileNotFound
    FileProblem.INVALID_NAME -> Strings.fileLibraryInvalidName
    FileProblem.LOCATION -> Strings.fileLibraryInvalidLocation
    FileProblem.IO -> Strings.fileLibraryIoError
    null -> localizedMessage ?: Strings.fileLibraryIoError
}

internal class FileLibraryModel(app: Application) : AndroidViewModel(app) {
    val library = ManagedFileLibrary(app.filesDir, app.getExternalFilesDir(null), File(app.cacheDir, "file-library-stage"))
    val dialogState = mutableStateOf<LibraryDialog?>(null)
    private val resolver = app.contentResolver
    var revision by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var progress by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    var result by mutableStateOf<OperationResult?>(null)
    var selected by mutableStateOf(emptySet<String>())
    var selecting by mutableStateOf(false)

    fun clearSelection() {
        selecting = false
        selected = emptySet()
    }

    fun refresh() { revision++ }

    fun <T> perform(title: String, items: List<T>, name: (T) -> String, action: (T) -> Unit) {
        if (busy || items.isEmpty()) return
        busy = true
        progress = 0
        total = items.size
        clearSelection()
        viewModelScope.launch {
            val failures = mutableListOf<Pair<String, String>>()
            try {
                for ((index, item) in items.withIndex()) {
                    try {
                        withContext(Dispatchers.IO) { action(item) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        failures += name(item) to error.userMessage()
                    }
                    progress = index + 1
                }
                result = OperationResult(title, items.size, failures)
            } finally {
                busy = false
                resolver.notifyChange(FileLibraryDocumentsProvider.changesUri(getApplication()), null)
                refresh()
            }
        }
    }

    fun importFiles(folder: File, uris: List<Uri>) {
        val names = mutableMapOf<Uri, String>()
        perform(Strings.done, uris, { names[it] ?: it.lastPathSegment.orEmpty() }) { uri ->
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
                ?: throw LibraryException(FileProblem.INVALID_NAME, folder)
            names[uri] = displayName
            library.importFile(folder, displayName) {
                resolver.openInputStream(uri) ?: throw LibraryException(FileProblem.IO, File(displayName))
            }
        }
    }

    fun saveFile(file: File, destination: Uri) {
        perform(Strings.done, listOf(file), File::getName) {
            library.entry(it)
            it.inputStream().use { input ->
                val output = resolver.openOutputStream(destination, "wt") ?: throw LibraryException(FileProblem.IO, it)
                output.use { stream -> input.copyTo(stream) }
            }
        }
    }
}

internal fun Context.sendFiles(library: ManagedFileLibrary, files: List<File>, share: Boolean) {
    val uris = ArrayList(files.map { file ->
        val entry = library.entry(file)
        if (share) FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        else DocumentsContract.buildDocumentUri(FileLibraryDocumentsProvider.authority(this), library.documentKey(entry))
    })
    val mime = files.map { it.mime() }.distinct().singleOrNull() ?: "*/*"
    val intent = when {
        !share -> Intent(Intent.ACTION_VIEW).setDataAndType(uris.single(), mime)
        uris.size == 1 -> Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uris.single())
        else -> Intent(Intent.ACTION_SEND_MULTIPLE).setType(mime).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    intent.clipData = ClipData.newRawUri(files.first().name, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(intent, if (share) Strings.share else Strings.agentFileOpenWith))
}

internal fun Context.openLibraryDirectory(id: String) {
    val authority = FileLibraryDocumentsProvider.authority(this)
    val tree = DocumentsContract.buildTreeDocumentUri(authority, id)
    val document = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(document, DocumentsContract.Document.MIME_TYPE_DIR)
        clipData = ClipData.newRawUri(null, tree)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
    startActivity(intent)
}
