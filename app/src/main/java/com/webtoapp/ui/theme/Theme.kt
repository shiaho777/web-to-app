package com.webtoapp.ui.theme
import androidx.compose.foundation.LocalOverscrollFactory
import ui.feice.mochi.anim.LocalMochiReduceMotion
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.effect.overscroll.MochiOverscrollFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.webtoapp.ui.appearance.SystemPaletteUpdates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaMotion
import com.webtoapp.ui.design.motionSchemeFor

val LocalAppTheme = staticCompositionLocalOf { AppThemes.Default }

data class AnimationSettings(
    val enabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val speed: Float = 1f
)

val LocalAnimationSettings = staticCompositionLocalOf { AnimationSettings() }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun expressiveShapes(scale: Float = 1f) = Shapes(
    extraSmall = RoundedCornerShape(4.dp * scale),
    small = RoundedCornerShape(8.dp * scale),
    medium = RoundedCornerShape(12.dp * scale),
    large = RoundedCornerShape(16.dp * scale),
    largeIncreased = RoundedCornerShape(20.dp * scale),
    extraLarge = RoundedCornerShape(28.dp * scale),
    extraLargeIncreased = RoundedCornerShape(32.dp * scale),
    extraExtraLarge = RoundedCornerShape(48.dp * scale)
)

val LocalIsDarkTheme = staticCompositionLocalOf { false }

val LocalShowDescriptions = compositionLocalOf { true }

@Composable
fun String?.ifDescriptionsShown(): String? =
    if (LocalShowDescriptions.current) this else null

@Composable
private fun wtaLayoutDirection(): LayoutDirection =
    if (Strings.lang == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr

@Composable
fun WebToAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    WebToAppTheme(darkTheme, dynamicColor) { _ ->
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WebToAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    lightOverride: ColorScheme? = null,
    darkOverride: ColorScheme? = null,
    family: FontFamily = FontFamily.Default,
    content: @Composable (isDarkTheme: Boolean) -> Unit
) {
    val context = LocalContext.current
    val themeManager = remember { ThemeManager.getInstance(context) }

    val themeType by themeManager.themeTypeFlow.collectAsStateWithLifecycle()
    val darkModeSetting by themeManager.darkModeFlow.collectAsStateWithLifecycle()
    val accent by themeManager.accentFlow.collectAsStateWithLifecycle()
    val enableAnimations by themeManager.enableAnimationsFlow.collectAsStateWithLifecycle()
    val enableHaptics by themeManager.enableHapticsFlow.collectAsStateWithLifecycle()
    val animationSpeed by themeManager.animationSpeedFlow.collectAsStateWithLifecycle()
    val fontSize by themeManager.fontSizeFlow.collectAsStateWithLifecycle()
    val cornerStyle by themeManager.cornerStyleFlow.collectAsStateWithLifecycle()
    val showDescriptions by themeManager.showDescriptionsFlow.collectAsStateWithLifecycle()
    val settingsLoaded by themeManager.settingsLoadedFlow.collectAsStateWithLifecycle()

    val useDarkTheme = darkModeSetting.isDark(darkTheme)

    val currentTheme = AppThemes.getTheme(themeType)

    val baseScheme = if (useDarkTheme) currentTheme.darkColors else currentTheme.lightColors

    val original = (if (useDarkTheme) darkOverride else lightOverride) ?: when {
        (dynamicColor || accent == AppAccent.DYNAMIC) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDarkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        else -> AppAccentPalettes.scheme(accent, useDarkTheme).applyTo(baseScheme)
    }

    val colorScheme = remember(original) { original.tonalSurfaces() }
    SideEffect { RuntimeSurface.colors = colorScheme }
    val animate = enableAnimations && animationSpeed != ThemeManager.AnimationSpeed.INSTANT
    val durationScale = if (animate) animationSpeed.multiplier else 0f
    val scheme = remember(durationScale) { motionSchemeFor(durationScale) }
    val animationSettings = AnimationSettings(enabled = animate, hapticsEnabled = enableHaptics, speed = durationScale)
    SideEffect { WtaMotion.applyScheme(durationScale, scheme) }

    val reduceMotion = !animate || mochiReduceMotion()
    val overscroll = remember { MochiOverscrollFactory() }
    val themeShapes = remember(cornerStyle) { expressiveShapes(cornerStyle.scale) }

    CompositionLocalProvider(
        LocalLayoutDirection provides wtaLayoutDirection(),
        LocalAppTheme provides currentTheme,
        LocalAnimationSettings provides animationSettings,
        LocalMochiReduceMotion provides reduceMotion,
        LocalOverscrollFactory provides if (reduceMotion) null else overscroll,
        LocalIsDarkTheme provides useDarkTheme,
        LocalShowDescriptions provides showDescriptions,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.30f)
        ),
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = remember(fontSize, family) { WtaTypography.withFontScale(fontSize.scale, family) },
            shapes = themeShapes,
            motionScheme = scheme
        ) {
            if (settingsLoaded) {
                content(useDarkTheme)
            } else {
                Surface(modifier = Modifier.fillMaxSize()) {}
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WebToAppThemeSimple(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= 31 && darkTheme -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        darkTheme -> darkColorScheme()
        else -> expressiveLightColorScheme()
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides wtaLayoutDirection(),
        LocalIsDarkTheme provides darkTheme,
        LocalAppTheme provides AppThemes.Default,
        LocalAnimationSettings provides AnimationSettings(),
    ) {
        MaterialExpressiveTheme(
            colorScheme = remember(colorScheme) { colorScheme.tonalSurfaces() },
            typography = WtaTypography,
            motionScheme = remember { motionSchemeFor(1f) },
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShellTheme(
    themeTypeName: String = "KIMI_NO_NAWA",
    darkModeSetting: String = "SYSTEM",
    runtimeColors: RuntimeColors? = null,
    content: @Composable () -> Unit
) {
    val systemDarkTheme = isSystemInDarkTheme()

    val themeType = try {
        AppThemeType.valueOf(themeTypeName)
    } catch (e: Exception) {
        AppThemeType.KIMI_NO_NAWA
    }

    val useDarkTheme = when (darkModeSetting) {
        "LIGHT" -> false
        "DARK" -> true
        else -> systemDarkTheme
    }

    val currentTheme = AppThemes.getTheme(themeType)

    val base = if (useDarkTheme) currentTheme.darkColors else currentTheme.lightColors
    val context = LocalContext.current
    val palette = if (runtimeColors?.dynamicTint != null) SystemPaletteUpdates.current else null
    val resolved = remember(runtimeColors, context, LocalConfiguration.current, palette) {
        runtimeColors?.forDevice(context)
    }
    val colorScheme = remember(base, resolved, useDarkTheme) { (resolved?.apply(base, useDarkTheme) ?: base).tonalSurfaces() }
    SideEffect { RuntimeSurface.colors = colorScheme }

    val animationSettings = AnimationSettings(
        enabled = true,
        hapticsEnabled = true
    )

    val themeShapes = remember { expressiveShapes() }

    CompositionLocalProvider(
        LocalRuntimeColors provides resolved,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = .30f)
        ),
        LocalLayoutDirection provides wtaLayoutDirection(),
        LocalAppTheme provides currentTheme,
        LocalAnimationSettings provides animationSettings,
        LocalMochiReduceMotion provides if (animationSettings.enabled) null else true,
        LocalIsDarkTheme provides useDarkTheme,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = WtaTypography,
            shapes = themeShapes,
            motionScheme = remember { motionSchemeFor(1f) },
            content = content
        )
    }
}
