package com.webtoapp.core.webview

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import com.webtoapp.core.logging.AppLogger
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

class LocalDirectoryStore internal constructor(
    private val context: Context,
    private val grantKey: String,
    private val rootOverride: (() -> DocumentFile?)?,
    private val writableOverride: Boolean?
) {
    constructor(context: Context, grantKey: String) : this(context, grantKey, null, null)

    private val lock = directoryLocks[prefsKey().hashCode().ushr(27)]
    private val grantIdKey get() = "id_" + prefsKey()
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var generation = 0L
    private var reading: ReadCursor? = null
    private val closeIdleReader = Runnable { synchronized(lock) { closeReader() } }

    private data class ReadCursor(
        val path: String,
        val rootUri: Uri,
        val size: Long,
        val input: FileInputStream,
        val start: Long?,
        var position: Long = 0
    )

    private data class StreamKey(val store: LocalDirectoryStore, val generation: Long, val grant: String, val path: List<String>)

    internal data class StreamFile(
        val size: Long,
        val mime: String,
        val key: Any? = null,
        val open: (Long) -> InputStream?
    )

    internal class StreamFileException(val code: String, message: String) : IOException(message)

    fun info(): String = synchronized(lock) { infoLocked() }

    fun remember(uri: Uri): String = synchronized(lock) {
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val persistedWrite = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, readWrite)
            true
        }.getOrDefault(false)
        if (!persistedWrite) {
            val persistedRead = runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.getOrDefault(false)
            if (!persistedRead) {
                return error("PERSIST_FAILED", "The system did not grant access to that folder")
            }
        }
        val root = DocumentFile.fromTreeUri(context, uri)
        if (root == null || !root.canRead()) {
            runCatching { context.contentResolver.releasePersistableUriPermission(uri, readWrite) }
            return error("PERSIST_FAILED", "The selected folder cannot be read")
        }
        val previous = storedUri()
        if (previous != null && previous != uri && !shared(previous)) {
            runCatching { context.contentResolver.releasePersistableUriPermission(previous, readWrite) }
        }
        val id = if (previous == uri) prefs.getString(grantIdKey, null) else null
        prefs.edit().putString(prefsKey(), uri.toString())
            .putString(grantIdKey, id ?: java.util.UUID.randomUUID().toString()).apply()
        invalidateReads()
        infoLocked()
    }

    private fun shared(uri: Uri) = prefs.all.any { (key, value) ->
        key != prefsKey() && key.startsWith("grant_") && value == uri.toString()
    }

    fun release(): String = synchronized(lock) {
        invalidateReads()
        val uri = storedUri()
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if (!shared(uri)) runCatching { context.contentResolver.releasePersistableUriPermission(uri, flags) }
            prefs.edit().remove(prefsKey()).remove(grantIdKey).apply()
        }
        infoLocked()
    }

    fun list(relativePath: String): String = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath) ?: return error("BAD_PATH", "That path is not inside the folder")
        val root = root() ?: return error("NO_GRANT", "No folder has been chosen")
        val node = if (parts.isEmpty()) root else walk(root, parts) ?: return error("NOT_FOUND", "No such entry")
        if (!node.isDirectory) return error("NOT_A_DIRECTORY", "That entry is a file")
        val children = node.listFiles()
        val entries = JSONArray()
        var truncated = false
        for ((index, child) in children.withIndex()) {
            if (index >= MAX_LIST) {
                truncated = true
                break
            }
            val name = child.name ?: continue
            entries.put(JSONObject().apply {
                put("name", name)
                put("directory", child.isDirectory)
                put("size", if (child.isFile) child.length().coerceAtLeast(0L) else 0L)
            })
        }
        JSONObject().apply {
            put("ok", true)
            put("entries", entries)
            put("truncated", truncated)
        }.toString()
    }

    internal fun listPage(relativePath: String, offset: Int, limit: Int, expectedGrant: String): JSONObject = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath) ?: return mediaError("BAD_PATH")
        val root = root() ?: return mediaError("NO_GRANT")
        val grant = grantId()
        if (expectedGrant.isNotEmpty() && grant != expectedGrant) return mediaError("STALE_GRANT")
        val node = walk(root, parts) ?: return mediaError("NOT_FOUND")
        if (!node.isDirectory) return mediaError("NOT_A_DIRECTORY")
        val entries = JSONArray()
        var next = offset
        fun add(name: String?, type: String?, size: Long, modified: Long) {
            next++
            if (name == null || parseDirectoryPath(name) != listOf(name)) return
            val path = (parts + name).joinToString("/")
            val directory = type == Document.MIME_TYPE_DIR
            entries.put(JSONObject().put("name", name).put("path", path).put("directory", directory)
                .put("mime", type ?: mimeFor(name)).put("size", size).put("modified", modified / 1000))
        }
        val more = if (node.uri.scheme == "file") {
            val files = node.listFiles()
            while (next < files.size && entries.length() < limit) {
                val child = files[next]
                add(child.name, if (child.isDirectory) Document.MIME_TYPE_DIR else child.type, child.length(), child.lastModified())
            }
            next < files.size
        } else {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(node.uri, DocumentsContract.getDocumentId(node.uri))
            val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
            val cursor = context.contentResolver.query(uri, columns, null, null, null) ?: return mediaError("READ_FAILED")
            cursor.use {
                if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) return mediaError("LOADING")
                if (it.extras.containsKey(DocumentsContract.EXTRA_ERROR)) return mediaError("READ_FAILED")
                it.moveToPosition(offset - 1)
                while (entries.length() < limit && it.moveToNext()) {
                    add(it.getString(0), it.getString(1), if (it.isNull(2)) -1 else it.getLong(2), it.getLong(3))
                }
                it.moveToNext()
            }
        }
        JSONObject().put("ok", true).put("entries", entries).put("nextAfter", next.toString())
            .put("hasMore", more).put("grantId", grant)
    }

    fun read(relativePath: String, offset: Long, length: Int): String = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath) ?: return error("BAD_PATH", "That path is not inside the folder")
        if (parts.isEmpty()) return error("BAD_PATH", "Name the file to read")
        val root = root(verifyReadable = false) ?: run {
            closeReader()
            return error("NO_GRANT", "No folder has been chosen")
        }
        val requested = length.coerceIn(0, MAX_CHUNK)
        val safeOffset = offset.coerceAtLeast(0L)
        val path = parts.joinToString("/")
        val cursor = try {
            reading?.takeIf {
                it.path == path && it.rootUri == root.uri && (it.start != null || safeOffset >= it.position)
            } ?: run {
                closeReader()
                val node = walk(root, parts) ?: return error("NOT_FOUND", "No such file")
                if (!node.isFile) return error("NOT_A_FILE", "That entry is a folder")
                val stream = openInput(node)
                ReadCursor(path, root.uri, node.length(), stream, streamPosition(stream)).also { reading = it }
            }
        } catch (e: IOException) {
            AppLogger.w(TAG, "Directory open failed", e)
            return error("IO", "Could not read that file")
        }
        val sizeKnown = cursor.size > 0
        val toRead = if (sizeKnown) minOf(requested.toLong(), (cursor.size - safeOffset).coerceAtLeast(0)).toInt()
            else requested
        val data = try {
            if (toRead == 0) ByteArray(0) else {
                moveTo(cursor, safeOffset)
                readBytes(cursor.input, toRead).also { cursor.position += it.size }
            }
        } catch (e: IOException) {
            closeReader()
            AppLogger.w(TAG, "Directory read failed", e)
            return error("IO", "Could not read that file")
        }
        val eof = (sizeKnown && safeOffset + data.size >= cursor.size) || data.size < toRead
        if (eof) {
            closeReader()
        } else {
            readerHandler.removeCallbacks(closeIdleReader)
            readerHandler.postDelayed(closeIdleReader, 5_000)
        }
        readPayload(if (sizeKnown) cursor.size else safeOffset + data.size, safeOffset, data, eof)
    }

    internal fun streamFile(relativePath: String, expectedGrant: String? = null): StreamFile = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath)?.takeIf { it.isNotEmpty() }
            ?: throw StreamFileException("BAD_PATH", "Name a file inside the folder")
        val root = root(verifyReadable = false) ?: throw StreamFileException("NO_GRANT", "No folder has been chosen")
        val grant = grantId()
        if (expectedGrant != null && expectedGrant != grant) throw StreamFileException("STALE_GRANT", relativePath)
        val node = walk(root, parts) ?: throw StreamFileException("NOT_FOUND", "No such file in the granted folder")
        if (!node.isFile) throw StreamFileException("NOT_A_FILE", "That entry is a folder")
        val size = node.length().takeIf { it > 0 || node.uri.scheme == "file" } ?: -1L
        val currentGrant = generation
        StreamFile(size, mimeFor(parts.last()), StreamKey(this, currentGrant, grant, parts)) { offset ->
            synchronized(lock) {
                if (currentGrant != generation || grant != prefs.getString(grantIdKey, null) || root(verifyReadable = false)?.uri != root.uri) {
                    null
                } else {
                    openStreamAt(node, offset)
                }
            }
        }
    }

    private fun openStreamAt(node: DocumentFile, offset: Long): FileInputStream? {
        val input = try {
            openInput(node)
        } catch (e: IOException) {
            AppLogger.w(TAG, "Directory stream could not open", e)
            return null
        }
        try {
            if (offset > 0) {
                val start = streamPosition(input)
                if (start != null) input.channel.position(start + offset) else skipFully(input, offset)
            }
            return input
        } catch (e: IOException) {
            input.close()
            AppLogger.w(TAG, "Directory stream could not seek", e)
            return null
        }
    }

    private fun moveTo(cursor: ReadCursor, offset: Long) {
        if (offset == cursor.position) return
        if (cursor.start != null) cursor.input.channel.position(cursor.start + offset)
        else skipFully(cursor.input, offset - cursor.position)
        cursor.position = offset
    }

    private fun streamPosition(input: FileInputStream): Long? = try {
        input.channel.position()
    } catch (_: IOException) {
        null
    }

    private fun readBytes(input: InputStream, count: Int): ByteArray {
        val bytes = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(bytes, offset, count - offset)
            if (read < 0) break
            offset += read
        }
        return if (offset == count) bytes else bytes.copyOf(offset)
    }

    private fun invalidateReads() {
        generation++
        closeReader()
    }

    private fun closeReader() {
        readerHandler.removeCallbacks(closeIdleReader)
        val previous = reading
        reading = null
        if (previous != null) {
            try {
                previous.input.close()
            } catch (e: IOException) {
                AppLogger.w(TAG, "Could not close directory file", e)
            }
        }
    }

    internal fun entry(id: String, relativePath: String, directory: Boolean, create: Boolean): String = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath) ?: return error("BAD_PATH", "Invalid entry path")
        if (parts.isEmpty() || parts.joinToString("/") != relativePath) return error("BAD_PATH", "Invalid entry path")
        val root = root() ?: return error("NO_GRANT", "No folder has been chosen")
        if (id != grantId()) return error("NO_GRANT", "The folder has changed")
        val parent = walk(root, parts.dropLast(1)) ?: return error("NOT_FOUND", "Missing parent folder")
        if (!parent.isDirectory) return error("NOT_A_DIRECTORY", "The parent is a file")
        val name = parts.last()
        if (create && !writable()) return error("READ_ONLY", "This folder was granted for reading only")
        val node = parent.findFile(name) ?: run {
            if (!create) return error("NOT_FOUND", "No such entry")
            val created = if (directory) parent.createDirectory(name) else parent.createFile(mimeFor(name), name)
            if (created == null) return error("IO", "Could not create the entry")
            if (created.name != name) {
                created.delete()
                return error("IO", "The provider changed the entry name")
            }
            created
        }
        if (node.isDirectory != directory) return error("TYPE_MISMATCH", "Entry type mismatch")
        JSONObject().apply {
            put("ok", true)
            put("type", node.type.orEmpty())
            put("lastModified", node.lastModified())
        }.toString()
    }

    internal fun writeHandleChunk(id: String, path: String, data: String, append: Boolean): String = synchronized(lock) {
        val parts = parseDirectoryPath(path) ?: return error("BAD_PATH", "Invalid entry path")
        if (parts.isEmpty() || parts.joinToString("/") != path) return error("BAD_PATH", "Invalid entry path")
        val root = root() ?: return error("NO_GRANT", "No folder has been chosen")
        if (id != grantId()) return error("NO_GRANT", "The folder has changed")
        if (!writable()) return error("READ_ONLY", "This folder was granted for reading only")
        val target = walk(root, parts) ?: return error("NOT_FOUND", "No such file")
        if (!target.isFile) return error("TYPE_MISMATCH", "Expected a file")
        val bytes = decodeChunk(data) ?: return error("BAD_DATA", "Invalid file data")
        if (bytes.size > MAX_CHUNK) return error("TOO_LARGE", "Chunk is too large")
        writeResult(target, bytes, append)
    }

    fun write(relativePath: String, base64: String, append: Boolean): String = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath) ?: return error("BAD_PATH", "That path is not inside the folder")
        if (parts.isEmpty()) return error("BAD_PATH", "Name the file to write")
        if (!writable()) return error("READ_ONLY", "This folder was granted for reading only")
        val bytes = decodeChunk(base64) ?: return error("BAD_DATA", "The file data is not valid base64")
        if (bytes.size > MAX_CHUNK) return error("TOO_LARGE", "Write at most $MAX_CHUNK bytes per call")
        val root = root() ?: return error("NO_GRANT", "No folder has been chosen")
        val parent = ensureDirectory(root, parts.dropLast(1)) ?: return error("IO", "Could not create the parent folder")
        val name = parts.last()
        var existing = parent.findFile(name)
        if (existing != null && existing.isDirectory) return error("NOT_A_FILE", "A folder with that name already exists")
        val created = existing == null || !append
        if (existing != null && !append) {
            if (!existing.delete()) return error("IO", "Could not replace that file")
            existing = null
        }
        val target = existing ?: parent.createFile(mimeFor(name), name) ?: return error("IO", "Could not create that file")
        writeResult(target, bytes, append && !created)
    }

    private fun writeResult(target: DocumentFile, bytes: ByteArray, append: Boolean): String {
        invalidateReads()
        try {
            writeBytes(target, bytes, append)
        } catch (e: IOException) {
            AppLogger.w(TAG, "Directory write failed", e)
            return error("IO", "Could not write that file")
        }
        return JSONObject().apply {
            put("ok", true)
            put("size", target.length().coerceAtLeast(0L))
        }.toString()
    }

    fun delete(relativePath: String): String = synchronized(lock) {
        val parts = parseDirectoryPath(relativePath) ?: return error("BAD_PATH", "That path is not inside the folder")
        if (parts.isEmpty()) return error("BAD_PATH", "Refusing to delete the granted folder itself")
        if (!writable()) return error("READ_ONLY", "This folder was granted for reading only")
        val root = root() ?: return error("NO_GRANT", "No folder has been chosen")
        val node = walk(root, parts) ?: return error("NOT_FOUND", "No such entry")
        invalidateReads()
        if (!node.delete()) return error("IO", "Could not delete that entry")
        JSONObject().apply { put("ok", true) }.toString()
    }

    fun currentTreeUri(): Uri? = synchronized(lock) { storedUri() }

    private fun infoLocked(): String {
        val root = root()
        if (root == null) {
            return JSONObject().apply {
                put("ok", true)
                put("granted", false)
            }.toString()
        }
        return JSONObject().apply {
            put("ok", true)
            put("granted", true)
            put("grantId", grantId())
            put("name", root.name ?: "")
            put("writable", writable())
        }.toString()
    }

    private fun root(verifyReadable: Boolean = true): DocumentFile? {
        rootOverride?.let { return it() }
        val uri = storedUri() ?: return null
        val stillGranted = context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == uri && permission.isReadPermission
        }
        if (!stillGranted) {
            prefs.edit().remove(prefsKey()).remove(grantIdKey).apply()
            return null
        }
        return DocumentFile.fromTreeUri(context, uri)?.takeIf { !verifyReadable || it.canRead() }
    }

    private fun writable(): Boolean {
        writableOverride?.let { return it }
        val uri = storedUri() ?: return false
        return context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == uri && permission.isWritePermission
        }
    }

    private fun grantId(): String = prefs.getString(grantIdKey, null)
        ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString(grantIdKey, it).apply() }

    private fun storedUri(): Uri? {
        val raw = prefs.getString(prefsKey(), null) ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    private fun prefsKey(): String {
        val safe = buildString(grantKey.length) {
            for (ch in grantKey) {
                append(if (ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-') ch else '_')
            }
        }.take(120).ifBlank { "default" }
        return "grant_$safe"
    }

    private fun walk(root: DocumentFile, parts: List<String>): DocumentFile? {
        var current = root
        for (name in parts) {
            current = current.findFile(name) ?: return null
        }
        return current
    }

    private fun ensureDirectory(root: DocumentFile, parts: List<String>): DocumentFile? {
        var current = root
        for (name in parts) {
            val child = current.findFile(name)
            current = when {
                child == null -> current.createDirectory(name) ?: return null
                child.isDirectory -> child
                else -> return null
            }
        }
        return current
    }

    private fun writeBytes(node: DocumentFile, bytes: ByteArray, append: Boolean) {
        val uri = node.uri
        if (uri.scheme == "file") {
            val path = uri.path ?: throw IOException("missing file path")
            FileOutputStream(File(path), append).use { it.write(bytes) }
            return
        }
        val mode = if (append) "wa" else "wt"
        val stream = context.contentResolver.openOutputStream(uri, mode)
            ?: throw IOException("openOutputStream failed")
        stream.use { it.write(bytes) }
    }

    private fun openInput(node: DocumentFile): FileInputStream {
        val uri = node.uri
        if (uri.scheme == "file") {
            val path = uri.path ?: throw IOException("missing file path")
            return FileInputStream(File(path))
        }
        val descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r")
            ?: throw IOException("openAssetFileDescriptor failed")
        return try {
            descriptor.createInputStream()
        } catch (e: IOException) {
            descriptor.close()
            throw e
        }
    }

    private fun skipFully(input: InputStream, offset: Long) {
        var remaining = offset
        val discard = ByteArray(8192)
        while (remaining > 0) {
            val chunk = minOf(remaining, discard.size.toLong()).toInt()
            val read = input.read(discard, 0, chunk)
            if (read < 0) return
            remaining -= read
        }
    }

    private fun readPayload(size: Long, offset: Long, data: ByteArray, eof: Boolean): String {
        return JSONObject().apply {
            put("ok", true)
            put("size", size)
            put("offset", offset)
            put("length", data.size)
            put("data", Base64.encodeToString(data, Base64.NO_WRAP))
            put("eof", eof)
        }.toString()
    }

    private fun decodeChunk(base64: String): ByteArray? {
        if (base64.length > MAX_CHUNK * 2) return null
        val cleaned = buildString(base64.length) {
            for (ch in base64) {
                if (!ch.isWhitespace()) append(ch)
            }
        }
        if (cleaned.length > MAX_CHUNK * 2) return null
        if (cleaned.any { it !in BASE64_ALPHABET }) return null
        return try {
            Base64.decode(cleaned, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun mimeFor(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty() || ext == name.lowercase()) return "application/octet-stream"
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    companion object {
        private val directoryLocks = Array(32) { Any() }
        private val readerHandler by lazy { Handler(Looper.getMainLooper()) }
        private const val TAG = "LocalDirectory"
        private const val PREFS_NAME = "wta_local_directory"
        internal const val MAX_CHUNK = 256 * 1024
        private const val MAX_LIST = 2000
        private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/="

        private fun error(code: String, message: String): String {
            return JSONObject().apply {
                put("ok", false)
                put("error", code)
                put("message", message)
            }.toString()
        }
    }
}

internal fun parseDirectoryPath(raw: String): List<String>? {
    if (raw.length > 1024) return null
    if (raw.indexOf('\u0000') >= 0) return null
    var text = raw
    while (text.startsWith("/") || text.startsWith("\\")) text = text.substring(1)
    while (text.endsWith("/") || text.endsWith("\\")) text = text.dropLast(1)
    if (text.isEmpty()) return emptyList()
    val parts = text.split('/', '\\')
    if (parts.size > 32) return null
    val names = ArrayList<String>(parts.size)
    for (part in parts) {
        if (part.isEmpty() || part == ".") continue
        if (part == ".." || part.length > 255) return null
        names.add(part)
    }
    return names
}
