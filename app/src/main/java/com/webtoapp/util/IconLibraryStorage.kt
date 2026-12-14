package com.webtoapp.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.AtomicFile
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.i18n.Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class IconLibraryItem(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

object IconLibraryStorage {

    private const val TAG = "IconLibraryStorage"
    private const val LIBRARY_DIR = "icon_library"
    private val filesLock = Mutex()
    private val _iconsFlow = MutableStateFlow<List<IconLibraryItem>>(emptyList())
    val iconsFlow = _iconsFlow.asStateFlow()

    suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        filesLock.withLock {
            val files = getLibraryDir(context).listFiles().orEmpty()
            _iconsFlow.value = files.mapNotNull { file ->
                if (file.isFile && isImageFile(file.name)) {
                    IconLibraryItem(
                        id = file.nameWithoutExtension,
                        path = file.absolutePath,
                        name = file.nameWithoutExtension,
                        createdAt = file.lastModified()
                    )
                } else null
            }.sortedByDescending { it.createdAt }
        }
    }

    suspend fun saveFromUri(
        context: Context,
        uri: Uri,
        name: String = Strings.icon
    ): IconLibraryItem? = withContext(Dispatchers.IO) {
        try {
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BoundedBitmaps.decodeBoundedBitmapStream(it)
            } ?: return@withContext null

            try {
                savePng(context, bitmap, name)
            } finally {
                bitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Operation failed", e)
            null
        }
    }

    suspend fun saveFromBitmap(
        context: Context,
        bitmap: Bitmap,
        name: String
    ): IconLibraryItem? = withContext(Dispatchers.IO) {
        try {
            savePng(context, bitmap, name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Could not save icon", e)
            null
        }
    }

    private suspend fun savePng(context: Context, bitmap: Bitmap, name: String): IconLibraryItem = filesLock.withLock {
        val id = "lib_${UUID.randomUUID()}"
        val file = File(getLibraryDir(context), "$id.png")
        val atomicFile = AtomicFile(file)
        val stream = atomicFile.startWrite()
        try {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
            atomicFile.finishWrite(stream)
        } catch (e: Exception) {
            atomicFile.failWrite(stream)
            throw e
        }

        check(file.isFile && file.length() > 0)
        val item = IconLibraryItem(id = id, path = file.absolutePath, name = name)
        _iconsFlow.value = listOf(item) + _iconsFlow.value
        item
    }

    suspend fun delete(item: IconLibraryItem): Boolean = withContext(Dispatchers.IO) {
        filesLock.withLock {
            val file = File(item.path)
            if (file.delete() || !file.exists()) {
                _iconsFlow.value = _iconsFlow.value.filter { it.id != item.id }
                true
            } else false
        }
    }

    fun getIcons(): List<IconLibraryItem> = _iconsFlow.value

    private fun getLibraryDir(context: Context): File {
        val dir = File(context.filesDir, LIBRARY_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun isImageFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".png") || lower.endsWith(".jpg") ||
               lower.endsWith(".jpeg") || lower.endsWith(".webp")
    }
}
