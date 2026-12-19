package com.webtoapp.ui.appearance

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.AppAccent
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

    companion object {
        val Default = BLUE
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
    val preset = Palette.entries.find { it.name == key }
    val accent = AppAccent.entries.find { it.name == key }
    val wallpaper = if (accent == AppAccent.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
        dynamicLightColorScheme(this)
    } else null
    val tones = when {
        preset != null -> Tones(preset.pale, preset.deep)
        wallpaper != null -> wallpaper.primary.tones()
        accent != null -> accent.swatchPrimary.tones()
        else -> key.parseSeed()?.tones() ?: Tones(Palette.Default.pale, Palette.Default.deep)
    }
    val supporting = (wallpaper?.tertiary ?: accent?.swatchSecondary)?.tones() ?: tones

    fun scheme(dark: Boolean): ColorScheme {
        val base = if (dark) AppThemes.Default.darkColors else AppThemes.Default.lightColors
        val primary = if (dark) tones.pale else tones.deep
        val container = if (dark) tones.deep else tones.pale
        val tertiary = if (dark) supporting.pale else supporting.deep
        val tertiaryContainer = if (dark) supporting.deep else supporting.pale
        return base.withSurfaces(dark, tint, container).copy(
            primary = primary, onPrimary = container,
            primaryContainer = container, onPrimaryContainer = primary,
            inversePrimary = container,
            tertiary = tertiary, onTertiary = tertiaryContainer,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = tertiary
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
    fun layer(gray: Int, weight: Float = 1f) =
        tone.copy(alpha = strength * weight).compositeOver(Color(gray, gray, gray))

    val bg = if (dark) layer(9) else layer(255)
    val ink = if (dark) Color(0xFFF2F2F4) else Color(0xFF15161A)
    val muted = if (dark) Color(0xFFBDC0C7) else Color(0xFF51535C)
    return copy(
        background = bg, onBackground = ink,
        surface = if (dark) layer(24) else layer(255, .4f),
        onSurface = ink, onSurfaceVariant = muted,
        surfaceVariant = if (dark) layer(39) else layer(234, .44f),
        surfaceTint = Color.Transparent,
        surfaceDim = if (dark) bg else layer(222, .5f),
        surfaceBright = if (dark) layer(52) else layer(255, .24f),
        surfaceContainerLowest = if (dark) layer(13) else layer(255, .16f),
        surfaceContainerLow = if (dark) layer(18) else layer(241, .26f),
        surfaceContainer = if (dark) layer(32) else layer(230, .36f),
        surfaceContainerHigh = if (dark) layer(39) else layer(224, .36f),
        surfaceContainerHighest = if (dark) layer(49) else layer(217, .36f),
        secondary = muted, onSecondary = if (dark) Color(0xFF15161A) else Color.White,
        secondaryContainer = if (dark) layer(36) else layer(233, .44f),
        onSecondaryContainer = ink,
        outlineVariant = if (dark) layer(66) else layer(205, .36f),
        outline = if (dark) Color(0xFF85858C) else Color(0xFF767880)
    )
}

private const val MAX_PALE_SATURATION = .14f

private data class Tones(val pale: Color, val deep: Color)

private fun Color.tones(): Tones {
    Palette.entries.firstOrNull { it.pale == this }?.let { return Tones(it.pale, it.deep) }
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
    val pale = if (light in 0.73f..0.86f && hsv[1] <= MAX_PALE_SATURATION) this
        else tone(.74f + hsv[2] * .1f, hsv[1].coerceAtMost(MAX_PALE_SATURATION))
    val deep = if (light in 0.035f..0.075f) this else tone(.036f + hsv[2] * .032f, (hsv[1] * 3.6f).coerceAtMost(.9f))
    return Tones(pale, deep)
}
