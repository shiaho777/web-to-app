package com.webtoapp.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.iconeditor.MaterialIconArtwork
import com.webtoapp.core.iconeditor.MaterialSymbolCatalog
import com.webtoapp.core.iconeditor.render
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.IconLibraryItem
import com.webtoapp.util.IconLibraryStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class IconLibraryViewModel : ViewModel() {
    var saving by mutableStateOf(false)
        private set
    var result by mutableStateOf<Result?>(null)
        private set

    data class Result(val request: String, val path: String?)

    fun importImage(request: String, context: Context, uri: Uri) {
        val app = context.applicationContext
        save(request) { IconLibraryStorage.saveFromUri(app, uri) }
    }

    fun create(request: String, context: Context, artwork: MaterialIconArtwork, catalog: MaterialSymbolCatalog, name: String) {
        val app = context.applicationContext
        save(request) {
            withContext(Dispatchers.Default) {
                val bitmap = artwork.render(catalog.typeface)
                try {
                    IconLibraryStorage.saveFromBitmap(app, bitmap, name)
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun save(request: String, write: suspend () -> IconLibraryItem?) {
        if (saving) return
        saving = true
        result = null
        viewModelScope.launch {
            try {
                result = Result(request, write()?.path)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.e("IconLibrary", "Unable to save icon", error)
                result = Result(request, null)
            } finally {
                saving = false
            }
        }
    }

    fun consume(completed: Result) {
        if (result == completed) result = null
    }
}
