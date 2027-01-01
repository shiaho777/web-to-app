package com.webtoapp.core.startup

import android.app.Application
import androidx.compose.ui.text.font.FontFamily
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.HostLanguage
import com.webtoapp.core.i18n.LanguageManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.appearance.Palette
import com.webtoapp.ui.appearance.UiFont
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.theme.themeDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
@LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
class StartupSettingsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun restoredThemePublishesAllValuesBeforeReady() = runBlocking {
        val first = ThemeManager(context)
        try {
            first.setDarkMode(ThemeManager.DarkModeSettings.DARK)
            first.setEnableAnimations(false)
            first.setEnableHaptics(false)
            first.setShowDescriptions(false)
            first.setHomeViewMode(ThemeManager.HomeViewMode.GRID)
            first.setFontSize(ThemeManager.FontSize.LARGE)
            first.setCornerStyle(ThemeManager.CornerStyle.SHARP)
            first.setAnimationSpeed(ThemeManager.AnimationSpeed.FAST)
            val restored = ThemeManager(context)
            withTimeout(5000) { restored.settingsLoadedFlow.first { it } }
            assertThat(restored.darkModeFlow.value).isEqualTo(ThemeManager.DarkModeSettings.DARK)
            assertThat(restored.enableAnimationsFlow.value).isFalse()
            assertThat(restored.enableHapticsFlow.value).isFalse()
            assertThat(restored.showDescriptionsFlow.value).isFalse()
            assertThat(restored.homeViewModeFlow.value).isEqualTo(ThemeManager.HomeViewMode.GRID)
            assertThat(restored.fontSizeFlow.value).isEqualTo(ThemeManager.FontSize.LARGE)
            assertThat(restored.cornerStyleFlow.value).isEqualTo(ThemeManager.CornerStyle.SHARP)
            assertThat(restored.animationSpeedFlow.value).isEqualTo(ThemeManager.AnimationSpeed.FAST)
            first.setEnableAnimations(true)
            assertThat(withTimeout(5000) { restored.enableAnimationsFlow.first { it } }).isTrue()
        } finally {
            context.themeDataStore.edit { it.clear() }
        }
    }

    @Test
    fun restoredAppearancePairsTheSavedColorWithTheCorrectFont() = runBlocking {
        val store = AppearanceStore(context)
        try {
            store.chooseColor(Palette.IVORY.name)
            store.setFont(UiFont.SYSTEM)
            val (appearance, family) = withTimeout(5000) { store.resolved.first() }
            assertThat(appearance.key).isEqualTo(Palette.IVORY.name)
            assertThat(family).isEqualTo(FontFamily.Default)
        } finally {
            context.themeDataStore.edit { it.clear() }
        }
    }

    @Test
    fun languageReadStartedBeforeInjectionIsAppliedBeforeOpeningAnActivity() = runBlocking {
        val manager = LanguageManager.getInstance(context)
        val old = Strings.currentLanguage.value
        try {
            manager.setLanguage(AppLanguage.ARABIC)
            val pending = async(Dispatchers.IO) { HostLanguage.load(context) }
            HostLanguage.applyBlocking(context, pending)
            assertThat(Strings.currentLanguage.value).isEqualTo(AppLanguage.ARABIC)
        } finally {
            HostLanguage.apply(context, old)
        }
    }

    @Test
    fun runtimeSettingsRemainIndependentAfterRestoring() = runBlocking {
        val prefs = HostRuntimePrefs.getInstance(context)
        val enabled = prefs.setMcpEnabled(true)
        prefs.setAdvancedFeaturesEnabled(true)
        withTimeout(5000) {
            prefs.mcpFlow.first { it == enabled }
            prefs.advancedFeaturesFlow.first { it }
        }
        assertThat(prefs.currentMcpBlocking()).isEqualTo(enabled)
        prefs.setMcpEnabled(false)
        withTimeout(5000) { prefs.mcpFlow.first { !it.enabled } }
        assertThat(prefs.advancedFeaturesFlow.value).isTrue()
    }
}
