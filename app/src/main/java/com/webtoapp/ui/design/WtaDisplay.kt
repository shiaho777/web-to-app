package com.webtoapp.ui.design

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.theme.LocalAnimationSettings

@Composable
fun WtaInfoChip(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    emphasized: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(WtaRadius.Chip),
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = if (emphasized) {
                    MaterialTheme.typography.labelSmallEmphasized
                } else {
                    MaterialTheme.typography.labelSmall
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WtaStatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(WtaRadius.Card))
            .background(accent.copy(alpha = WtaAlpha.MutedContainer))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WtaReading(
            value = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            color = accent
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun WtaIconPlate(
    modifier: Modifier = Modifier,
    toneIndex: Int = 0,
    containerColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val container = containerColor ?: when (toneIndex % 3) {
        0 -> colors.primaryContainer
        1 -> colors.secondaryContainer
        else -> colors.tertiaryContainer
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(WtaRadius.IconPlate))
            .background(container),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun WtaIconTitle(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    plateSize: Dp = WtaSize.IconPlate,
    iconSize: Dp = WtaSize.Icon,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    WtaIconTitle(
        painter = rememberVectorPainter(icon),
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        enabled = enabled,
        plateSize = plateSize,
        iconSize = iconSize,
        accent = accent
    )
}

@Composable
fun WtaIconTitle(
    painter: Painter,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    plateSize: Dp = WtaSize.IconPlate,
    iconSize: Dp = WtaSize.Icon,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val colors = MaterialTheme.colorScheme
    val standard = accent == colors.primary
    val tint = when {
        !enabled -> colors.onSurfaceVariant
        standard -> colors.onPrimaryContainer
        else -> accent
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        WtaIconPlate(
            modifier = Modifier.size(plateSize),
            containerColor = when {
                !enabled -> colors.surfaceContainerHigh
                standard -> colors.primaryContainer
                else -> accent.copy(alpha = WtaAlpha.MutedContainer)
            }
        ) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
        Spacer(modifier = Modifier.width(WtaSpacing.IconTextGap))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                WtaExpandableText(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    collapsedMaxLines = 2
                )
            }
        }
    }
}

@Composable
internal fun progressMotionEnabled(): Boolean {
    val durationScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    return LocalAnimationSettings.current.enabled && durationScale?.scaleFactor != 0f
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WtaLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    progress: (() -> Float)? = null
) {
    if (progress != null) {
        LoadingIndicator(
            progress = progress,
            modifier = modifier.size(size),
            color = color
        )
    } else if (progressMotionEnabled()) {
        LoadingIndicator(modifier = modifier.size(size), color = color)
    } else {
        LoadingIndicator(
            progress = { 0f },
            modifier = modifier.size(size).clearAndSetSemantics {
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
            color = color
        )
    }
}

@Composable
internal fun Modifier.wtaEntrance(): Modifier {
    if (!LocalTonalControls.current || !progressMotionEnabled()) return this
    val phase = remember { Animatable(0f) }
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(phase) { phase.animateTo(1f, motion.defaultSpatialSpec()) }
    return graphicsLayer {
        alpha = phase.value.coerceIn(0f, 1f)
        translationY = 12.dp.toPx() * (1f - phase.value)
        scaleX = .975f + .025f * phase.value
        scaleY = scaleX
    }
}

@Composable
private fun Modifier.stateBody(): Modifier {
    if (!LocalTonalControls.current) return padding(horizontal = 32.dp)
    return widthIn(max = 480.dp).heightIn(max = 640.dp).wtaEntrance()
        .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 12.dp)
}

@Composable
fun WtaLoadingState(
    modifier: Modifier = Modifier,
    message: String? = null,
    fillMaxSize: Boolean = true
) {
    Box(
        modifier = modifier.then(if (fillMaxSize) Modifier.fillMaxSize() else Modifier.fillMaxWidth()),
        contentAlignment = Alignment.Center
    ) {
        Column(modifier = Modifier.wtaEntrance(), horizontalAlignment = Alignment.CenterHorizontally) {
            WtaLoadingIndicator(size = 40.dp)
            if (!message.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WtaErrorState(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.ErrorOutline,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.stateBody()
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(if (LocalTonalControls.current) MaterialTheme.shapes.extraLarge else CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (retryLabel != null && onRetry != null) {
                Spacer(modifier = Modifier.height(16.dp))
                WtaButton(
                    onClick = onRetry,
                    text = retryLabel,
                    variant = WtaButtonVariant.Tonal,
                    size = WtaButtonSize.Small
                )
            }
        }
    }
}

@Composable
fun WtaFullEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    icon: ImageVector = Icons.Outlined.Inbox,
    art: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    fillMaxSize: Boolean = true
) {
    Box(
        modifier = modifier.then(if (fillMaxSize) Modifier.fillMaxSize() else Modifier.fillMaxWidth()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.stateBody()
        ) {
            if (art != null) {
                Box(
                    modifier = Modifier.size(128.dp),
                    contentAlignment = Alignment.Center
                ) {
                    art()
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(if (LocalTonalControls.current) MaterialTheme.shapes.extraLarge else CircleShape)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = WtaAlpha.MutedContainer)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            if (!message.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (action != null) {
                Spacer(modifier = Modifier.height(20.dp))
                action()
            }
        }
    }
}
