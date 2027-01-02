package com.webtoapp.core.host.files

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.webtoapp.core.lightentry.EntryOutput
import java.io.File
import java.io.FileNotFoundException

internal fun Context.exportUri(
    file: File,
    library: ManagedFileLibrary = ManagedFileLibrary(filesDir, getExternalFilesDir(null)),
    names: ExportNameSet = ExportNameSet()
): Uri {
    val launcher = EntryOutput.owns(cacheDir, file)
    val entry = if (launcher) null else library.entry(file)
    val name = names.reserve(entry?.name ?: ExportNames.launcher(file))
    return if (name == file.name) {
        FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    } else {
        val key = if (entry != null) library.documentKey(entry) else "launcher/${file.parentFile!!.name}/${file.name}"
        Uri.Builder().scheme("content").authority("$packageName.exports")
            .appendPath(key).appendPath(name).build()
    }
}

internal fun Context.exportShareIntent(
    files: List<File>,
    library: ManagedFileLibrary = ManagedFileLibrary(filesDir, getExternalFilesDir(null))
): Intent {
    val names = ExportNameSet()
    val uris = ArrayList(files.map { exportUri(it, library, names) })
    val multiple = uris.size > 1
    return Intent(if (multiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
        type = files.map { it.mime() }.distinct().singleOrNull() ?: "*/*"
        if (multiple) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        else putExtra(Intent.EXTRA_STREAM, uris.single())
        clipData = ClipData.newRawUri(uris.first().lastPathSegment, uris.first()).apply {
            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

class ExportShareProvider : ContentProvider() {
    private val app get() = requireNotNull(context)
    private val library by lazy { ManagedFileLibrary(app.filesDir, app.getExternalFilesDir(null)) }

    override fun onCreate() = true

    private fun resolve(uri: Uri): File {
        val parts = uri.pathSegments
        if (parts.size != 2 || parts.last().any { it == '/' || it == '\\' || it.isISOControl() }) {
            throw FileNotFoundException()
        }
        val key = parts.first()
        val file = if (key.startsWith("launcher/")) {
            val candidate = File(app.cacheDir, key.removePrefix("launcher/"))
            if (!EntryOutput.owns(app.cacheDir, candidate)) throw FileNotFoundException()
            candidate
        } else {
            try {
                library.entryForDocument(key).file
            } catch (error: LibraryException) {
                throw FileNotFoundException().apply { initCause(error) }
            }
        }
        if (!file.isFile || !file.extension.equals(parts.last().substringAfterLast('.', ""), true)) {
            throw FileNotFoundException()
        }
        return file
    }

    override fun getType(uri: Uri): String? = uri.lastPathSegment?.let { File(it).mime() }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val file = resolve(uri)
        val values = mapOf(OpenableColumns.DISPLAY_NAME to uri.lastPathSegment, OpenableColumns.SIZE to file.length())
        val columns = projection?.filter(values::containsKey) ?: values.keys.toList()
        return MatrixCursor(columns.toTypedArray()).apply { addRow(columns.map { values[it] }) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
}
