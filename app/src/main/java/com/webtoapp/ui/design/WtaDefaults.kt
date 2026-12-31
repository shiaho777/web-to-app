package com.webtoapp.ui.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import com.webtoapp.ui.theme.LocalIsDarkTheme
import com.webtoapp.ui.theme.raisedSurface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse

internal val LocalTonalControls = staticCompositionLocalOf { true }
internal val LocalProjectControls = staticCompositionLocalOf { false }

internal val ColorScheme.optionSurface: Color
    get() = androidx.compose.ui.graphics.lerp(surface, primary, .10f)

object WtaDefaults {

    val primaryActionContainer: Color
        @Composable get() = LocalActionContainer.current.takeOrElse { MaterialTheme.colorScheme.primaryContainer }

    val floatingContainer: Color
        @Composable get() = with(MaterialTheme.colorScheme) {
            if (LocalTonalControls.current) raisedSurface else if (LocalIsDarkTheme.current) surfaceContainerHigh else surfaceBright
        }

    @Composable
    internal fun switchColors() = with(MaterialTheme.colorScheme) {
        if (!LocalTonalControls.current) SwitchDefaults.colors()
        else SwitchDefaults.colors(
            uncheckedTrackColor = androidx.compose.ui.graphics.lerp(surfaceContainer, onSurface, .20f),
            uncheckedThumbColor = onSurfaceVariant,
            uncheckedBorderColor = Color.Transparent,
            disabledUncheckedBorderColor = Color.Transparent
        )
    }
}
