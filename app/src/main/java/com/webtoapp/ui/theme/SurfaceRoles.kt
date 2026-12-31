package com.webtoapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal fun ColorScheme.tonalSurfaces(): ColorScheme {
    val night = surface.luminance() < onSurface.luminance()
    val neutral = lerp(background, surfaceContainer, .26f)
    val canvas = lerp(neutral, primary, if (night) .022f else .016f)
    val panel = lerp(lerp(canvas, surfaceContainer, .68f), primary, .026f)
    return copy(
        background = canvas,
        surface = panel,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = lerp(canvas, panel, .32f),
        surfaceContainer = panel,
        surfaceContainerHigh = lerp(panel, primary, .055f),
        surfaceContainerHighest = lerp(panel, primary, .10f),
        surfaceVariant = lerp(panel, primary, .09f),
        outline = lerp(onSurface, panel, .48f),
        outlineVariant = lerp(panel, onSurface, .16f)
    )
}

internal val ColorScheme.toolbarSurface: Color
    get() = lerp(surfaceContainer, primary, if (surface.luminance() < onSurface.luminance()) .048f else .042f)

internal val ColorScheme.raisedSurface: Color
    get() = lerp(surfaceContainer, primary, if (surface.luminance() < onSurface.luminance()) .082f else .035f)
