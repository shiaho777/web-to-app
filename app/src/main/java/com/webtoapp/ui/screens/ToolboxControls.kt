package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.*

internal val ColorScheme.toolAccentSurface: Color
    get() = lerp(surfaceContainer, primary, .105f)

@Composable
internal fun ToolGlyph(icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    WtaIconPlate(modifier.size(WtaSize.IconPlate), containerColor = colors.toolAccentSurface) {
        Icon(icon, null, Modifier.size(WtaSize.Icon), tint = colors.primary)
    }
}

@Composable
internal fun ToolIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tonal: Boolean = false,
    colors: IconButtonColors = if (tonal) IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.toolAccentSurface,
        contentColor = MaterialTheme.colorScheme.primary
    ) else IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
) {
    HomeHint(contentDescription, enabled) {
        WtaIconButton(onClick, icon, contentDescription, modifier, enabled, tonal, colors)
    }
}

@Composable
internal fun ToolSecondary(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    expanded: Boolean? = null,
    size: WtaButtonSize = WtaButtonSize.Medium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
) {
    val colors = MaterialTheme.colorScheme
    WtaButton(
        onClick = onClick,
        modifier = modifier.wtaSettingAnchor(text),
        enabled = enabled,
        variant = WtaButtonVariant.Tonal,
        size = size,
        contentPadding = contentPadding,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colors.toolAccentSurface,
            contentColor = colors.primary
        )
    ) {
        if (leadingIcon != null) {
            val modifier = Modifier.size(18.dp)
            Icon(leadingIcon, null, if (expanded == null) modifier else modifier.disclosureRotation(expanded))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ToolReading(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLargeEmphasized,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val numberStyle = style.copy(fontFeatureSettings = "tnum")
    if (!progressMotionEnabled()) {
        Text(value, modifier, style = numberStyle, color = color)
        return
    }
    val scheme = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val from = initialState.toDoubleOrNull()
            val to = targetState.toDoubleOrNull()
            val direction = when {
                from == null || to == null -> 0
                to > from -> 1
                else -> -1
            }
            (fadeIn(scheme.fastEffectsSpec()) + slideInVertically(scheme.fastSpatialSpec()) { direction * it / 4 })
                .togetherWith(fadeOut(scheme.fastEffectsSpec()) + slideOutVertically(scheme.fastSpatialSpec()) { -direction * it / 4 })
        },
        label = "toolReading"
    ) { Text(it, style = numberStyle, color = color) }
}

@Composable
internal fun ToolStatus(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (error) colors.error else colors.primary
    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = lerp(colors.surfaceContainer, tint, .075f),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            Modifier.padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            Icon(icon, null, Modifier.size(WtaSize.Icon), tint = tint)
            Text(text, Modifier.weight(1f), color = if (error) tint else colors.onSurface,
                style = MaterialTheme.typography.bodyMedium)
            trailing()
        }
    }
}
