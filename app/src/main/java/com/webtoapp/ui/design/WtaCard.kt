package com.webtoapp.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.theme.LocalIsDarkTheme

internal val LocalTonalCards = staticCompositionLocalOf { false }

enum class WtaCardTone {

    Surface,

    Elevated,

    Highlighted,

    Critical
}

@Composable
fun WtaCard(
    modifier: Modifier = Modifier,
    tone: WtaCardTone = WtaCardTone.Surface,
    contentPadding: PaddingValues = PaddingValues(WtaSpacing.Large),
    shape: Shape = MaterialTheme.shapes.large,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val spec = resolveTone(tone)
    val colors = CardDefaults.cardColors(
        containerColor = spec.container,
        contentColor = spec.content
    )
    val elevation = CardDefaults.cardElevation(defaultElevation = spec.elevation)
    Card(
        modifier = modifier,
        shape = shape,
        colors = colors,
        border = border ?: spec.border,
        elevation = elevation
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun WtaCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: WtaCardTone = WtaCardTone.Surface,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(WtaSpacing.Large),
    shape: Shape = MaterialTheme.shapes.large,
    border: BorderStroke? = null,
    pressScale: Float? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val spec = resolveTone(tone)
    val hapticClick = rememberHapticClick(onClick)
    val colors = CardDefaults.cardColors(
        containerColor = spec.container,
        contentColor = spec.content
    )
    val elevation = CardDefaults.cardElevation(
        defaultElevation = spec.elevation,
        pressedElevation = spec.elevation,
        focusedElevation = spec.elevation,
        hoveredElevation = if (spec.elevation > 0.dp) spec.elevation + 1.dp else 1.dp
    )
    val interactions = if (pressScale != null && enabled) remember { MutableInteractionSource() } else null
    Card(
        onClick = hapticClick,
        modifier = if (interactions != null && pressScale != null) {
            modifier.wtaPressScale(interactions, pressScale)
        } else modifier,
        enabled = enabled,
        shape = shape,
        colors = colors,
        border = border ?: spec.border,
        elevation = elevation,
        interactionSource = interactions
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

private data class WtaCardSpec(
    val container: Color,
    val content: Color,
    val border: BorderStroke?,
    val elevation: Dp
)

@Composable
private fun resolveTone(tone: WtaCardTone): WtaCardSpec {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val hairline = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }
    return when (tone) {
        WtaCardTone.Surface -> WtaCardSpec(
            container = colors.surface,
            content = colors.onSurface,
            border = if (LocalTonalCards.current) null else BorderStroke(1.dp, hairline),
            elevation = WtaElevation.Level0
        )
        WtaCardTone.Elevated -> WtaCardSpec(
            container = colors.surfaceContainer,
            content = colors.onSurface,
            border = null,
            elevation = WtaElevation.Level1
        )
        WtaCardTone.Highlighted -> WtaCardSpec(
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
            border = null,
            elevation = WtaElevation.Level0
        )
        WtaCardTone.Critical -> WtaCardSpec(
            container = colors.errorContainer,
            content = colors.onErrorContainer,
            border = null,
            elevation = WtaElevation.Level0
        )
    }
}
