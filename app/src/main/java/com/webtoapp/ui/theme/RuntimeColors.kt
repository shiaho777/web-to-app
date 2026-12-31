package com.webtoapp.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.compositionLocalOf
import com.webtoapp.ui.appearance.SystemPaletteUpdates
import com.webtoapp.ui.appearance.SystemPalette
import com.webtoapp.ui.appearance.Tint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.gson.annotations.SerializedName

data class RuntimeColors(
    @SerializedName("light") val light: Map<String, Int>,
    @SerializedName("dark") val dark: Map<String, Int>,
    @SerializedName("dynamicTint") val dynamicTint: String? = null
) {
    fun forDevice(context: Context): RuntimeColors {
        val strength = dynamicTint ?: return this
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return this
        val palette = SystemPaletteUpdates.current ?: SystemPalette.read(context)
        return palette.tinted(Tint.entries.firstOrNull { it.name == strength } ?: Tint.STANDARD)
    }

    fun resolve(accent: com.webtoapp.data.model.ControlAccentConfig): com.webtoapp.data.model.ControlAccentConfig {
        val day = light["primary"] ?: return accent
        val night = dark["primary"] ?: return accent
        return accent.themed(day, night)
    }

    fun apply(base: ColorScheme, night: Boolean): ColorScheme {
        val roles = if (night) dark else light
        fun color(name: String, original: Color) = roles[name]?.let { Color(it) } ?: original
        return base.copy(
            inverseSurface = color("inverseSurface", base.inverseSurface),
            inverseOnSurface = color("inverseOnSurface", base.inverseOnSurface),
            error = color("error", base.error),
            onError = color("onError", base.onError),
            errorContainer = color("errorContainer", base.errorContainer),
            onErrorContainer = color("onErrorContainer", base.onErrorContainer),
            scrim = color("scrim", base.scrim),
            primaryFixed = color("primaryFixed", base.primaryFixed),
            primaryFixedDim = color("primaryFixedDim", base.primaryFixedDim),
            onPrimaryFixed = color("onPrimaryFixed", base.onPrimaryFixed),
            onPrimaryFixedVariant = color("onPrimaryFixedVariant", base.onPrimaryFixedVariant),
            secondaryFixed = color("secondaryFixed", base.secondaryFixed),
            secondaryFixedDim = color("secondaryFixedDim", base.secondaryFixedDim),
            onSecondaryFixed = color("onSecondaryFixed", base.onSecondaryFixed),
            onSecondaryFixedVariant = color("onSecondaryFixedVariant", base.onSecondaryFixedVariant),
            tertiaryFixed = color("tertiaryFixed", base.tertiaryFixed),
            tertiaryFixedDim = color("tertiaryFixedDim", base.tertiaryFixedDim),
            onTertiaryFixed = color("onTertiaryFixed", base.onTertiaryFixed),
            onTertiaryFixedVariant = color("onTertiaryFixedVariant", base.onTertiaryFixedVariant),
            primary = color("primary", base.primary),
            onPrimary = color("onPrimary", base.onPrimary),
            primaryContainer = color("primaryContainer", base.primaryContainer),
            onPrimaryContainer = color("onPrimaryContainer", base.onPrimaryContainer),
            secondary = color("secondary", base.secondary),
            onSecondary = color("onSecondary", base.onSecondary),
            secondaryContainer = color("secondaryContainer", base.secondaryContainer),
            onSecondaryContainer = color("onSecondaryContainer", base.onSecondaryContainer),
            tertiary = color("tertiary", base.tertiary),
            onTertiary = color("onTertiary", base.onTertiary),
            tertiaryContainer = color("tertiaryContainer", base.tertiaryContainer),
            onTertiaryContainer = color("onTertiaryContainer", base.onTertiaryContainer),
            background = color("background", base.background),
            onBackground = color("onBackground", base.onBackground),
            surface = color("surface", base.surface),
            onSurface = color("onSurface", base.onSurface),
            surfaceVariant = color("surfaceVariant", base.surfaceVariant),
            onSurfaceVariant = color("onSurfaceVariant", base.onSurfaceVariant),
            surfaceContainerLowest = color("surfaceContainerLowest", base.surfaceContainerLowest),
            surfaceContainerLow = color("surfaceContainerLow", base.surfaceContainerLow),
            surfaceContainer = color("surfaceContainer", base.surfaceContainer),
            surfaceContainerHigh = color("surfaceContainerHigh", base.surfaceContainerHigh),
            surfaceContainerHighest = color("surfaceContainerHighest", base.surfaceContainerHighest),
            surfaceDim = color("surfaceDim", base.surfaceDim),
            surfaceBright = color("surfaceBright", base.surfaceBright),
            surfaceTint = color("surfaceTint", base.surfaceTint),
            inversePrimary = color("inversePrimary", base.inversePrimary),
            outline = color("outline", base.outline),
            outlineVariant = color("outlineVariant", base.outlineVariant)
        )
    }

    companion object {
        fun capture(light: ColorScheme, dark: ColorScheme, dynamicTint: String? = null) =
            RuntimeColors(roles(light), roles(dark), dynamicTint)

        private fun roles(colors: ColorScheme) = linkedMapOf(
            "inverseSurface" to colors.inverseSurface.toArgb(),
            "inverseOnSurface" to colors.inverseOnSurface.toArgb(),
            "error" to colors.error.toArgb(),
            "onError" to colors.onError.toArgb(),
            "errorContainer" to colors.errorContainer.toArgb(),
            "onErrorContainer" to colors.onErrorContainer.toArgb(),
            "scrim" to colors.scrim.toArgb(),
            "primaryFixed" to colors.primaryFixed.toArgb(),
            "primaryFixedDim" to colors.primaryFixedDim.toArgb(),
            "onPrimaryFixed" to colors.onPrimaryFixed.toArgb(),
            "onPrimaryFixedVariant" to colors.onPrimaryFixedVariant.toArgb(),
            "secondaryFixed" to colors.secondaryFixed.toArgb(),
            "secondaryFixedDim" to colors.secondaryFixedDim.toArgb(),
            "onSecondaryFixed" to colors.onSecondaryFixed.toArgb(),
            "onSecondaryFixedVariant" to colors.onSecondaryFixedVariant.toArgb(),
            "tertiaryFixed" to colors.tertiaryFixed.toArgb(),
            "tertiaryFixedDim" to colors.tertiaryFixedDim.toArgb(),
            "onTertiaryFixed" to colors.onTertiaryFixed.toArgb(),
            "onTertiaryFixedVariant" to colors.onTertiaryFixedVariant.toArgb(),
            "primary" to colors.primary.toArgb(),
            "onPrimary" to colors.onPrimary.toArgb(),
            "primaryContainer" to colors.primaryContainer.toArgb(),
            "onPrimaryContainer" to colors.onPrimaryContainer.toArgb(),
            "secondary" to colors.secondary.toArgb(),
            "onSecondary" to colors.onSecondary.toArgb(),
            "secondaryContainer" to colors.secondaryContainer.toArgb(),
            "onSecondaryContainer" to colors.onSecondaryContainer.toArgb(),
            "tertiary" to colors.tertiary.toArgb(),
            "onTertiary" to colors.onTertiary.toArgb(),
            "tertiaryContainer" to colors.tertiaryContainer.toArgb(),
            "onTertiaryContainer" to colors.onTertiaryContainer.toArgb(),
            "background" to colors.background.toArgb(),
            "onBackground" to colors.onBackground.toArgb(),
            "surface" to colors.surface.toArgb(),
            "onSurface" to colors.onSurface.toArgb(),
            "surfaceVariant" to colors.surfaceVariant.toArgb(),
            "onSurfaceVariant" to colors.onSurfaceVariant.toArgb(),
            "surfaceContainerLowest" to colors.surfaceContainerLowest.toArgb(),
            "surfaceContainerLow" to colors.surfaceContainerLow.toArgb(),
            "surfaceContainer" to colors.surfaceContainer.toArgb(),
            "surfaceContainerHigh" to colors.surfaceContainerHigh.toArgb(),
            "surfaceContainerHighest" to colors.surfaceContainerHighest.toArgb(),
            "surfaceDim" to colors.surfaceDim.toArgb(),
            "surfaceBright" to colors.surfaceBright.toArgb(),
            "surfaceTint" to colors.surfaceTint.toArgb(),
            "inversePrimary" to colors.inversePrimary.toArgb(),
            "outline" to colors.outline.toArgb(),
            "outlineVariant" to colors.outlineVariant.toArgb()
        )
    }
}

internal val LocalRuntimeColors = compositionLocalOf<RuntimeColors?> { null }

internal object RuntimeSurface {
    @Volatile
    var colors: ColorScheme = AppThemes.Default.lightColors
}
