package com.webtoapp.core.host.files

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.os.Build
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import androidx.annotation.RequiresApi
import java.io.FileNotFoundException
import java.io.IOException

class FileLibraryDocumentsProvider : DocumentsProvider() {
    companion object {
        internal fun authority(context: Context) = "${context.packageName}.library.documents"
        internal fun changesUri(context: Context) = DocumentsContract.buildRootsUri(authority(context))
        private val rootColumns = arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE,
            Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_MIME_TYPES)
        private val documentColumns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    }

    private val app get() = requireNotNull(context)
    private val documents by lazy {
        LibraryDocuments(ManagedFileLibrary(app.filesDir, app.getExternalFilesDir(null)))
    }
    private val appName get() = app.applicationInfo.loadLabel(app.packageManager).toString()

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val columns = projection ?: rootColumns
        return MatrixCursor(columns).apply {
            addRow(columns.map {
                when (it) {
                    Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID -> LibraryDocuments.ROOT
                    Root.COLUMN_TITLE -> appName
                    Root.COLUMN_FLAGS -> Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_IS_CHILD
                    Root.COLUMN_ICON -> app.applicationInfo.icon
                    Root.COLUMN_MIME_TYPES -> "*/*"
                    else -> null
                }
            })
            setNotificationUri(app.contentResolver, changesUri(app))
        }
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        fileQuery { cursor(listOf(documents.resolve(documentId)), projection) }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        fileQuery { cursor(documents.children(documents.resolve(parentDocumentId)), projection) }

    private fun cursor(items: List<LibraryDocument>, projection: Array<out String>?): Cursor {
        val columns = projection ?: documentColumns
        return MatrixCursor(columns).apply {
            for (item in items) {
                addRow(columns.map {
                    when (it) {
                        Document.COLUMN_DOCUMENT_ID -> item.id
                        Document.COLUMN_DISPLAY_NAME -> item.entry?.name ?: item.area?.label ?: appName
                        Document.COLUMN_MIME_TYPE -> if (item.directory) Document.MIME_TYPE_DIR else item.entry!!.file.mime()
                        Document.COLUMN_FLAGS -> 0
                        Document.COLUMN_SIZE -> item.entry?.takeUnless { entry -> entry.directory }?.bytes
                        Document.COLUMN_LAST_MODIFIED -> item.entry?.modified
                        else -> null
                    }
                })
            }
            setNotificationUri(app.contentResolver, changesUri(app))
        }
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        try { documents.isChild(parentDocumentId, documentId) } catch (_: IOException) { false }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun findDocumentPath(parentDocumentId: String?, childDocumentId: String): DocumentsContract.Path = fileQuery {
        val path = documents.path(documents.resolve(childDocumentId))
        val start = if (parentDocumentId == null) 0 else path.indexOf(parentDocumentId)
        if (start < 0) throw FileNotFoundException(childDocumentId)
        DocumentsContract.Path(if (parentDocumentId == null) LibraryDocuments.ROOT else null, path.drop(start))
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor = fileQuery {
        signal?.throwIfCanceled()
        val entry = documents.resolve(documentId).entry
        if (mode != "r" || entry == null || entry.directory) throw FileNotFoundException(documentId)
        ParcelFileDescriptor.open(entry.file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private inline fun <T> fileQuery(block: () -> T): T = try {
        block()
    } catch (error: FileNotFoundException) {
        throw error
    } catch (error: IOException) {
        throw FileNotFoundException(error.message).apply { initCause(error) }
    }
}
