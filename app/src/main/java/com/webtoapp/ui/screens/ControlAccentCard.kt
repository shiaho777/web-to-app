package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ControlAccentConfig
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.components.ColorPickerDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
internal fun ControlAccentCard(config: ControlAccentConfig, change: (ControlAccentConfig) -> Unit) {
    val schemes = com.webtoapp.ui.appearance.LocalSchemes.current
    val values = config.themed(schemes.light.primary.toArgb(), schemes.dark.primary.toArgb())
    val count = if (config == ControlAccentConfig()) 2 else 3
    AccentPart(0, count) {
        WtaToggleRow(
            title = Strings.controlAccent,
            icon = Icons.Outlined.Palette,
            checked = config.enabled,
            onCheckedChange = { change(config.enableAccent(it)) }
        )
        AnimatedVisibility(
            visible = config.enabled || (wtaSettingChildrenVisible(Strings.controlAccent, false) &&
                !wtaSettingRequested(Strings.pageSelectionColor)),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column {
                AccentHint(Strings.controlAccentHint)
                val showDark = !config.followLight || wtaSettingRequested(Strings.statusBarDarkModeLabel)
                Row(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    AccentSample(Strings.statusBarLightModeLabel, values.accent(false), false,
                        config.enabled, Modifier.weight(1f)) { change(config.copy(lightColor = it)) }
                    if (showDark) {
                        AccentSample(Strings.statusBarDarkModeLabel, values.copy(followLight = false).accent(true), true,
                            config.enabled && !config.followLight, Modifier.weight(1f)) { change(config.copy(darkColor = it)) }
                    }
                }
                WtaToggleRow(
                    title = Strings.accentFollowLight, checked = config.followLight, enabled = config.enabled,
                    onCheckedChange = { change(config.copy(followLight = it)) }
                )
            }
        }
    }
    AccentPart(1, count) {
        WtaToggleRow(
            title = Strings.pageSelectionColor, icon = Icons.Outlined.FormatColorText,
            checked = config.selectionEnabled,
            onCheckedChange = { change(config.enableSelection(it)) }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.pageSelectionColor, config.selectionEnabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column(Modifier.padding(bottom = WtaSpacing.ContentGap)) {
                AccentHint(Strings.selectionBackgroundHint)
                val value = values.selection()
                val hex = "#%08X".format(value)
                var editing by remember { mutableStateOf(false) }
                Surface(
                    onClick = rememberHapticClick { editing = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)
                        .wtaSettingAnchor(Strings.selectionBackground),
                    shape = RoundedCornerShape(WtaRadius.Control), color = MaterialTheme.colorScheme.surfaceContainerLow,
                    enabled = config.selectionEnabled
                ) {
                    Row(Modifier.padding(WtaSpacing.ContentGap), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        Column(Modifier.weight(1f)) {
                            Text(Strings.selectionBackground, style = MaterialTheme.typography.labelLarge)
                            Text(hex, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                        val ink = Color(value)
                        Text(Strings.preview, Modifier.weight(.76f, fill = false).background(ink)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                            color = contrast(ink.compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)))
                        Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                    }
                }
                if (editing) ColorPickerDialog(hex, { change(config.copy(selectionColor = it.uppercase())) }, { editing = false })
            }
        }
    }
    if (count == 3) {
        AccentPart(2, count) {
            WtaSettingRow(title = Strings.restoreDefault, icon = Icons.Outlined.Restore,
                onClick = { change(ControlAccentConfig()) })
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccentPart(index: Int, count: Int, content: @Composable ColumnScope.() -> Unit) {
    if (index > 0) Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
    CompositionLocalProvider(LocalSettingGroupShape provides ListItemDefaults.segmentedShapes(index, count).shape) {
        WtaSettingCard(content = content)
    }
}

@Composable
private fun AccentHint(text: String) {
    text.ifDescriptionsShown()?.let {
        Text(it, Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun contrast(color: Color) = if (color.luminance() > .179f) Color.Black else Color.White

@Composable
private fun AccentSample(title: String, color: Int, dark: Boolean, enabled: Boolean, modifier: Modifier, change: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val accent = Color(color)
    val hex = "#%06X".format(color and 0xffffff)
    val schemes = com.webtoapp.ui.appearance.LocalSchemes.current
    val tones = if (dark) schemes.dark else schemes.light
    val ink = tones.onSurface
    Surface(
        onClick = rememberHapticClick { editing = true }, enabled = enabled,
        modifier = modifier.wtaSettingAnchor(title), shape = RoundedCornerShape(WtaRadius.Control),
        color = tones.surfaceContainerHigh, contentColor = ink
    ) {
        Column(Modifier.padding(WtaSpacing.ContentGap), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                Box(Modifier.size(17.dp).background(accent, CircleShape))
                Text(hex, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(24.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                    Text("12", color = contrast(accent), style = MaterialTheme.typography.labelSmall)
                }
                Box(Modifier.weight(1f).height(4.dp).background(ink.copy(alpha = .12f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(.63f).fillMaxHeight().background(accent, CircleShape))
                }
            }
        }
    }
    if (editing) ColorPickerDialog(hex, { change(it.uppercase()) }, { editing = false }, opaqueOnly = true)
}
