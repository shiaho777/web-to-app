package com.webtoapp.ui.design

import androidx.compose.ui.layout.layout
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.animateColorAsState
import ui.feice.mochi.effect.elastic.mochiPressDeform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings

@Composable
fun WtaSection(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    level: WtaCapabilityLevel = WtaCapabilityLevel.Common,
    headerStyle: WtaSectionHeaderStyle = WtaSectionHeaderStyle.Prominent,
    collapsible: Boolean = level != WtaCapabilityLevel.Common,
    initiallyExpanded: Boolean = level == WtaCapabilityLevel.Common,
    expanded: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    capabilityTags: List<String> = emptyList(),
    trailing: @Composable RowScope.() -> Unit = {},
    icon: ImageVector? = null,
    summary: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val reveal = LocalWtaSettingReveal.current
    val requested = reveal?.contains(title) == true
    var internalExpanded by rememberSaveable { mutableStateOf(initiallyExpanded || requested) }
    if (collapsible && expanded == null && requested) {
        LaunchedEffect(reveal, title) { internalExpanded = true }
    }
    val isExpanded = expanded ?: internalExpanded
    val motion = rememberSectionMotion(isExpanded)
    val setExpanded: (Boolean) -> Unit = { newValue ->
        if (expanded == null) {
            internalExpanded = newValue
        }
        onExpandedChange?.invoke(newValue)
    }
    val accent = when (level) {
        WtaCapabilityLevel.Common -> MaterialTheme.colorScheme.primary
        WtaCapabilityLevel.Advanced -> MaterialTheme.colorScheme.secondary
        WtaCapabilityLevel.Lab -> MaterialTheme.colorScheme.tertiary
    }

    val compactHeader = (LocalProjectControls.current || LocalTonalControls.current) && headerStyle == WtaSectionHeaderStyle.Quiet
    val sectionGap = when (headerStyle) {
        WtaSectionHeaderStyle.Prominent -> WtaSpacing.CardGap
        WtaSectionHeaderStyle.Quiet -> WtaSpacing.ContentGap
        WtaSectionHeaderStyle.Hidden -> WtaSpacing.CardGap
    }
    val hasHeader = headerStyle != WtaSectionHeaderStyle.Hidden || collapsible || description != null

    Column(modifier = modifier.fillMaxWidth()) {
        if (hasHeader) {
            if (icon != null) WtaSectionDivider()
            WtaSectionHeader(
                icon = icon,
                summary = summary,
                title = title,
                description = description,
                level = level,
                accent = accent,
                headerStyle = headerStyle,
                canToggle = collapsible,
                motion = motion,
                isExpanded = isExpanded,
                onToggle = rememberDisclosureToggle(isExpanded, setExpanded),
                capabilityTags = capabilityTags,
                trailing = trailing
            )
        }

        SectionBody(motion, isExpanded) {
            if (hasHeader && !compactHeader) Spacer(Modifier.height(sectionGap))
            if (reveal == null) {
                content()
            } else {
                CompositionLocalProvider(LocalWtaSettingReveal provides reveal.takeIf { it.revealsChildren(title) }) {
                    content()
                }
            }
        }
    }
}

private fun Modifier.settingValueWidth(limit: Dp): Modifier = layout { measurable, constraints ->
    val maxWidth = minOf(limit.roundToPx(), constraints.maxWidth / 2).coerceAtLeast(constraints.minWidth)
    val value = measurable.measure(constraints.copy(maxWidth = maxWidth))
    layout(value.width, value.height) { value.placeRelative(0, 0) }
}

@Composable
private fun WtaSectionHeader(
    icon: ImageVector?,
    summary: String?,
    title: String,
    description: String?,
    level: WtaCapabilityLevel,
    accent: Color,
    headerStyle: WtaSectionHeaderStyle,
    canToggle: Boolean,
    motion: SectionMotion,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    capabilityTags: List<String>,
    trailing: @Composable RowScope.() -> Unit
) {
    val project = (LocalProjectControls.current || LocalTonalControls.current) && headerStyle == WtaSectionHeaderStyle.Quiet
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .wtaSettingAnchor(title, groupHeader = true)
            .heightIn(min = if (icon != null) 56.dp else 0.dp)
            .clip(RoundedCornerShape(WtaRadius.Control))
            .then(if (icon != null && isExpanded) Modifier.background(accent.copy(alpha = 0.055f)) else Modifier)
            .then(
                if (canToggle) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = wtaControlIndication(),
                        role = Role.Button,
                        onClickLabel = if (isExpanded) Strings.collapse else Strings.expand,
                        onClick = onToggle
                    )
                } else {
                    Modifier
                }
            )
            .padding(
                start = if (project) WtaSpacing.RowHorizontal else if (headerStyle == WtaSectionHeaderStyle.Quiet) 4.dp else 2.dp,
                end = if (headerStyle == WtaSectionHeaderStyle.Quiet) 4.dp else 2.dp,
                top = if (headerStyle == WtaSectionHeaderStyle.Quiet) 0.dp else 2.dp,
                bottom = if (headerStyle == WtaSectionHeaderStyle.Quiet) 0.dp else 2.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                icon, contentDescription = null,
                tint = if (isExpanded) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(WtaSpacing.ContentGap))
        }
        Column(modifier = Modifier.weight(1f).padding(vertical = if (icon != null || (project && !description.isNullOrBlank())) 12.dp else 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = if (!project && headerStyle == WtaSectionHeaderStyle.Quiet) {
                        MaterialTheme.typography.labelLarge
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    fontWeight = if (!project && headerStyle == WtaSectionHeaderStyle.Quiet) {
                        FontWeight.Medium
                    } else {
                        FontWeight.SemiBold
                    },
                    color = when {
                        icon != null && isExpanded -> accent
                        !project && headerStyle == WtaSectionHeaderStyle.Quiet -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = if (icon == null) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (capabilityTags.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        capabilityTags.forEach { tag ->
                            WtaCapabilityPill(text = tag, color = accent)
                        }
                    }
                } else if (level != WtaCapabilityLevel.Common) {
                    Spacer(modifier = Modifier.width(8.dp))
                    WtaCapabilityPill(level = level, color = accent)
                }
            }
            if (!description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                WtaExpandableText(
                    text = description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    collapsedMaxLines = 2
                )
            }
        }

        if (!summary.isNullOrBlank()) {
            Text(
                text = summary,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.padding(start = WtaSpacing.Small).settingValueWidth(WtaSize.RowTrailingMaxWidth),
                style = MaterialTheme.typography.bodySmall,
                color = if (isExpanded) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()

        if (canToggle) {
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(WtaSize.TouchTarget).padding(if (icon == null) 12.dp else 14.dp).graphicsLayer { rotationZ = motion.spring.value * 180f }
            )
        }
    }
}

@Composable
private fun WtaCapabilityPill(
    level: WtaCapabilityLevel,
    color: Color
) {
    val text = when (level) {
        WtaCapabilityLevel.Common -> Strings.common
        WtaCapabilityLevel.Advanced -> Strings.advancedOptions
        WtaCapabilityLevel.Lab -> Strings.lab
    }
    WtaCapabilityPill(
        text = text,
        color = color,
        leadingIcon = level == WtaCapabilityLevel.Lab
    )
}

@Composable
private fun WtaCapabilityPill(
    text: String,
    color: Color,
    leadingIcon: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(WtaRadius.Button),
        color = color.copy(alpha = WtaAlpha.MutedContainer),
        contentColor = color
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon) {
                Icon(
                    Icons.Outlined.Science,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
fun WtaSettingCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = if (LocalSettingGroupShape.current == null) 4.dp else 0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    WtaCard(
        modifier = modifier.fillMaxWidth(),
        tone = WtaCardTone.Surface,
        contentPadding = contentPadding,
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WtaSettingCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(vertical = 4.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    WtaCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        tone = WtaCardTone.Surface,
        enabled = enabled,
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun WtaSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconContent: (@Composable () -> Unit)? = null,
    showIconPlate: Boolean = true,
    enabled: Boolean = true,
    active: Boolean? = null,
    tone: WtaRowTone = WtaRowTone.Normal,
    titleMaxLines: Int = 2,
    subtitleMaxLines: Int = 3,
    titleStyle: TextStyle? = null,
    trailingMaxWidth: Dp = WtaSize.RowTrailingMaxWidth,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = WtaSpacing.RowHorizontal,
        vertical = 10.dp
    ),
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val accentColor = when (tone) {
        WtaRowTone.Normal -> MaterialTheme.colorScheme.primary
        WtaRowTone.Danger -> MaterialTheme.colorScheme.error
    }
    val iconActive = enabled && (active ?: true)
    val plate = showIconPlate && (!LocalTonalControls.current || active != null || tone == WtaRowTone.Danger)
    val colors = MaterialTheme.colorScheme
    val plateTint = if (tone == WtaRowTone.Danger) colors.onErrorContainer else colors.onPrimaryContainer
    val plateFill = if (tone == WtaRowTone.Danger) colors.errorContainer else colors.primaryContainer
    val contentColor = if (enabled) {
        when (tone) {
            WtaRowTone.Normal -> MaterialTheme.colorScheme.onSurface
            WtaRowTone.Danger -> MaterialTheme.colorScheme.error
        }
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = WtaAlpha.Disabled)
    }
    val rowModifier = modifier
        .fillMaxWidth()
        .wtaSettingAnchor(title)
        .then(
            if (onClick != null) {
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(
                        enabled = enabled, role = Role.Button,
                        interactionSource = null, indication = wtaControlIndication(), onClick = onClick
                    )
            } else {
                Modifier
            }
        )
        .heightIn(min = WtaSize.RowMinHeight)
        .padding(contentPadding)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null || iconContent != null) {
                val motion = MaterialTheme.motionScheme
                Box(
                    modifier = Modifier
                        .size(if (plate || iconContent != null || !LocalTonalControls.current) WtaSize.IconPlate else 28.dp)
                        .then(
                            if (plate) {
                                val iconPlate by animateColorAsState(
                                    if (iconActive) plateFill else colors.surfaceContainerHigh,
                                    motion.fastEffectsSpec(),
                                    label = "settingIconSurface"
                                )
                                Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .drawBehind { drawRect(iconPlate) }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (iconContent != null) {
                        iconContent()
                    } else if (icon != null) {
                        val iconTint by animateColorAsState(
                            when {
                                !iconActive -> colors.onSurfaceVariant
                                plate -> plateTint
                                else -> accentColor
                            },
                            motion.fastEffectsSpec(),
                            label = "settingIcon"
                        )
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(WtaSize.Icon),
                            tint = iconTint
                        )
                    }
                }
                Spacer(modifier = Modifier.width(WtaSpacing.IconTextGap))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = titleStyle ?: MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = contentColor,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    WtaExpandableText(
                        text = subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (enabled) 1f else WtaAlpha.Disabled
                        ),
                        collapsedMaxLines = subtitleMaxLines
                    )
                }
            }

            Row(
                modifier = Modifier
                    .padding(start = WtaSpacing.ContentGap)
                    .settingValueWidth(trailingMaxWidth),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                content = trailing
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WtaToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val interactions = remember { MutableInteractionSource() }
    val palette = MaterialTheme.colorScheme
    val press = if (enabled) Modifier.mochiPressDeform(scale = .985f, follow = 1.dp) else Modifier
    Row(
        modifier.fillMaxWidth().wtaSettingAnchor(title).heightIn(min = 56.dp)
            .then(press)
            .toggleable(
                value = checked,
                interactionSource = interactions,
                indication = wtaControlIndication(),
                enabled = enabled,
                role = Role.Switch,
                onValueChange = hapticChange(onCheckedChange)
            )
            .padding(androidx.compose.material3.ListItemDefaults.ContentPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = androidx.compose.material3.ListItemDefaults.verticalAlignment()
    ) {
        if (icon != null) {
            val tint by animateColorAsState(
                when {
                    !enabled -> palette.onSurface.copy(alpha = WtaAlpha.Disabled)
                    checked -> palette.primary
                    else -> palette.onSurfaceVariant
                },
                MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "toggleIcon"
            )
            Icon(icon, null, tint = tint)
        }
        Column(Modifier.weight(1f)) {
            val alpha = if (enabled) 1f else WtaAlpha.Disabled
            Text(title, color = palette.onSurface.copy(alpha = alpha), style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = palette.onSurfaceVariant.copy(alpha = alpha), style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked, onCheckedChange = null, interactionSource = interactions, enabled = enabled)
    }
}

@Composable
internal fun Modifier.disclosureRotation(expanded: Boolean): Modifier {
    val angle = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = mochiSpecs().settle,
        label = "disclosureRotation"
    )
    return graphicsLayer { rotationZ = angle.value * 180f }
}

@Composable
fun WtaChoiceRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isExpanded: Boolean? = null,
    onClick: () -> Unit
) {
    WtaSettingRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        modifier = modifier,
        onClick = onClick
    ) {
        if (value.isNotBlank()) {
            Text(
                text = value,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
        }

        Icon(
            Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .then(if (isExpanded == null) Modifier else Modifier.disclosureRotation(isExpanded))
        )
    }
}

@Composable
fun WtaTextFieldRow(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wtaSettingAnchor(title)
            .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.RowVertical),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        WtaTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            placeholder = placeholder,
            singleLine = singleLine
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WtaSliderRow(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueLabel: String? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    presets: List<Pair<String, Float>>? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wtaSettingAnchor(title)
            .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.RowVertical)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!valueLabel.isNullOrBlank()) {
                Text(
                    valueLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!presets.isNullOrEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = WtaSpacing.Small),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                presets.forEach { (label, presetValue) ->
                    com.webtoapp.ui.design.WtaChip(
                        selected = value == presetValue,
                        onClick = { onValueChange(presetValue) },
                        label = label,
                        showSelectedCheck = false,
                        enabled = enabled
                    )
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled
        )
    }
}

@Composable
fun WtaDangerRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector = Icons.Outlined.Warning,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    WtaSettingRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        enabled = enabled,
        tone = WtaRowTone.Danger,
        modifier = modifier,
        onClick = onClick
    ) {
        Text(
            text = Strings.tagSecurity,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
fun WtaEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    icon: ImageVector = Icons.Outlined.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    WtaSettingCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!message.isNullOrBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (actionLabel != null && onAction != null) {
                WtaButton(
                    onClick = onAction,
                    text = actionLabel,
                    variant = WtaButtonVariant.Tonal,
                    size = WtaButtonSize.Small
                )
            }
        }
    }
}

@Composable
fun WtaBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    compact: Boolean = false
) {
    val radius = if (compact) WtaRadius.Badge else WtaRadius.Button
    val hPad = if (compact) 5.dp else 8.dp
    val vPad = if (compact) 1.dp else 4.dp
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(containerColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = hPad, vertical = vPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = contentColor
                )
            }
            WtaReading(text, style = MaterialTheme.typography.labelSmall, color = contentColor)
        }
    }
}

@Composable
fun WtaExpandableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = Color.Unspecified,
    collapsedMaxLines: Int = 3
) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var overflows by remember(text) { mutableStateOf(false) }
    Column(modifier = modifier.wtaAnimateHeight()) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedMaxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) overflows = result.hasVisualOverflow
            }
        )
        if (overflows || expanded) {
            Text(
                text = if (expanded) Strings.collapse else Strings.expand,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(WtaRadius.Control))
                    .clickable { expanded = !expanded }
            )
        }
    }
}

@Composable
fun WtaSectionDivider(modifier: Modifier = Modifier) {
    if (LocalTonalControls.current) {
        Spacer(modifier.height(WtaSpacing.Tiny))
        return
    }
    HorizontalDivider(
        modifier = modifier.padding(horizontal = WtaSpacing.RowHorizontal),
        thickness = DividerDefaults.Thickness,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = WtaAlpha.Divider)
    )
}
