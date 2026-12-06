package com.webtoapp.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.i18n.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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
    private val _iconsFlow = MutableStateFlow<List<IconLibraryItem>>(emptyList())
    val iconsFlow: Flow<List<IconLibraryItem>> = _iconsFlow

    suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        val libraryDir = getLibraryDir(context)
        val icons = mutableListOf<IconLibraryItem>()

        libraryDir.listFiles()?.forEach { file ->
            if (file.isFile && isImageFile(file.name)) {
                icons.add(
                    IconLibraryItem(
                        id = file.nameWithoutExtension,
                        path = file.absolutePath,
                        name = file.nameWithoutExtension,
                        createdAt = file.lastModified()
                    )
                )
            }
        }

        _iconsFlow.value = icons.sortedByDescending { it.createdAt }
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

            val id = "lib_${UUID.randomUUID().toString().take(8)}"
            val file = File(getLibraryDir(context), "$id.png")

            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val item = IconLibraryItem(
                id = id,
                path = file.absolutePath,
                name = name
            )

            _iconsFlow.value = listOf(item) + _iconsFlow.value
            item
        } catch (e: Exception) {
            AppLogger.e(TAG, "Operation failed", e)
            null
        }
    }

    suspend fun delete(context: Context, item: IconLibraryItem) = withContext(Dispatchers.IO) {
        try {
            File(item.path).delete()
            _iconsFlow.value = _iconsFlow.value.filter { it.id != item.id }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Operation failed", e)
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
