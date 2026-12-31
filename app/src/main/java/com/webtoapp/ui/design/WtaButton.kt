package com.webtoapp.ui.design

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

internal val LocalActionContainer = compositionLocalOf { Color.Unspecified }

internal fun ColorScheme.primaryActionColors(container: Color, keepVisibleWhenDisabled: Boolean = false) = ButtonColors(
    containerColor = container,
    contentColor = onPrimaryContainer,
    disabledContainerColor = if (keepVisibleWhenDisabled) container else onSurface.copy(alpha = .12f),
    disabledContentColor = if (keepVisibleWhenDisabled) onPrimaryContainer else onSurface.copy(alpha = .38f)
)

private fun buttonPadding(size: WtaButtonSize) = when (size) {
    WtaButtonSize.Small -> PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    WtaButtonSize.Medium -> PaddingValues(horizontal = 24.dp, vertical = 10.dp)
    WtaButtonSize.Large -> PaddingValues(horizontal = 24.dp, vertical = 14.dp)
}

@Composable
fun WtaButton(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    variant: WtaButtonVariant = WtaButtonVariant.Primary,
    size: WtaButtonSize = WtaButtonSize.Medium,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    contentPadding: PaddingValues = buttonPadding(size),
    shape: Shape? = null
) {
    WtaButton(
        onClick = onClick,
        modifier = modifier.wtaSettingAnchor(text),
        variant = variant,
        size = size,
        enabled = enabled,
        contentPadding = contentPadding,
        shape = shape
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(WtaSize.IconSmall))
            Spacer(modifier = Modifier.width(WtaSpacing.Small))
        }
        Text(text = text)
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(WtaSpacing.Small))
            Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(WtaSize.IconSmall))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WtaButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: WtaButtonVariant = WtaButtonVariant.Primary,
    size: WtaButtonSize = WtaButtonSize.Medium,
    enabled: Boolean = true,
    contentPadding: PaddingValues = if (size == WtaButtonSize.Medium) {
        PaddingValues(horizontal = 20.dp, vertical = 10.dp)
    } else buttonPadding(size),
    shape: Shape? = null,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit
) {
    val hapticClick = rememberHapticClick(onClick)
    val heightMin = when (size) {
        WtaButtonSize.Small -> WtaSize.ButtonHeightSmall
        WtaButtonSize.Medium -> WtaSize.ButtonHeightMedium
        WtaButtonSize.Large -> WtaSize.ButtonHeightLarge
    }
    val source = remember { MutableInteractionSource() }
    val btnModifier = modifier.heightIn(min = heightMin)
    val palette = MaterialTheme.colorScheme
    val project = LocalProjectControls.current || LocalTonalControls.current
    val resolvedShape = shape
    val buttonShapes = if (resolvedShape == null) ButtonDefaults.shapes() else ButtonDefaults.shapes(
        shape = resolvedShape,
        pressedShape = MaterialTheme.shapes.extraSmall
    )

    when (variant) {
        WtaButtonVariant.Primary, WtaButtonVariant.Destructive -> Button(
            onClick = hapticClick,
            shapes = buttonShapes,
            interactionSource = source,
            modifier = btnModifier,
            enabled = enabled,
            contentPadding = contentPadding,
            colors = colors ?: if (variant == WtaButtonVariant.Destructive) {
                ButtonDefaults.buttonColors(containerColor = palette.error, contentColor = palette.onError)
            } else if (project) {
                ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)
            } else palette.primaryActionColors(WtaDefaults.primaryActionContainer),
            content = content
        )
        WtaButtonVariant.Tonal -> FilledTonalButton(
            onClick = hapticClick,
            shapes = buttonShapes,
            interactionSource = source,
            modifier = btnModifier,
            enabled = enabled,
            contentPadding = contentPadding,
            colors = colors ?: if (project) ButtonDefaults.filledTonalButtonColors(
                containerColor = palette.primaryContainer,
                contentColor = palette.onPrimaryContainer
            ) else ButtonDefaults.filledTonalButtonColors(),
            content = content
        )
        WtaButtonVariant.Outlined -> OutlinedButton(
            onClick = hapticClick,
            shapes = buttonShapes,
            interactionSource = source,
            modifier = btnModifier,
            enabled = enabled,
            contentPadding = contentPadding,
            border = if (project) null else ButtonDefaults.outlinedButtonBorder(enabled),
            colors = colors ?: if (project) ButtonDefaults.outlinedButtonColors(
                containerColor = palette.surfaceContainerHigh, contentColor = palette.primary
            ) else ButtonDefaults.outlinedButtonColors(),
            content = content
        )
        WtaButtonVariant.Text -> TextButton(
            onClick = hapticClick,
            shapes = buttonShapes,
            interactionSource = source,
            modifier = btnModifier,
            enabled = enabled,
            contentPadding = contentPadding,
            colors = colors ?: ButtonDefaults.textButtonColors(),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WtaIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tonal: Boolean = false,
    colors: IconButtonColors = if (tonal) IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    )
    else IconButtonDefaults.iconButtonColors()
) {
    val hapticClick = rememberHapticClick(onClick)
    val source = remember { MutableInteractionSource() }
    IconButton(
        onClick = hapticClick,
        interactionSource = source,
        modifier = modifier,
        enabled = enabled,
        shapes = IconButtonDefaults.shapes(),
        colors = colors
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(WtaSize.Icon))
    }
}
