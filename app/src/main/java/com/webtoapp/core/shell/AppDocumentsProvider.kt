package com.webtoapp.core.shell

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.system.ErrnoException
import android.system.OsConstants
import android.system.StructStat
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppDocumentsConfig
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

class AppDocumentsProvider : DocumentsProvider() {
    companion object {
        private val rootColumns = arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE,
            Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_MIME_TYPES, Root.COLUMN_AVAILABLE_BYTES)
        private val documentColumns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        private val lock = Any()
        private fun authority(context: Context) = "${context.packageName}.documents"
        private fun prefs(context: Context) = context.getSharedPreferences("app_documents", Context.MODE_PRIVATE)

        @Volatile
        internal var activated = false
            set(value) {
                if (value == field) return
                field = value
                val app = WebToAppApplication.getInstance()
                app.contentResolver.notifyChange(DocumentsContract.buildRootsUri(authority(app)), null)
            }

        internal fun clearDisabledScope(context: Context) = synchronized(lock) {
            val state = prefs(context)
            if (state.contains("scope")) state.edit().clear().apply()
        }

        internal fun revoke(context: Context) = synchronized(lock) {
            val authority = authority(context)
            check(prefs(context).edit().clear().commit())
            val callingIdentity = Binder.clearCallingIdentity()
            try {
                context.revokeUriPermission(Uri.Builder().scheme("content").authority(authority).build(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                context.contentResolver.notifyChange(DocumentsContract.buildRootsUri(authority), null)
            } finally {
                Binder.restoreCallingIdentity(callingIdentity)
            }
        }
    }

    private data class Area(val id: String, val title: String, val writable: Boolean, val files: AppDocumentFiles)
    private data class Entry(val area: Area, val parts: List<String>) {
        val id get() = (listOf(area.id) + parts).joinToString("/")
        fun checkWritable() {
            if (!area.writable) throw SecurityException()
        }
    }

    private val app get() = requireNotNull(context)

    override fun onCreate() = true

    private fun areas(): List<Area> {
        val config = WebToAppApplication.shellMode.getConfig() ?: return emptyList()
        if (config.activationEnabled && !activated) return emptyList()
        val options = config.appDocuments?.effective(config.appType) ?: return emptyList()
        val policy = listOf(options.grantId, config.appType, options.shared, options.downloads, options.runtimeData,
            options.logs, options.writable).joinToString("/")
        val prefs = prefs(app)
        val previous = prefs.getString("scope", null)
        val scope = previous?.takeIf { prefs.getString("policy", null) == policy }
            ?: UUID.randomUUID().toString().also {
                if (previous != null) revoke(app)
                check(prefs.edit().putString("policy", policy).putString("scope", it).commit())
            }
        val label = options.title.ifBlank { config.appName }
        return buildList {
            fun addArea(key: String, title: String, files: AppDocumentFiles) {
                add(Area("$scope-$key", "$label · $title", options.writable && !files.logs, files))
            }
            if (options.shared) addArea("shared", Strings.permissionSharedFiles, AppDocumentFiles(app.filesDir, listOf("shared")))
            if (options.downloads) app.getExternalFilesDir(null)?.let {
                addArea("downloads", Strings.documentsDownloads, AppDocumentFiles(it, listOf(Environment.DIRECTORY_DOWNLOADS)))
            }
            if (options.runtimeData) AppDocumentsConfig.runtimeProject(config.appType)?.let {
                addArea("data", Strings.documentsData, AppDocumentFiles(app.filesDir, listOf(".wta-runtime", it, "data"), runtime = true))
            }
            if (options.logs) addArea("logs", Strings.logs, AppDocumentFiles(app.filesDir, listOf("logs"), logs = true))
        }
    }

    private fun resolve(id: String): Entry {
        if (id.length > 4096) throw FileNotFoundException()
        val segments = id.split('/')
        val area = areas().firstOrNull { it.id == segments.first() } ?: throw FileNotFoundException()
        val parts = segments.drop(1)
        if (parts.any { !area.files.accepts(it) }) throw FileNotFoundException()
        return Entry(area, parts)
    }

    override fun queryRoots(projection: Array<out String>?): Cursor = synchronized(lock) {
        val columns = projection ?: rootColumns
        MatrixCursor(columns).apply {
            for (area in areas()) {
                addRow(columns.map {
                    when (it) {
                        Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID -> area.id
                        Root.COLUMN_TITLE -> area.title
                        Root.COLUMN_FLAGS -> Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_IS_CHILD or
                            (if (area.writable) Root.FLAG_SUPPORTS_CREATE else 0)
                        Root.COLUMN_ICON -> app.applicationInfo.icon
                        Root.COLUMN_MIME_TYPES -> "*/*"
                        Root.COLUMN_AVAILABLE_BYTES -> area.files.base.usableSpace
                        else -> null
                    }
                })
            }
            setNotificationUri(app.contentResolver, DocumentsContract.buildRootsUri(authority(app)))
        }
    }

    private fun MatrixCursor.include(entry: Entry, info: StructStat) {
        val directory = OsConstants.S_ISDIR(info.st_mode)
        val name = entry.parts.lastOrNull() ?: entry.area.title
        val mime = if (directory) Document.MIME_TYPE_DIR else
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                ?: "application/octet-stream"
        var flags = if (Build.VERSION.SDK_INT >= 26) Document.FLAG_SUPPORTS_SETTINGS else 0
        if (entry.area.writable) {
            flags = flags or if (directory) Document.FLAG_DIR_SUPPORTS_CREATE else Document.FLAG_SUPPORTS_WRITE
            if (entry.parts.isNotEmpty()) flags = flags or Document.FLAG_SUPPORTS_RENAME or Document.FLAG_SUPPORTS_DELETE
        }
        addRow(columnNames.map {
            when (it) {
                Document.COLUMN_DOCUMENT_ID -> entry.id
                Document.COLUMN_DISPLAY_NAME -> name
                Document.COLUMN_MIME_TYPE -> mime
                Document.COLUMN_FLAGS -> flags
                Document.COLUMN_SIZE -> if (directory) null else info.st_size
                Document.COLUMN_LAST_MODIFIED -> info.st_mtime * 1000
                else -> null
            }
        })
    }

    private fun childrenUri(id: String) = DocumentsContract.buildChildDocumentsUri(authority(app), id)

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor = access {
        val entry = resolve(documentId)
        MatrixCursor(projection ?: documentColumns).apply {
            entry.area.files.entry(entry.parts) { _, stat -> include(entry, stat) }
            setNotificationUri(app.contentResolver, childrenUri(documentId.substringBeforeLast('/')))
        }
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor = access {
        val entry = resolve(parentDocumentId)
        val files = entry.area.files
        MatrixCursor(projection ?: documentColumns).apply {
            files.directory(entry.parts) { parent ->
                for (file in parent.listFiles() ?: throw FileNotFoundException()) {
                    val info = files.stat(file) ?: continue
                    include(Entry(entry.area, entry.parts + file.name), info)
                }
            }
            setNotificationUri(app.contentResolver, childrenUri(parentDocumentId))
        }
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = try {
        access {
            val child = resolve(documentId)
            documentId.startsWith("$parentDocumentId/") && child.area.files.entry(child.parts) { _, _ -> true }
        }
    } catch (_: FileNotFoundException) {
        false
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun findDocumentPath(parentDocumentId: String?, childDocumentId: String): DocumentsContract.Path = access {
        val child = resolve(childDocumentId)
        child.area.files.entry(child.parts) { _, _ ->
            val path = child.parts.runningFold(child.area.id) { id, part -> "$id/$part" }
            val start = if (parentDocumentId == null) 0 else path.indexOf(parentDocumentId)
            if (start < 0) throw FileNotFoundException()
            DocumentsContract.Path(if (parentDocumentId == null) child.area.id else null, path.drop(start))
        }
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor = access {
        signal?.throwIfCanceled()
        val entry = resolve(documentId)
        if (mode != "r") entry.checkWritable()
        entry.area.files.entry(entry.parts) { file, info ->
            if (!OsConstants.S_ISREG(info.st_mode)) throw FileNotFoundException()
            entry.area.files.open(file, mode)
        }
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String = access {
        val entry = resolve(parentDocumentId)
        entry.checkWritable()
        val files = entry.area.files
        val name = files.directory(entry.parts) { files.create(it, displayName, mimeType == Document.MIME_TYPE_DIR) }
        app.contentResolver.notifyChange(childrenUri(parentDocumentId), null)
        "$parentDocumentId/$name"
    }

    override fun renameDocument(documentId: String, displayName: String): String = access {
        change(documentId) { file, _ -> rename(file, displayName) }
        documentId.substringBeforeLast('/') + "/" + displayName
    }

    override fun deleteDocument(documentId: String) = access {
        change(documentId) { file, info -> delete(file, info) }
    }

    private fun change(id: String, operation: AppDocumentFiles.(File, StructStat) -> Unit) {
        val entry = resolve(id)
        entry.checkWritable()
        if (entry.parts.isEmpty()) throw FileNotFoundException()
        val files = entry.area.files
        files.entry(entry.parts) { file, info -> files.operation(file, info) }
        app.contentResolver.notifyChange(childrenUri(id.substringBeforeLast('/')), null)
    }

    private fun <T> access(action: () -> T): T = synchronized(lock) {
        try {
            action()
        } catch (error: ErrnoException) {
            throw FileNotFoundException().apply { initCause(error) }
        } catch (error: IOException) {
            throw FileNotFoundException().apply { initCause(error) }
        }
    }
}
