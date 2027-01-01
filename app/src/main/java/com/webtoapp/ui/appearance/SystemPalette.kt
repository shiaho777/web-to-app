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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.lerp
import com.webtoapp.ui.theme.RuntimeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Tint { SOFT, STANDARD, RICH }

internal data class SystemPalette(val colors: RuntimeColors) {
    fun toBundle() = Bundle().apply {
        putStringArray("keys", colors.light.keys.toTypedArray())
        putIntArray("light", colors.light.values.toIntArray())
        putIntArray("dark", colors.light.keys.map { colors.dark.getValue(it) }.toIntArray())
    }

    fun tinted(strength: Tint): RuntimeColors {
        if (strength == Tint.STANDARD) return colors
        return RuntimeColors.capture(
            colors.apply(lightColorScheme(), false).withCardTint(strength),
            colors.apply(darkColorScheme(), true).withCardTint(strength)
        )
    }

    companion object {
        @RequiresApi(31)
        fun read(context: Context): SystemPalette = SystemPalette(
            RuntimeColors.capture(dynamicLightColorScheme(context), dynamicDarkColorScheme(context))
        )

        fun fromBundle(bundle: Bundle?): SystemPalette? {
            val keys = bundle?.getStringArray("keys") ?: return null
            val light = bundle.getIntArray("light") ?: return null
            val dark = bundle.getIntArray("dark") ?: return null
            if (keys.isEmpty() || keys.size != light.size || keys.size != dark.size) return null
            return SystemPalette(RuntimeColors(
                keys.indices.associate { keys[it] to light[it] },
                keys.indices.associate { keys[it] to dark[it] }
            ))
        }
    }
}

private fun ColorScheme.withCardTint(strength: Tint): ColorScheme {
    val soft = strength == Tint.SOFT
    fun tone(color: androidx.compose.ui.graphics.Color) =
        if (soft) lerp(color, surface, .38f) else lerp(color, primaryContainer, .24f)
    return copy(
        surfaceContainerLow = tone(surfaceContainerLow),
        surfaceContainer = tone(surfaceContainer),
        surfaceContainerHigh = tone(surfaceContainerHigh),
        surfaceContainerHighest = tone(surfaceContainerHighest)
    )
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
    private var tracker: Lazy<SystemPaletteTracker>? = null
    val current: SystemPalette? get() = tracker?.value?.current

    fun observe(context: Context, scope: CoroutineScope) {
        if (Build.VERSION.SDK_INT < 31 || tracker != null) return
        val configuration = Configuration(context.resources.configuration)
        val palettes = lazy { SystemPaletteTracker(SystemPalette.read(context)) }
        tracker = palettes
        var refresh: Job? = null
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onLowMemory() = Unit

            override fun onConfigurationChanged(newConfig: Configuration) {
                val changes = configuration.updateFrom(newConfig)
                if (!Configuration.needNewResources(changes and ActivityInfo.CONFIG_FONT_SCALE.inv(), 0)) return
                refresh?.cancel()
                refresh = scope.launch(Dispatchers.Main.immediate) {
                    palettes.value.refresh(SystemPalette.read(context)) {
                        withContext(Dispatchers.IO) {
                            if (Build.VERSION.SDK_INT < 35) return@withContext null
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
