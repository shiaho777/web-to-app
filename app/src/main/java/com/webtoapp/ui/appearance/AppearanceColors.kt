package com.webtoapp.ui.appearance

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.AppThemes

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
        val Fallback = BLUE
    }
}

internal val supportsSystemColors: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

internal fun resolvePaletteKey(saved: String?): String = when {
    saved == null || saved == AppAccent.DYNAMIC.name ->
        if (supportsSystemColors) AppAccent.DYNAMIC.name else Palette.Fallback.name
    Palette.entries.any { it.name == saved } || AppAccent.entries.any { it.name == saved } || saved.parseSeed() != null -> saved
    else -> Palette.Fallback.name
}

internal fun Color.hex() = "#" + (toArgb() and 0xffffff).toString(16).padStart(6, '0').uppercase()

internal fun String.parseSeed(): Color? {
    val raw = trim().removePrefix("#")
    if (raw.length != 6 || !raw.all { it in "0123456789abcdefABCDEF" }) return null
    return Color(0xFF000000L or (raw.toLongOrNull(16) ?: return null))
}

internal data class AppearanceColors(
    val light: ColorScheme,
    val dark: ColorScheme,
    val lightAction: Color,
    val darkAction: Color
)

internal fun Context.appearanceColors(key: String, tint: Tint): AppearanceColors {
    val resolved = resolvePaletteKey(key)
    val preset = Palette.entries.find { it.name == resolved }
    val accent = AppAccent.entries.find { it.name == resolved }
    if (accent == AppAccent.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return (SystemPaletteUpdates.current ?: SystemPalette.read(this)).balanced(tint)
    }
    val tones = when {
        preset != null -> Tones(preset.pale, preset.deep)
        accent != null -> accent.swatchPrimary.tones()
        else -> requireNotNull(resolved.parseSeed()).tones()
    }
    return balancedColors(tones, accent?.swatchSecondary?.tones() ?: tones, tint)
}

internal fun SystemPalette.balanced(tint: Tint): AppearanceColors {
    val palette = tinted(tint)
    val light = palette.apply(AppThemes.Default.lightColors, false)
    val dark = palette.apply(AppThemes.Default.darkColors, true)
    return AppearanceColors(light, dark, light.primaryContainer, dark.primaryContainer)
}

private fun balancedColors(tones: Tones, supporting: Tones, tint: Tint): AppearanceColors {
    val blue = tones == Tones(Palette.BLUE.pale, Palette.BLUE.deep)
    val lightSelection = if (blue) Color(0xFFD3E3FF) else tones.deep.over(tones.pale, .045f)
    val darkSelection = if (blue) Color(0xFF21447F) else tones.pale.over(tones.deep, .06f)
    val lightAction = if (blue) Color(0xFFC4DAFF) else tones.deep.over(tones.pale, .11f)
    val darkAction = if (blue) Color(0xFF245197) else tones.pale.over(tones.deep, .12f)

    fun scheme(dark: Boolean): ColorScheme {
        val base = if (dark) AppThemes.Default.darkColors else AppThemes.Default.lightColors
        val primary = if (dark) tones.pale else tones.deep
        val container = if (dark) darkSelection else lightSelection
        val tertiary = if (dark) supporting.pale else supporting.deep
        val tertiaryContainer = if (dark) supporting.deep else supporting.pale
        val card = when {
            dark -> Color(0xFF292B2F)
            blue -> Color(0xFFF0F4FA)
            else -> tones.pale.over(Color(0xFFF8F8F8), .36f)
        }
        return base.withSurfaces(dark, tint, card, container).copy(
            primary = primary, onPrimary = if (dark) tones.deep else tones.pale,
            primaryContainer = container, onPrimaryContainer = primary,
            inversePrimary = if (dark) tones.deep else tones.pale,
            primaryFixed = tones.pale,
            primaryFixedDim = tones.deep.over(tones.pale, .15f),
            onPrimaryFixed = tones.deep,
            onPrimaryFixedVariant = tones.deep,
            secondary = primary.over(base.onSurfaceVariant, .72f),
            onSecondary = if (dark) tones.deep else tones.pale,
            secondaryContainer = if (dark) tones.pale.over(tones.deep, .11f) else lightSelection,
            onSecondaryContainer = if (dark) tones.pale else tones.deep,
            secondaryFixed = lightSelection,
            secondaryFixedDim = lightAction,
            onSecondaryFixed = tones.deep,
            onSecondaryFixedVariant = tones.deep,
            tertiaryFixed = supporting.pale,
            tertiaryFixedDim = supporting.deep.over(supporting.pale, .15f),
            onTertiaryFixed = supporting.deep,
            onTertiaryFixedVariant = supporting.deep,
            tertiary = tertiary, onTertiary = tertiaryContainer,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = tertiary
        )
    }
    return AppearanceColors(scheme(false), scheme(true), lightAction, darkAction)
}

private fun Color.over(base: Color, opacity: Float) = copy(alpha = opacity).compositeOver(base)

private fun ColorScheme.withSurfaces(dark: Boolean, tint: Tint, card: Color, tone: Color): ColorScheme {
    val bg = if (dark) Color(0xFF191919) else Color.White
    val ink = if (dark) Color(0xFFF2F2F4) else Color(0xFF15161A)
    val muted = if (dark) Color(0xFFCCD0D9) else Color(0xFF444955)
    fun layer(color: Color) = when (tint) {
        Tint.SOFT -> bg.over(color, .30f)
        Tint.STANDARD -> color
        Tint.RICH -> tone.over(color, .18f)
    }
    val panel = layer(card)
    val inset = layer(if (dark) Color(0xFF25272A) else Color(0xFFF6F8FC))
    val high = layer(if (dark) Color(0xFF32353B) else Color(0xFFE8EDF4))
    val highest = layer(if (dark) Color(0xFF3C4047) else Color(0xFFDDE4EE))
    return copy(
        background = bg, onBackground = ink,
        surface = panel, onSurface = ink, onSurfaceVariant = muted,
        surfaceVariant = high, surfaceTint = Color.Transparent,
        surfaceDim = if (dark) bg else highest,
        surfaceBright = if (dark) highest else bg,
        surfaceContainerLowest = bg,
        surfaceContainerLow = inset,
        surfaceContainer = panel,
        surfaceContainerHigh = high,
        surfaceContainerHighest = highest,
        outlineVariant = if (dark) Color(0xFF66738B) else Color(0xFF97A5BA),
        outline = if (dark) Color(0xFF929BAA) else Color(0xFF727D90)
    )
}

private val paleRange = 0.73f..0.86f
private val deepRange = 0.035f..0.075f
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
    val pale = if (light in paleRange && hsv[1] <= MAX_PALE_SATURATION) this
        else tone(.74f + hsv[2] * .1f, hsv[1].coerceAtMost(MAX_PALE_SATURATION))
    val deep = if (light in deepRange) this else tone(.036f + hsv[2] * .032f, (hsv[1] * 3.6f).coerceAtMost(.9f))
    return Tones(pale, deep)
}
