package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
    WtaSettingCard {
        WtaToggleRow(
            title = Strings.controlAccent,
            icon = Icons.Outlined.Palette,
            subtitle = Strings.controlAccentHint.ifDescriptionsShown(),
            checked = config.enabled,
            onCheckedChange = { change(config.copy(enabled = it)) }
        )
        AnimatedVisibility(
            visible = config.enabled || (wtaSettingChildrenVisible(Strings.controlAccent, false) &&
                !wtaSettingRequested(Strings.pageSelectionColor)),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column {
                WtaSectionDivider()
                AccentColorRow(Strings.statusBarLightModeLabel, config.accent(false)) {
                    change(config.copy(lightColor = it))
                }
                WtaToggleRow(
                    title = Strings.accentFollowLight,
                    checked = config.followLight,
                    onCheckedChange = { change(config.copy(followLight = it)) }
                )
                AnimatedVisibility(
                    visible = !config.followLight || wtaSettingRequested(Strings.statusBarDarkModeLabel),
                    enter = CardExpandTransition, exit = CardCollapseTransition
                ) {
                    AccentColorRow(Strings.statusBarDarkModeLabel, config.copy(followLight = false).accent(true)) {
                        change(config.copy(darkColor = it))
                    }
                }
            }
        }
        WtaSectionDivider()
        WtaToggleRow(
            title = Strings.pageSelectionColor,
            icon = Icons.Outlined.FormatColorText,
            subtitle = Strings.selectionBackgroundHint.ifDescriptionsShown(),
            checked = config.selectionEnabled,
            onCheckedChange = { change(config.copy(selectionEnabled = it)) }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.pageSelectionColor, config.selectionEnabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            AccentColorRow(Strings.selectionBackground, config.selection(), selection = true) {
                change(config.copy(selectionColor = it))
            }
        }
        if (config != ControlAccentConfig()) {
            WtaSectionDivider()
            WtaSettingRow(title = Strings.restoreDefault, icon = Icons.Outlined.Restore,
                onClick = { change(ControlAccentConfig()) })
        }
    }
}

@Composable
private fun AccentColorRow(title: String, color: Int, selection: Boolean = false, change: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val hex = if (selection) "#%08X".format(color) else "#%06X".format(color and 0xffffff)
    WtaSettingRow(
        title = title,
        iconContent = {
            Box(Modifier.size(24.dp).background(Color(color), CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
        },
        showIconPlate = false,
        subtitle = "\u200E$hex",
        onClick = { editing = true }
    ) {
        if (selection) {
            Text(Strings.preview, Modifier.background(Color(color)).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (editing) {
        ColorPickerDialog(hex, { change(it.uppercase()) }, { editing = false }, opaqueOnly = !selection)
    }
}
