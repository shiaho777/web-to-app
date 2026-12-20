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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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

    val themeTypeFlow: StateFlow<AppThemeType> = kotlinx.coroutines.flow.MutableStateFlow(AppThemeType.KIMI_NO_NAWA)

    val darkModeFlow: StateFlow<DarkModeSettings> = context.themeDataStore.data.map { prefs ->
        darkMode(prefs)
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = DarkModeSettings.SYSTEM
    )

    val accentFlow: StateFlow<AppAccent> = context.themeDataStore.data.map { prefs ->
        val accentName = prefs[KEY_ACCENT] ?: AppAccent.DYNAMIC.name
        try {
            AppAccent.valueOf(accentName)
        } catch (e: Exception) {
            AppAccent.DYNAMIC
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppAccent.DYNAMIC
    )

    val enableAnimationsFlow: StateFlow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_ENABLE_ANIMATIONS] ?: true
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    val enableHapticsFlow: StateFlow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_ENABLE_HAPTICS] ?: true
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    val showDescriptionsFlow: StateFlow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_SHOW_DESCRIPTIONS] ?: true
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    val showListThumbnailsFlow: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_SHOW_LIST_THUMBNAILS] ?: true
    }

    val autoHealthChecksFlow: Flow<Boolean> = context.themeDataStore.data.map { prefs ->
        prefs[KEY_AUTO_HEALTH_CHECKS] ?: true
    }

    val homeViewModeFlow: StateFlow<HomeViewMode> = context.themeDataStore.data.map { prefs ->
        val name = prefs[KEY_HOME_VIEW_MODE] ?: HomeViewMode.LIST.name
        try {
            HomeViewMode.valueOf(name)
        } catch (e: Exception) {
            HomeViewMode.LIST
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = HomeViewMode.LIST
    )

    val settingsLoadedFlow: StateFlow<Boolean> = context.themeDataStore.data
        .map { true }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val animationSpeedFlow: StateFlow<AnimationSpeed> = context.themeDataStore.data.map { prefs ->
        val speedName = prefs[KEY_ANIMATION_SPEED] ?: AnimationSpeed.NORMAL.name
        try {
            AnimationSpeed.valueOf(speedName)
        } catch (e: Exception) {
            AnimationSpeed.NORMAL
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AnimationSpeed.NORMAL
    )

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

    val fontSizeFlow: StateFlow<FontSize> = context.themeDataStore.data.map { prefs ->
        val name = prefs[KEY_FONT_SIZE] ?: FontSize.STANDARD.name
        try {
            FontSize.valueOf(name)
        } catch (e: Exception) {
            FontSize.STANDARD
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = FontSize.STANDARD
    )

    val cornerStyleFlow: StateFlow<CornerStyle> = context.themeDataStore.data.map { prefs ->
        val name = prefs[KEY_CORNER_STYLE] ?: CornerStyle.STANDARD.name
        try {
            CornerStyle.valueOf(name)
        } catch (e: Exception) {
            CornerStyle.STANDARD
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = CornerStyle.STANDARD
    )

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
