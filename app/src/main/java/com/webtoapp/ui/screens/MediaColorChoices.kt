@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.components.ColorPickerDialog
import androidx.compose.material.icons.outlined.Palette
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaExpandIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.webtoapp.ui.shared.THEME_MEDIA_BACKGROUND
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaSpacing

@Composable
internal fun MediaColorChoices(selected: String, allowTheme: Boolean = false, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val presets = remember(colors) {
        listOf(colors.surface, colors.surfaceContainerHigh, colors.inverseSurface, colors.primaryContainer,
            colors.primary, colors.secondaryContainer, colors.tertiaryContainer)
            .map { "#%06X".format(it.toArgb() and 0xffffff) }.distinct()
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    val automatic = allowTheme && selected == THEME_MEDIA_BACKGROUND
    var fixed by rememberSaveable { mutableStateOf(if (automatic) presets.first() else selected) }
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(Strings.backgroundColor, style = MaterialTheme.typography.labelMedium, color = colors.primary)
        if (allowTheme) {
            WtaAdaptiveChoices(listOf(Strings.mediaUseTheme, Strings.customColor), if (automatic) 0 else 1, true) {
                if (it == 0 && !automatic) {
                    fixed = selected
                    onSelect(THEME_MEDIA_BACKGROUND)
                } else if (it == 1 && automatic) onSelect(fixed)
            }
        }
        AnimatedVisibility(!automatic, enter = WtaExpandIn, exit = WtaShrinkOut) {
            val activeHex = if (automatic) fixed else selected
            val custom = activeHex.takeIf { hex ->
                hex.matches(Regex("#([A-Fa-f0-9]{6}|[A-Fa-f0-9]{8})")) && presets.none { it.equals(hex, true) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(onClick = { editing = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Outlined.Palette, Strings.selectColor)
                }
                (listOfNotNull(custom) + presets).forEach { hex ->
                    val active = activeHex.equals(hex, true)
                    val color = Color(android.graphics.Color.parseColor(hex))
                    FilledIconToggleButton(
                        checked = active,
                        onCheckedChange = { if (it) onSelect(hex) },
                        modifier = Modifier.semantics { contentDescription = hex },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            containerColor = color, checkedContainerColor = color,
                            checkedContentColor = com.webtoapp.ui.shared.controllerInk(color))
                    ) {
                        if (active) Icon(Icons.Default.Check, Strings.colorSelected)
                    }
                }
            }
        }
    }
    if (editing) ColorPickerDialog(
        currentColor = if (automatic) fixed else selected,
        onColorSelected = { fixed = it; onSelect(it) },
        onDismiss = { editing = false },
        opaqueOnly = true
    )
}
