package com.webtoapp.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.theme.LocalAnimationSettings

private fun String?.textSlot(): (@Composable () -> Unit)? =
    this?.let { value -> { Text(value) } }

@Composable
fun WtaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textStyle: TextStyle = LocalTextStyle.current,
    shape: Shape = MaterialTheme.shapes.small,
    interactionSource: MutableInteractionSource? = null
) {
    WtaTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label.textSlot(),
        placeholder = placeholder.textSlot(),
        supportingText = supportingText.textSlot(),
        leadingIcon = leadingIcon?.let {
            { Icon(it, contentDescription = null, modifier = Modifier.size(WtaSize.Icon)) }
        },
        trailingIcon = trailingIcon,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = interactionSource,
        shape = shape
    )
}

@Composable
fun WtaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)?,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = MaterialTheme.shapes.small,
    interactionSource: MutableInteractionSource? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = interactionSource,
        shape = shape,
        colors = WtaDefaults.outlinedTextFieldColors()
    )
}

@Composable
fun WtaSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    thumbContent: (@Composable () -> Unit)? = null
) {
    Switch(
        checked = checked,
        onCheckedChange = hapticChange(onCheckedChange),
        modifier = modifier,
        enabled = enabled,
        colors = WtaDefaults.switchColors(),
        thumbContent = thumbContent
    )
}

@Composable
internal fun hapticChange(onChange: (Boolean) -> Unit): (Boolean) -> Unit {
    val view = LocalView.current
    val haptics = LocalAnimationSettings.current.hapticsEnabled
    return { next ->
        if (haptics) performHaptic(view)
        onChange(next)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WtaChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showSelectedCheck: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    selectedContainerColor: Color? = null,
    selectedContentColor: Color? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    WtaChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        showSelectedCheck = showSelectedCheck,
        onLongClick = onLongClick,
        selectedContainerColor = selectedContainerColor,
        selectedContentColor = selectedContentColor,
        leadingContent = leadingContent,
        trailingContent = trailingContent
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WtaChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showSelectedCheck: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    selectedContainerColor: Color? = null,
    selectedContentColor: Color? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    label: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val hapticClick = rememberHapticClick(onClick)
    val source = remember { MutableInteractionSource() }
    val chipModifier = modifier.wtaPressScale(source, .97f)

    val containerColor by animateColorAsState(
        targetValue = if (selected) selectedContainerColor ?: colors.primaryContainer
        else colors.surfaceContainerLow,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "chipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) selectedContentColor ?: colors.onPrimaryContainer
        else colors.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "chipContent"
    )
    val icon = if (selected && showSelectedCheck) Icons.Default.Check else leadingIcon
    val leading: (@Composable () -> Unit)? = leadingContent ?: icon?.let { image ->
        { Icon(image, contentDescription = null, modifier = Modifier.size(14.dp)) }
    }
    val border = colors.choiceBorder(selected, enabled)
    if (onLongClick != null) {
        Surface(
            modifier = chipModifier
                .clip(CircleShape)
                .semantics { this.selected = selected }
                .combinedClickable(
                    interactionSource = source,
                    indication = wtaControlIndication(leadingMark = false),
                    enabled = enabled,
                    onClick = hapticClick,
                    onLongClick = onLongClick
                ),
            shape = CircleShape,
            border = border,
            color = containerColor,
            contentColor = contentColor
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                leading?.invoke()
                label()
                trailingContent?.invoke()
            }
        }
        return
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides FilterChipDefaults.Height) {
        FilterChip(
            selected = selected,
            onClick = hapticClick,
            modifier = chipModifier,
            interactionSource = source,
            enabled = enabled,
            shape = CircleShape,
            label = label,
            leadingIcon = leading?.let { content ->
                { Box(Modifier.padding(end = 6.dp)) { content() } }
            },
            trailingIcon = trailingContent?.let { content ->
                { Box(Modifier.padding(start = 4.dp)) { content() } }
            },
            border = border,
            horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = FilterChipDefaults.filterChipColors(
                containerColor = containerColor,
                selectedContainerColor = containerColor,
                labelColor = contentColor,
                selectedLabelColor = contentColor,
                iconColor = contentColor,
                selectedLeadingIconColor = contentColor,
                selectedTrailingIconColor = contentColor
            )
        )
    }
}

@Composable
fun WtaCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Checkbox(
        checked = checked,
        onCheckedChange = hapticChange(onCheckedChange),
        modifier = modifier,
        enabled = enabled
    )
}

@Composable
fun WtaSelectableRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    multiple: Boolean = false
) {
    val hapticClick = rememberHapticClick(onClick)
    val palette = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val standard = accent == palette.primary
    val fill by animateColorAsState(
        when {
            !selected -> Color.Transparent
            !enabled -> palette.onSurface.copy(alpha = .08f)
            standard -> palette.primaryContainer
            else -> accent.copy(alpha = WtaAlpha.MutedContainer)
        }, motion.fastEffectsSpec(), label = "optionSurface"
    )
    val ink by animateColorAsState(
        when {
            !enabled -> palette.onSurface.copy(alpha = WtaAlpha.Disabled)
            !selected -> palette.onSurface
            standard -> palette.onPrimaryContainer
            else -> accent
        }, motion.fastEffectsSpec(), label = "optionInk"
    )
    val indication = wtaControlIndication()
    val interaction = if (multiple) {
        Modifier.toggleable(
            value = selected, enabled = enabled, role = Role.Checkbox,
            interactionSource = null, indication = indication, onValueChange = { hapticClick() }
        )
    } else {
        Modifier.selectable(
            selected = selected, enabled = enabled, role = Role.RadioButton,
            interactionSource = null, indication = indication, onClick = hapticClick
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .wtaSettingAnchor(title)
            .clip(MaterialTheme.shapes.medium)
            .background(fill)
            .then(interaction)
            .heightIn(min = WtaSize.TouchTarget)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected || !enabled) ink else palette.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (multiple) {
            Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
        } else {
            WtaChoiceMark(selected, enabled, ink)
        }
    }
}

@Composable
internal fun WtaChoiceMark(selected: Boolean, enabled: Boolean, ink: Color) {
    val outline = MaterialTheme.colorScheme.outline
    Box(Modifier.size(WtaSize.Icon), contentAlignment = Alignment.Center) {
        if (!selected) {
            Spacer(Modifier.size(WtaSize.IconSmall).border(1.5.dp, if (enabled) outline else ink, CircleShape))
        }
        AnimatedVisibility(visible = selected, enter = WtaPopIn, exit = WtaPopOut) {
            Icon(Icons.Default.Check, contentDescription = null, tint = ink, modifier = Modifier.size(WtaSize.Icon))
        }
    }
}
