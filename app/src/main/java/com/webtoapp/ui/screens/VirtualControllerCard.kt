package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
            androidx.compose.foundation.layout.Column {
                WtaSectionDivider()
                WtaChoiceRow(title = Strings.controllerLayout, value = controllerTitle(config),
                    subtitle = Strings.controllerHint.ifDescriptionsShown(), onClick = { editing = true })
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
