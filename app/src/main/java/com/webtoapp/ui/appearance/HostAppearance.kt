package com.webtoapp.ui.appearance

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.ui.design.LocalActionContainer
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.theme.WebToAppTheme
import com.webtoapp.ui.theme.themeDataStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

internal enum class UiFont {
    MISANS, SYSTEM, IMPORTED;

    companion object {
        fun available(imported: Boolean, fdroid: Boolean = com.webtoapp.BuildConfig.FDROID) =
            entries.filter { (it != MISANS || !fdroid) && (it != IMPORTED || imported) }

        fun resolve(saved: String?, fdroid: Boolean = com.webtoapp.BuildConfig.FDROID): UiFont {
            val choices = available(true, fdroid)
            return choices.firstOrNull { it.name == saved } ?: choices.first()
        }
    }
}

internal data class Appearance(
    val key: String,
    val tint: Tint,
    val custom: String,
    val font: UiFont,
    val file: String?,
    val name: String?,
    val darkMode: ThemeManager.DarkModeSettings
)

internal class AppearanceStore(private val context: Context) {
    private val storage = context.themeDataStore
    private val palette = stringPreferencesKey("appearance_palette")
    private val tint = stringPreferencesKey("appearance_tint")
    private val custom = stringPreferencesKey("custom_color")
    private val font = stringPreferencesKey("ui_font")
    private val savedFile = stringPreferencesKey("ui_font_file")
    private val savedName = stringPreferencesKey("ui_font_name")
    private val folder = File(context.filesDir, "ui_fonts")

    val settings = storage.data.map { prefs ->
        val legacy = prefs[ThemeManager.KEY_ACCENT]?.takeIf { value -> AppAccent.entries.any { it.name == value } }
        val key = resolvePaletteKey(prefs[palette] ?: legacy)
        val strength = Tint.entries.find { it.name == prefs[tint] } ?: Tint.STANDARD
        Appearance(
            key, strength, prefs[custom] ?: Palette.entries.find { it.name == key }?.pale?.hex() ?: Palette.Fallback.pale.hex(),
            UiFont.resolve(prefs[font]),
            prefs[savedFile]?.takeIf { File(it).name == it && it.endsWith(".font") }, prefs[savedName],
            ThemeManager.darkMode(prefs)
        )
    }.distinctUntilChanged()

    val resolved = flow {
        var previous: Appearance? = null
        var family: FontFamily = FontFamily.Default
        settings.collect { appearance ->
            if (previous?.font != appearance.font || previous?.file != appearance.file) {
                family = resolveFont(appearance)
            }
            previous = appearance
            emit(appearance to family)
        }
    }.flowOn(Dispatchers.IO)

    suspend fun restoreDefaultColor() {
        storage.edit { prefs ->
            prefs.remove(palette)
            prefs.remove(ThemeManager.KEY_ACCENT)
            prefs.remove(tint)
        }
    }

    suspend fun chooseColor(key: String, reset: Boolean = false) {
        storage.edit { prefs ->
            if (AppAccent.entries.any { it.name == key }) {
                prefs.remove(palette)
                prefs[ThemeManager.KEY_ACCENT] = key
            } else {
                prefs[palette] = key
                if (key.parseSeed() != null) prefs[custom] = key
            }
            if (reset) prefs[tint] = Tint.STANDARD.name
        }
    }

    suspend fun setTint(value: Tint) {
        storage.edit { it[tint] = value.name }
    }

    suspend fun setFont(value: UiFont) {
        storage.edit { it[font] = value.name }
    }

    suspend fun importFont(uri: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        require(name.substringAfterLast('.').lowercase() in setOf("ttf", "ttc", "otf"))
        folder.mkdirs()
        val target = File(folder, "${UUID.randomUUID()}.font")
        var previous: String? = null
        var saved = false
        try {
            requireNotNull(resolver.openInputStream(uri)).buffered().use { input ->
                target.outputStream().buffered().use { output ->
                    val buffer = ByteArray(16384)
                    var size = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= 64L * 1024 * 1024)
                        output.write(buffer, 0, count)
                    }
                }
            }
            requireNotNull(loadImported(target.name))
            storage.edit { prefs ->
                previous = prefs[savedFile]
                prefs[savedFile] = target.name
                prefs[savedName] = name.substringAfterLast('/').substringBeforeLast('.').take(100)
                prefs[font] = UiFont.IMPORTED.name
            }
            saved = true
        } finally {
            if (!saved) target.delete()
        }
        previous?.takeIf { it.endsWith(".font") && it == File(it).name }?.let { File(folder, it).delete() }
    }

    private fun loadImported(name: String): FontFamily? {
        val file = File(folder, name)
        if (!file.isFile) return null
        return try {
            val face = if (android.os.Build.VERSION.SDK_INT >= 26) {
                Typeface.Builder(file).build()
            } else {
                Typeface.createFromFile(file).takeUnless { it == Typeface.DEFAULT }
            }
            face?.let { FontFamily(Font(file)) }
        } catch (_: RuntimeException) {
            null
        }
    }

    private val miSans by lazy {
        FontFamily(Font("fonts/misans_regular.ttf", context.assets))
    }

    suspend fun resolveFont(value: Appearance): FontFamily = withContext(Dispatchers.IO) {
        when (value.font) {
            UiFont.SYSTEM -> FontFamily.Default
            UiFont.MISANS -> if (com.webtoapp.BuildConfig.FDROID) FontFamily.Default else miSans
            UiFont.IMPORTED -> value.file?.let(::loadImported) ?: FontFamily.Default
        }
    }
}

internal class AppearanceState(val store: AppearanceStore) {
    var preview by mutableStateOf<Color?>(null)
}

internal val LocalAppearance = staticCompositionLocalOf<AppearanceState> { error("Missing host appearance") }
internal val LocalPreferences = compositionLocalOf<Appearance> { error("Missing host settings") }
internal val LocalSchemes = compositionLocalOf<AppearanceColors> { error("Missing theme previews") }

@Composable
internal fun HostAppearanceTheme(content: @Composable (Boolean) -> Unit) {
    val context = LocalContext.current
    val state = remember(context) { AppearanceState(AppearanceStore(context.applicationContext)) }
    val resolved by state.store.resolved.collectAsStateWithLifecycle(initialValue = null)
    val (appearance, font) = resolved ?: return
    val key = state.preview?.hex() ?: appearance.key
    val systemPalette = if (key == AppAccent.DYNAMIC.name) SystemPaletteUpdates.current else null
    val colors = remember(key, appearance.tint, LocalConfiguration.current, systemPalette) { context.appearanceColors(key, appearance.tint) }
    CompositionLocalProvider(
        LocalAppearance provides state,
        LocalPreferences provides appearance,
        LocalSchemes provides colors,
        com.webtoapp.ui.theme.LocalRuntimeColors provides remember(colors) {
            com.webtoapp.ui.theme.RuntimeColors.capture(colors.light, colors.dark)
        },
    ) {
        WebToAppTheme(lightOverride = colors.light, darkOverride = colors.dark, family = font) { dark ->
            CompositionLocalProvider(LocalActionContainer provides if (dark) colors.darkAction else colors.lightAction) {
                content(dark)
            }
        }
    }
}
