package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.webtoapp.data.model.ControllerLayout
import com.webtoapp.ui.shared.controllerColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.VirtualControllerConfig
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.shared.ControllerEditor
import com.webtoapp.ui.shared.controllerTitle
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
internal fun VirtualControllerCard(config: VirtualControllerConfig, change: (VirtualControllerConfig) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.SportsEsports,
            title = Strings.virtualController,
            checked = config.enabled,
            onCheckedChange = { change(config.copy(enabled = it)) }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.virtualController, config.enabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column {
                val options = List(maxOf(config.layouts.size, 7)) { config.copy(selected = it) }
                val presets = options.take(6)
                Column(
                    Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) {
                    WtaVisualChoices(
                        presets.map(::controllerTitle), config.selected,
                        { change(options[it]) }, enabled = config.enabled,
                        modifier = Modifier.wtaSettingAnchor(Strings.controllerLayout)
                    ) { i, tint -> LayoutMiniature(presets[i].active(), tint) }
                    val custom = options.drop(6)
                    val index = config.selected - 6
                    WtaPresetField(
                        Strings.controllerLayout, WtaPreset(custom.getOrNull(index)?.let(::controllerTitle) ?: Strings.customOption),
                        Icons.Outlined.SportsEsports, custom.map { WtaPreset(controllerTitle(it)) }, index,
                        enabled = config.enabled, searchable = custom.size > 5
                    ) { change(custom[it]) }
                }
                WtaChoiceRow(
                    title = Strings.editorLayoutEdit, icon = Icons.Outlined.Edit,
                    value = controllerTitle(config), enabled = config.enabled,
                    subtitle = Strings.controllerHint.ifDescriptionsShown(), onClick = { editing = true }
                )
            }
        }
    }
    if (editing) {
        Dialog(onDismissRequest = { editing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ControllerEditor(config, false, { editing = false }) {
                change(it.copy(enabled = config.enabled))
                editing = false
            }
        }
    }
}

@Composable
private fun LayoutMiniature(layout: ControllerLayout, tint: Color) {
    val tones = controllerColors
    Canvas(Modifier.size(65.dp, 36.dp)) {
        drawRoundRect(tint.copy(alpha = .1f), cornerRadius = CornerRadius(5.dp.toPx()))
        layout.controls.forEach { item ->
            val side = size.height * item.size / 360f
            val top = Offset(item.wideX * (size.width - side), item.wideY * (size.height - side))
            val center = top + Offset(side / 2, side / 2)
            val ink = if (item.color == 0) tint else tones.getOrNull(item.color) ?: tint
            when (item.kind) {
                "pad" -> {
                    drawRect(ink, top + Offset(side / 3, 0f), Size(side / 3, side))
                    drawRect(ink, top + Offset(0f, side / 3), Size(side, side / 3))
                }
                "stick" -> {
                    drawCircle(ink.copy(alpha = .25f), side / 2, center)
                    drawCircle(ink, side / 4, center)
                }
                "mouse" -> drawRoundRect(ink.copy(alpha = .38f), top, Size(side, side), CornerRadius(side / 4))
                else -> if (item.square) drawRect(ink, top, Size(side, side)) else drawCircle(ink, side / 2, center)
            }
        }
    }
}
