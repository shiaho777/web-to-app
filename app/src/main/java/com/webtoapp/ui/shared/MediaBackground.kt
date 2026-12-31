package com.webtoapp.ui.shared

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

internal const val THEME_MEDIA_BACKGROUND = "THEME"

@Composable
internal fun mediaBackground(value: String): Color {
    val surface = MaterialTheme.colorScheme.surface
    return remember(value, surface) {
        if (value == THEME_MEDIA_BACKGROUND || value.isBlank()) surface
        else try {
            Color(android.graphics.Color.parseColor(value))
        } catch (_: IllegalArgumentException) {
            surface
        }
    }
}
