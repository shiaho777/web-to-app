package com.webtoapp.ui.theme

import android.annotation.SuppressLint
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.webtoapp.core.host.previewPreferences
import com.webtoapp.core.i18n.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal val Context.themeDataStore: DataStore<Preferences> by previewPreferences(name = "theme_settings")

@SuppressLint("StaticFieldLeak")
class ThemeManager(private val context: Context) {

    @Volatile
    private var cachedDarkMode: DarkModeSettings? = null

    val currentDarkMode: DarkModeSettings
        get() = cachedDarkMode ?: run {
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                darkModeFlow.value.also { cachedDarkMode = it }
            } else {
                readDarkModeBlocking().also { cachedDarkMode = it }
            }
        }

    private fun readDarkModeBlocking(): DarkModeSettings = try {
        kotlinx.coroutines.runBlocking {
            val prefs = context.themeDataStore.data.first()
            darkMode(prefs)
        }
    } catch (e: Exception) {
        darkModeFlow.value
    }

    companion object {
        private val KEY_DARK_MODE = stringPreferencesKey("dark_mode")
        internal val KEY_ACCENT = stringPreferencesKey("accent_color")
        private val KEY_ENABLE_ANIMATIONS = booleanPreferencesKey("enable_animations")
        private val KEY_ENABLE_HAPTICS = booleanPreferencesKey("enable_haptics")
        private val KEY_ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        private val KEY_FONT_SIZE = stringPreferencesKey("font_size")
        private val KEY_CORNER_STYLE = stringPreferencesKey("corner_style")
        private val KEY_SHOW_DESCRIPTIONS = booleanPreferencesKey("show_descriptions")
        private val KEY_SHOW_LIST_THUMBNAILS = booleanPreferencesKey("show_list_thumbnails")
        private val KEY_AUTO_HEALTH_CHECKS = booleanPreferencesKey("auto_health_checks")
        private val KEY_HOME_VIEW_MODE = stringPreferencesKey("home_view_mode")

        internal fun darkMode(prefs: Preferences): DarkModeSettings =
            DarkModeSettings.entries.find { it.name == prefs[KEY_DARK_MODE] } ?: DarkModeSettings.SYSTEM

        @Volatile
        private var instance: ThemeManager? = null

        fun getInstance(context: Context): ThemeManager {
            return instance ?: synchronized(this) {
                instance ?: ThemeManager(context.applicationContext).also { instance = it }
            }
        }
    }

    enum class DarkModeSettings {
        SYSTEM,
        LIGHT,
        DARK;

        fun isDark(systemDark: Boolean): Boolean = when (this) {
            SYSTEM -> systemDark
            LIGHT -> false
            DARK -> true
        }

        fun getDisplayName(): String = when (this) {
            SYSTEM -> Strings.followSystem
            LIGHT -> Strings.alwaysLight
            DARK -> Strings.alwaysDark
        }
    }

    enum class AnimationSpeed(val multiplier: Float) {
        SLOW(1.5f),
        NORMAL(1.0f),
        FAST(0.7f),
        INSTANT(0.3f);

        fun getDisplayName(): String = when (this) {
            SLOW -> Strings.speedSlow
            NORMAL -> Strings.speedNormal
            FAST -> Strings.speedFast
            INSTANT -> Strings.speedInstant
        }
    }

    enum class FontSize(val scale: Float) {
        SMALL(0.9f),
        STANDARD(1.0f),
        LARGE(1.15f),
        EXTRA_LARGE(1.3f);

        fun getDisplayName(): String = when (this) {
            SMALL -> Strings.fontSizeSmall
            STANDARD -> Strings.fontSizeStandard
            LARGE -> Strings.fontSizeLarge
            EXTRA_LARGE -> Strings.fontSizeXLarge
        }
    }

    enum class CornerStyle(val scale: Float) {
        SHARP(0.6f),
        STANDARD(1.0f),
        ROUNDED(1.5f);

        fun getDisplayName(): String = when (this) {
            SHARP -> Strings.cornerSharp
            STANDARD -> Strings.cornerStandard
            ROUNDED -> Strings.cornerRounded
        }
    }

    enum class HomeViewMode {
        LIST,
        GRID
    }

    val themeTypeFlow: StateFlow<AppThemeType> = MutableStateFlow(AppThemeType.KIMI_NO_NAWA)

    private val darkModeState = MutableStateFlow(DarkModeSettings.SYSTEM)
    val darkModeFlow = darkModeState.asStateFlow()
    private val accent = MutableStateFlow(AppAccent.DYNAMIC)
    val accentFlow = accent.asStateFlow()
    private val enableAnimations = MutableStateFlow(true)
    val enableAnimationsFlow = enableAnimations.asStateFlow()
    private val enableHaptics = MutableStateFlow(true)
    val enableHapticsFlow = enableHaptics.asStateFlow()
    private val showDescriptions = MutableStateFlow(true)
    val showDescriptionsFlow = showDescriptions.asStateFlow()
    private val homeViewMode = MutableStateFlow(HomeViewMode.LIST)
    val homeViewModeFlow = homeViewMode.asStateFlow()
    private val animationSpeed = MutableStateFlow(AnimationSpeed.NORMAL)
    val animationSpeedFlow = animationSpeed.asStateFlow()
    private val fontSize = MutableStateFlow(FontSize.STANDARD)
    val fontSizeFlow = fontSize.asStateFlow()
    private val cornerStyle = MutableStateFlow(CornerStyle.STANDARD)
    val cornerStyleFlow = cornerStyle.asStateFlow()
    private val settingsLoaded = MutableStateFlow(false)
    val settingsLoadedFlow = settingsLoaded.asStateFlow()

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            context.themeDataStore.data.collect { prefs ->
                darkModeState.value = darkMode(prefs)
                accent.value = AppAccent.entries.firstOrNull { it.name == prefs[KEY_ACCENT] } ?: AppAccent.DYNAMIC
                enableAnimations.value = prefs[KEY_ENABLE_ANIMATIONS] ?: true
                enableHaptics.value = prefs[KEY_ENABLE_HAPTICS] ?: true
                showDescriptions.value = prefs[KEY_SHOW_DESCRIPTIONS] ?: true
                homeViewMode.value = HomeViewMode.entries.firstOrNull { it.name == prefs[KEY_HOME_VIEW_MODE] } ?: HomeViewMode.LIST
                animationSpeed.value = AnimationSpeed.entries.firstOrNull { it.name == prefs[KEY_ANIMATION_SPEED] } ?: AnimationSpeed.NORMAL
                fontSize.value = FontSize.entries.firstOrNull { it.name == prefs[KEY_FONT_SIZE] } ?: FontSize.STANDARD
                cornerStyle.value = CornerStyle.entries.firstOrNull { it.name == prefs[KEY_CORNER_STYLE] } ?: CornerStyle.STANDARD
                settingsLoaded.value = true
            }
        }
    }

    val showListThumbnailsFlow: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_SHOW_LIST_THUMBNAILS] ?: true
    }

    val autoHealthChecksFlow: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_AUTO_HEALTH_CHECKS] ?: true
    }

    suspend fun setDarkMode(mode: DarkModeSettings) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = mode.name
        }
        cachedDarkMode = mode
    }

    suspend fun setAccent(accent: AppAccent) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_ACCENT] = accent.name
        }
    }

    suspend fun setFontSize(size: FontSize) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_FONT_SIZE] = size.name
        }
    }

    suspend fun setCornerStyle(style: CornerStyle) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_CORNER_STYLE] = style.name
        }
    }

    suspend fun setEnableAnimations(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_ENABLE_ANIMATIONS] = enabled
        }
    }

    suspend fun setEnableHaptics(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_ENABLE_HAPTICS] = enabled
        }
    }

    suspend fun setShowDescriptions(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_SHOW_DESCRIPTIONS] = enabled
        }
    }

    suspend fun setShowListThumbnails(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_SHOW_LIST_THUMBNAILS] = enabled
        }
    }

    suspend fun setAutoHealthChecks(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_AUTO_HEALTH_CHECKS] = enabled
        }
    }

    suspend fun setHomeViewMode(mode: HomeViewMode) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_HOME_VIEW_MODE] = mode.name
        }
    }

    suspend fun setAnimationSpeed(speed: AnimationSpeed) {
        context.themeDataStore.edit { prefs ->
            prefs[KEY_ANIMATION_SPEED] = speed.name
        }
    }
}
