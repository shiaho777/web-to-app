package com.webtoapp.util

import android.content.ContentValues
import android.content.Context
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

internal data class DownloadArtifact(
    val name: String,
    val path: String,
    val uri: Uri? = null
) {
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
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, requestedName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException(Strings.cannotWriteFile)
                    try {
                        val output = resolver.openOutputStream(uri) ?: throw IOException(Strings.cannotWriteFile)
                        output.use(write)
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        if (resolver.update(uri, values, null, null) != 1) throw IOException(Strings.cannotWriteFile)
                        fromUri(context, uri, requestedName)
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }
                }
            }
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
