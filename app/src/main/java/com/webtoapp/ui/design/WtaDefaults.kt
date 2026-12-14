package com.webtoapp.ui.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import com.webtoapp.ui.theme.LocalIsDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object WtaDefaults {

    val floatingContainer: Color
        @Composable get() = with(MaterialTheme.colorScheme) {
            if (LocalIsDarkTheme.current) surfaceContainerHigh else surfaceBright
        }

    @Composable
    internal fun switchColors() = with(MaterialTheme.colorScheme) {
        SwitchDefaults.colors(
            checkedTrackColor = primaryContainer,
            checkedThumbColor = onPrimaryContainer,
            checkedBorderColor = onPrimaryContainer.copy(alpha = .45f),
            checkedIconColor = primaryContainer,
            uncheckedTrackColor = surfaceContainerHigh,
            uncheckedThumbColor = onSurfaceVariant,
            uncheckedBorderColor = outline
        )
    }


    @Composable
    fun outlinedTextFieldColors(): TextFieldColors {
        val colors = MaterialTheme.colorScheme
        return OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.outlineVariant,
            disabledBorderColor = colors.outline.copy(alpha = 0.15f),
            errorBorderColor = colors.error,

            cursorColor = colors.primary,
            errorCursorColor = colors.error,

            focusedLabelColor = colors.onSurface,
            unfocusedLabelColor = colors.onSurfaceVariant,
            disabledLabelColor = colors.onSurface.copy(alpha = WtaAlpha.Disabled),
            errorLabelColor = colors.error,

            focusedLeadingIconColor = colors.onSurface,
            unfocusedLeadingIconColor = colors.onSurfaceVariant,
            disabledLeadingIconColor = colors.onSurfaceVariant.copy(alpha = WtaAlpha.Disabled),

            focusedTrailingIconColor = colors.onSurface,
            unfocusedTrailingIconColor = colors.onSurfaceVariant,
            disabledTrailingIconColor = colors.onSurfaceVariant.copy(alpha = WtaAlpha.Disabled),

            focusedSupportingTextColor = colors.onSurfaceVariant,
            unfocusedSupportingTextColor = colors.onSurfaceVariant,
            errorSupportingTextColor = colors.error,

            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surfaceContainerLow,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent
        )
    }
}
