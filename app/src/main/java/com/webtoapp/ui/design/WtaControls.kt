package com.webtoapp.ui.design

import androidx.compose.ui.graphics.lerp
import com.webtoapp.ui.theme.LocalIsDarkTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
    shape: Shape = if (LocalTonalControls.current) MaterialTheme.shapes.medium else MaterialTheme.shapes.small,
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
    shape: Shape = if (LocalTonalControls.current) MaterialTheme.shapes.medium else MaterialTheme.shapes.small,
    interactionSource: MutableInteractionSource? = null
) {
    TextField(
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
        colors = if (LocalTonalControls.current) with(MaterialTheme.colorScheme) {
            val night = LocalIsDarkTheme.current
            val resting = if (night) lerp(surface, onSurface, .075f) else surfaceBright
            val focused = lerp(resting, primary, if (night) .13f else .18f)
            TextFieldDefaults.colors(
                focusedContainerColor = focused,
                unfocusedContainerColor = resting,
                disabledContainerColor = resting.copy(alpha = .48f),
                errorContainerColor = errorContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedLeadingIconColor = primary,
                focusedLabelColor = primary
            )
        } else TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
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
    val chipModifier = modifier

    val containerColor by animateColorAsState(
        targetValue = if (selected) selectedContainerColor ?: colors.primaryContainer
        else colors.surfaceContainerHigh,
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
    if (onLongClick != null) {
        Surface(
            modifier = chipModifier
                .clip(CircleShape)
                .semantics { this.selected = selected }
                .combinedClickable(
                    interactionSource = source,
                    indication = wtaControlIndication(),
                    enabled = enabled,
                    onClick = hapticClick,
                    onLongClick = onLongClick
                ),
            shape = CircleShape,
            border = null,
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
            border = null,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val standard = accent == palette.primary
    val colors = ListItemDefaults.colors(
        containerColor = Color.Transparent,
        selectedContainerColor = if (standard) palette.primaryContainer else accent.copy(alpha = WtaAlpha.MutedContainer),
        selectedContentColor = if (standard) palette.onPrimaryContainer else accent
    )
    val anchor = modifier.fillMaxWidth().wtaSettingAnchor(title)
    val support: (@Composable () -> Unit)? = subtitle?.takeIf { it.isNotBlank() }?.let { text ->
        { Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
    val headline: @Composable () -> Unit = {
        Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    if (multiple) {
        ListItem(
            checked = selected,
            onCheckedChange = { hapticClick() },
            modifier = anchor,
            enabled = enabled,
            leadingContent = leading,
            supportingContent = support,
            trailingContent = { Checkbox(checked = selected, onCheckedChange = null, enabled = enabled) },
            colors = colors
        ) { headline() }
    } else {
        ListItem(
            selected = selected,
            onClick = hapticClick,
            modifier = anchor,
            enabled = enabled,
            leadingContent = leading,
            supportingContent = support,
            trailingContent = { WtaChoiceMark(selected, enabled, androidx.compose.material3.LocalContentColor.current) },
            colors = colors
        ) { headline() }
    }
}

@Composable
internal fun WtaChoiceMark(selected: Boolean, enabled: Boolean, ink: Color) {
    Box(Modifier.size(WtaSize.Icon), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible = selected, enter = WtaPopIn, exit = WtaPopOut) {
            Icon(Icons.Default.Check, null, Modifier.size(WtaSize.Icon),
                tint = if (enabled) ink else ink.copy(alpha = WtaAlpha.Disabled))
        }
    }
}
