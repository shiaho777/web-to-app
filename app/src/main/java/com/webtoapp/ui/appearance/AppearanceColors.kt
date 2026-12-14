package com.webtoapp.ui.appearance

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.AppAccentPalettes
import com.webtoapp.ui.theme.AppThemes

internal enum class Tint { SOFT, STANDARD, RICH }

internal enum class Palette(val pale: Color, val deep: Color) {
    IVORY(Color(0xFFECEDE7), Color(0xFF484639)),
    BLUE(Color(0xFFE3ECFF), Color(0xFF12357F)),
    MINT(Color(0xFFDCF3E5), Color(0xFF19543E)),
    BLUSH(Color(0xFFFFE3EC), Color(0xFF802F50)),
    LAVENDER(Color(0xFFEBE5F6), Color(0xFF554071));

    val title: String get() = when (this) {
        IVORY -> Strings.paletteIvory
        BLUE -> Strings.colorLightBlue
        MINT -> Strings.paletteMint
        BLUSH -> Strings.paletteBlush
        LAVENDER -> Strings.paletteLavender
    }
}

internal fun Color.hex() = "#" + (toArgb() and 0xffffff).toString(16).padStart(6, '0').uppercase()

internal fun String.parseSeed(): Color? {
    val raw = trim().removePrefix("#")
    if (raw.length != 6 || !raw.all { it in "0123456789abcdefABCDEF" }) return null
    return Color(0xFF000000L or (raw.toLongOrNull(16) ?: return null))
}

internal data class AppearanceColors(val light: ColorScheme, val dark: ColorScheme)

internal fun Context.appearanceColors(key: String, tint: Tint): AppearanceColors {
    val legacy = AppAccent.entries.find { it.name == key }
    val preset = Palette.entries.find { it.name == key }
    val seed = key.parseSeed()
    val pair = when {
        preset != null -> preset.pale to preset.deep
        seed != null -> seed.tones()
        else -> Palette.IVORY.pale to Palette.IVORY.deep
    }
    fun scheme(dark: Boolean): ColorScheme {
        val base = if (dark) AppThemes.Default.darkColors else AppThemes.Default.lightColors
        if (legacy != null) {
            val original = if (legacy == AppAccent.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else AppAccentPalettes.scheme(legacy, dark).applyTo(base)
            if (tint == Tint.STANDARD) {
                return if (original.surface == original.background) original.copy(surface = original.surfaceContainerLow)
                else original
            }
            return original.withSurfaces(dark, tint, original.primaryContainer)
        }
        val accent = if (dark) pair.first else pair.second
        val container = if (dark) pair.second else pair.first
        return base.withSurfaces(dark, tint, container).copy(
            primary = accent, onPrimary = container,
            primaryContainer = container, onPrimaryContainer = accent,
            inversePrimary = container,
            tertiary = accent, onTertiary = container,
            tertiaryContainer = container, onTertiaryContainer = accent
        )
    }
    return AppearanceColors(scheme(false), scheme(true))
}

private fun ColorScheme.withSurfaces(dark: Boolean, tint: Tint, tone: Color): ColorScheme {
    val strength = when (tint) {
        Tint.SOFT -> if (dark) .14f else .38f
        Tint.STANDARD -> if (dark) .32f else .76f
        Tint.RICH -> if (dark) .52f else 1f
    }
    fun layer(gray: Int, weight: Float = 1f): Color {
        val base = Color(gray, gray, gray)
        val amount = strength * weight
        return Color(
            base.red + (tone.red - base.red) * amount,
            base.green + (tone.green - base.green) * amount,
            base.blue + (tone.blue - base.blue) * amount
        )
    }
    val bg = if (dark) layer(9) else layer(255)
    val card = if (dark) layer(24) else layer(255, .4f)
    val ink = if (dark) Color(0xFFF2F2F4) else Color(0xFF15161A)
    val muted = if (dark) Color(0xFFBDC0C7) else Color(0xFF51535C)
    val chip = if (dark) layer(47) else layer(230, .36f)
    return copy(
        background = bg, onBackground = ink,
        surface = card, onSurface = ink, onSurfaceVariant = muted,
        surfaceVariant = chip, surfaceTint = Color.Transparent,
        surfaceDim = if (dark) bg else layer(215, .44f),
        surfaceBright = if (dark) layer(52) else layer(255, .18f),
        surfaceContainerLowest = if (dark) layer(13) else layer(255, .16f),
        surfaceContainerLow = if (dark) layer(28) else layer(245, .32f),
        surfaceContainer = if (dark) layer(35) else layer(238, .36f),
        surfaceContainerHigh = chip,
        surfaceContainerHighest = if (dark) layer(55) else layer(218, .36f),
        secondary = muted, onSecondary = if (dark) Color(0xFF15161A) else Color.White,
        secondaryContainer = chip, onSecondaryContainer = ink,
        outlineVariant = lerp(card, ink, if (dark) .045f else .23f),
        outline = if (dark) Color(0xFF99999D) else Color(0xFF72737A)
    )
}

private fun Color.tones(): Pair<Color, Color> {
    Palette.entries.firstOrNull { it.pale == this }?.let { return it.pale to it.deep }
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    fun tone(target: Float, saturation: Float): Color {
        fun sample(value: Float) = if (value < .5f) Color.hsv(hsv[0], saturation, value * 2)
            else Color.hsv(hsv[0], saturation * (2 - 2 * value), 1f)
        var low = 0f
        var high = 1f
        repeat(12) {
            val mid = (low + high) / 2
            if (sample(mid).luminance() < target) low = mid else high = mid
        }
        return sample(high)
    }
    val light = luminance()
    val pale = if (light in 0.73f..0.86f) this else tone(.74f + hsv[2] * .1f, hsv[1].coerceAtMost(.32f))
    val deep = if (light in 0.035f..0.075f) this else tone(.036f + hsv[2] * .032f, (hsv[1] * 3.6f).coerceAtMost(.9f))
    return pale to deep
}
