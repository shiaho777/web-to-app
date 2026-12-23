package com.webtoapp.core.webview

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.content.ContextCompat
import com.webtoapp.data.model.usesLegacyMediaPermission
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileNotFoundException
import java.io.InputStream

internal fun mediaError(code: String) = JSONObject().put("ok", false).put("error", code)

internal inline fun mediaResult(block: () -> JSONObject): JSONObject = try {
    block()
} catch (e: LocalDirectoryStore.StreamFileException) {
    mediaError(e.code)
} catch (e: SecurityException) {
    mediaError("PERMISSION_DENIED")
} catch (e: FileNotFoundException) {
    mediaError("NOT_FOUND")
} catch (e: Exception) {
    mediaError("READ_FAILED")
}

internal class LocalMediaLibrary(
    private val context: Context,
    kinds: Collection<String>,
    private val folder: LocalDirectoryStore?
) {
    private val resolver = context.contentResolver
    private val collections = mapOf(
        "audio" to MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        "video" to MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        "images" to MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    ).filterKeys { it in kinds }
    private val legacy = usesLegacyMediaPermission(Build.VERSION.SDK_INT, context.applicationInfo.targetSdkVersion)
    private val partialPermission = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
    private val declared by lazy {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
    }

    private fun granted(name: String) =
        ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED

    private fun permission(kind: String) =
        if (legacy) "android.permission.READ_EXTERNAL_STORAGE" else "android.permission.READ_MEDIA_${kind.uppercase()}"

    private fun supportsSelection(kind: String) =
        !legacy && Build.VERSION.SDK_INT >= 34 && kind != "audio" && partialPermission in declared

    fun permissions(kind: String): Array<String> {
        if (kind !in collections || permission(kind) !in declared) return emptyArray()
        return if (supportsSelection(kind)) arrayOf(permission(kind), partialPermission) else arrayOf(permission(kind))
    }

    fun access(kind: String): String = when {
        kind !in collections -> "disabled"
        granted(permission(kind)) -> "full"
        supportsSelection(kind) && granted(partialPermission) -> "partial"
        else -> "denied"
    }

    fun status(): JSONObject = JSONObject().apply {
        put("ok", true)
        put("media", JSONObject().apply { for (kind in collections.keys) put(kind, access(kind)) })
        folder?.let { put("folder", JSONObject(it.info())) }
        if (collections.isNotEmpty() && Build.VERSION.SDK_INT >= 30) {
            val volumes = JSONObject()
            val names = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrDefault(emptySet())
            for (volume in names.sorted()) {
                runCatching {
                    volumes.put(volume, "${MediaStore.getVersion(context, volume)}:${MediaStore.getGeneration(context, volume)}")
                }
            }
            put("generations", volumes)
        }
    }

    private fun collection(kind: String): Uri {
        val uri = collections[kind] ?: throw LocalDirectoryStore.StreamFileException("DISABLED", kind)
        if (access(kind) == "denied") throw SecurityException()
        return uri
    }

    fun scan(kind: String, after: Long, limit: Int, path: String = "", grantId: String = ""): JSONObject {
        if (after < 0 || limit < 1) return mediaError("BAD_PAGE")
        val count = limit.coerceAtMost(200)
        if (kind == "folder") {
            if (after > Int.MAX_VALUE) return mediaError("BAD_PAGE")
            return folder?.listPage(path, after.toInt(), count, grantId) ?: mediaError("DISABLED")
        }
        val uri = collection(kind)
        val columns = linkedMapOf(
            MediaColumns._ID to "id",
            MediaColumns.DISPLAY_NAME to "name",
            MediaColumns.MIME_TYPE to "mime",
            MediaColumns.SIZE to "size",
            MediaColumns.DATE_MODIFIED to "modified"
        )
        if (Build.VERSION.SDK_INT >= 29) columns[MediaColumns.RELATIVE_PATH] = "folder"
        if (kind != "images") columns[MediaStore.Video.Media.DURATION] = "duration"
        if (kind == "audio") {
            columns[MediaStore.Audio.Media.ARTIST] = "artist"
            columns[MediaStore.Audio.Media.ALBUM] = "album"
        }
        val projection = columns.keys.toTypedArray()
        val names = columns.values.toList()
        val where = "${MediaColumns._ID} > ?"
        val values = arrayOf(after.toString())
        val sort = "${MediaColumns._ID} ASC"
        val cursor = if (Build.VERSION.SDK_INT >= 26) {
            resolver.query(uri, projection, Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, values)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sort)
                putInt(ContentResolver.QUERY_ARG_LIMIT, count + 1)
            }, null)
        } else {
            resolver.query(uri, projection, where, values, sort)
        } ?: return mediaError("READ_FAILED")
        val entries = JSONArray()
        var next = after
        cursor.use {
            val indices = projection.map(it::getColumnIndex)
            while (entries.length() < count && it.moveToNext()) {
                next = it.getLong(indices.first())
                val item = JSONObject()
                for ((i, index) in indices.withIndex()) {
                    if (index < 0 || it.isNull(index)) continue
                    item.put(names[i], when (names[i]) {
                        "size", "modified", "duration" -> it.getLong(index)
                        else -> it.getString(index)
                    })
                }
                entries.put(item)
            }
            return JSONObject().put("ok", true).put("entries", entries)
                .put("nextAfter", next.toString()).put("hasMore", it.moveToNext())
        }
    }

    fun file(kind: String, id: String, path: String, grantId: String): LocalDirectoryStore.StreamFile {
        if (kind == "folder") {
            if (grantId.isBlank()) throw LocalDirectoryStore.StreamFileException("NO_GRANT", path)
            return folder?.streamFile(path, grantId) ?: throw LocalDirectoryStore.StreamFileException("DISABLED", path)
        }
        val number = id.toLongOrNull()?.takeIf { it > 0 } ?: throw FileNotFoundException()
        val uri = ContentUris.withAppendedId(collection(kind), number)
        val columns = arrayOf(MediaColumns.SIZE, MediaColumns.MIME_TYPE)
        resolver.query(uri, columns, null, null, null)?.use {
            if (!it.moveToFirst()) throw FileNotFoundException()
            val size = if (it.isNull(0)) -1L else it.getLong(0)
            val mime = it.getString(1)?.takeIf { type -> mimePattern.matches(type) } ?: "application/octet-stream"
            return LocalDirectoryStore.StreamFile(size, mime, uri) { offset ->
                collection(kind)
                openAt(uri, offset)
            }
        }
        throw FileNotFoundException()
    }

    private fun openAt(uri: Uri, offset: Long): InputStream {
        val stream = resolver.openInputStream(uri) ?: throw FileNotFoundException()
        try {
            var left = offset
            while (left > 0) {
                val skipped = stream.skip(left)
                if (skipped > 0) left -= skipped else {
                    if (stream.read() < 0) throw FileNotFoundException()
                    left--
                }
            }
            return stream
        } catch (e: Exception) {
            stream.close()
            throw e
        }
    }

    private companion object {
        val mimePattern = Regex("[a-zA-Z0-9.+_-]+/[a-zA-Z0-9.+_-]+")
    }
}
