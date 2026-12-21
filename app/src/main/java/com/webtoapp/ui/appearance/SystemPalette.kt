package com.webtoapp.ui.appearance

import android.content.ComponentCallbacks
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SystemPalette(
    val lightPrimary: Color,
    val darkPrimary: Color,
    val lightTertiary: Color,
    val darkTertiary: Color
) {
    fun toBundle() = Bundle().apply {
        putIntArray("colors", intArrayOf(lightPrimary.toArgb(), darkPrimary.toArgb(), lightTertiary.toArgb(), darkTertiary.toArgb()))
    }

    companion object {
        @RequiresApi(31)
        fun read(context: Context): SystemPalette {
            val light = dynamicLightColorScheme(context)
            val dark = dynamicDarkColorScheme(context)
            return SystemPalette(light.primaryContainer, dark.primaryContainer, light.tertiaryContainer, dark.tertiaryContainer)
        }

        fun fromBundle(bundle: Bundle?): SystemPalette? {
            val colors = bundle?.getIntArray("colors")?.takeIf { it.size == 4 } ?: return null
            return SystemPalette(Color(colors[0]), Color(colors[1]), Color(colors[2]), Color(colors[3]))
        }
    }
}

internal class SystemPaletteTracker(private var local: SystemPalette) {
    var current by mutableStateOf(local)
        private set

    suspend fun refresh(updated: SystemPalette, readIsolated: suspend () -> SystemPalette?) {
        if (updated != local) {
            local = updated
            current = updated
        } else {
            readIsolated()?.let { current = it }
        }
    }
}

internal object SystemPaletteUpdates {
    private var tracker: SystemPaletteTracker? = null
    val current: SystemPalette? get() = tracker?.current

    fun observe(context: Context, scope: CoroutineScope) {
        if (Build.VERSION.SDK_INT < 35) return
        val configuration = Configuration(context.resources.configuration)
        val palettes = SystemPaletteTracker(SystemPalette.read(context))
        tracker = palettes
        var refresh: Job? = null
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onLowMemory() = Unit

            override fun onConfigurationChanged(newConfig: Configuration) {
                val changes = configuration.updateFrom(newConfig)
                if (!Configuration.needNewResources(changes and ActivityInfo.CONFIG_FONT_SCALE.inv(), 0)) return
                refresh?.cancel()
                refresh = scope.launch(Dispatchers.Main.immediate) {
                    palettes.refresh(SystemPalette.read(context)) {
                        withContext(Dispatchers.IO) {
                            val uri = Uri.parse("content://${context.packageName}.systempalette")
                            SystemPalette.fromBundle(context.contentResolver.call(uri, "colors", null, null))
                        }
                    }
                }
            }
        })
    }
}

class SystemPaletteProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "colors" || Build.VERSION.SDK_INT < 35) return null
        return SystemPalette.read(requireContext()).toBundle()
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
