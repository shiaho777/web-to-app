package com.webtoapp.util

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.RequiresApi
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.io.RandomAccessFile
import java.util.UUID

internal data class DownloadArtifact(
    val name: String,
    val path: String,
    val uri: Uri? = null,
    val location: String? = null,
    val folder: Uri? = null
) {
    val displayPath: String get() = location?.takeIf { it.isNotBlank() }?.let { "$it/$name" } ?: name

    companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
        private val mediaStoreSaveLock = Any()

        @RequiresApi(Build.VERSION_CODES.Q)
        fun saveToDownloads(
            context: Context,
            requestedName: String,
            mimeType: String,
            write: (OutputStream) -> Unit
        ): DownloadArtifact = synchronized(mediaStoreSaveLock) {
            RandomAccessFile(File(context.noBackupFilesDir, "mediastore-download.lock"), "rw").use { lockFile ->
                lockFile.channel.lock().use {
                    savePendingDownload(context, requestedName, mimeType, true, write)
                }
            }
        }

        @RequiresApi(Build.VERSION_CODES.Q)
        private fun savePendingDownload(
            context: Context,
            name: String,
            mimeType: String,
            canRetry: Boolean,
            write: (OutputStream) -> Unit
        ): DownloadArtifact {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = try {
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException(Strings.cannotWriteFile)
            } catch (e: SQLiteConstraintException) {
                if (!canRetry || !e.isDownloadPathConflict()) throw e
                return savePendingDownload(context, retryName(name), mimeType, false, write)
            }
            var published = false
            try {
                val output = resolver.openOutputStream(uri) ?: throw IOException(Strings.cannotWriteFile)
                output.use(write)
                val backup = if (canRetry) resolver.openInputStream(uri) ?: throw IOException(Strings.cannotWriteFile) else null
                backup.use { source ->
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    try {
                        if (resolver.update(uri, values, null, null) != 1) throw IOException(Strings.cannotWriteFile)
                        published = true
                    } catch (e: SQLiteConstraintException) {
                        if (source == null || !e.isDownloadPathConflict()) throw e
                        return savePendingDownload(context, retryName(name), mimeType, false) { source.copyTo(it) }
                    }
                }
                return fromUri(context, uri, name)
            } finally {
                if (!published) {
                    try {
                        resolver.delete(uri, null, null)
                    } catch (e: RuntimeException) {
                        AppLogger.w("DownloadArtifact", "Could not remove pending download", e)
                    }
                }
            }
        }

        private fun SQLiteConstraintException.isDownloadPathConflict(): Boolean =
            message?.contains("UNIQUE constraint failed: files._data", ignoreCase = true) == true

        private fun retryName(name: String): String {
            val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
            return name.take(dot) + "-" + UUID.randomUUID().toString().take(8) + name.substring(dot)
        }

        fun fromFile(file: File): DownloadArtifact = DownloadArtifact(file.name, file.absolutePath)

        fun fromUri(context: Context, uri: Uri, requestedName: String): DownloadArtifact =
            DownloadArtifact(displayName(context, uri) ?: requestedName, uri.toString(), uri)

        fun displayName(context: Context, uri: Uri): String? {
            if (uri.scheme == "file") return uri.lastPathSegment?.takeIf { it.isNotBlank() }
            if (uri.scheme != "content") return null
            return try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column >= 0 && cursor.moveToFirst()) cursor.getString(column)?.takeIf { it.isNotBlank() } else null
                }
            } catch (e: RuntimeException) {
                AppLogger.w("DownloadArtifact", "Could not read saved download name", e)
                null
            }
        }

        fun isApk(fileName: String, mimeType: String): Boolean =
            fileName.endsWith(".apk", ignoreCase = true) ||
                mimeType.substringBefore(';').trim().equals(APK_MIME, ignoreCase = true)

        fun resolvedMimeType(fileName: String, mimeType: String): String =
            if (isApk(fileName, mimeType)) APK_MIME else mimeType

        fun requireContent(input: InputStream, emptyMessage: String): InputStream {
            val checked = PushbackInputStream(input)
            val firstByte = checked.read()
            if (firstByte == -1) throw EOFException(emptyMessage)
            checked.unread(firstByte)
            return checked
        }
    }
}
