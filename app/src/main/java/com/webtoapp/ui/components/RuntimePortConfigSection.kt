package com.webtoapp.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaExpandIn
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import com.webtoapp.ui.design.WtaTextField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.PortConflictMode
import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
fun RuntimePortConfigSection(
    port: Int,
    portConflictMode: PortConflictMode,
    onPortChange: (Int) -> Unit,
    onPortConflictModeChange: (PortConflictMode) -> Unit,
    modifier: Modifier = Modifier
) {
    WtaSettingCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.Lan,
                title = Strings.portConfigTitle
            )
            RuntimePortFields(port, portConflictMode, onPortChange, onPortConflictModeChange)
        }
    }
}

@Composable
internal fun RuntimePortFields(
    port: Int,
    portConflictMode: PortConflictMode,
    onPortChange: (Int) -> Unit,
    onPortConflictModeChange: (PortConflictMode) -> Unit
) {
    val focus = LocalFocusManager.current
    val range = 1024..65535
    var manualPort by rememberSaveable { mutableIntStateOf(port.takeIf { it in range } ?: 8080) }
    var draft by rememberSaveable(port) { mutableStateOf<String?>(null) }
    LaunchedEffect(port) {
        if (port in range) manualPort = port
    }
    Column(Modifier.fillMaxWidth()) {
        WtaToggleRow(
            title = Strings.portAutoAssign,
            subtitle = Strings.portAutoAssignHint.ifDescriptionsShown(),
            checked = port == 0,
            onCheckedChange = { auto ->
                focus.clearFocus()
                onPortChange(if (auto) 0 else manualPort)
            }
        )
        AnimatedVisibility(port != 0, enter = WtaExpandIn, exit = WtaShrinkOut) {
            val input = draft ?: (if (port == 0) manualPort else port).toString()
            val invalid = input.toIntOrNull()?.let { it in range } != true
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WtaTextField(
                    value = input,
                    onValueChange = { raw ->
                        if (raw.length <= 5 && raw.all { it in '0'..'9' }) {
                            draft = raw
                            val next = raw.toIntOrNull()
                            if (next != null && next in range && next != port) {
                                manualPort = next
                                onPortChange(next)
                            }
                        }
                    },
                    label = Strings.portDefaultLabel,
                    isError = invalid,
                    supportingText = if (invalid) Strings.portRangeHint else null,
                    enabled = port != 0,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (!invalid) focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) draft = null }
                )
                Text(Strings.portConflictTitle, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                PortConflictSegmentedRow(portConflictMode, onPortConflictModeChange, port != 0)
            }
        }
    }
}

@Composable
fun RuntimePortConflictSelector(
    portConflictMode: PortConflictMode,
    onPortConflictModeChange: (PortConflictMode) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") accentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary
) {
    WtaSettingCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.Shield,
                title = Strings.portConflictTitle
            )
            Spacer(Modifier.height(12.dp))
            PortConflictSegmentedRow(
                mode = portConflictMode,
                onModeChange = onPortConflictModeChange,
                enabled = true
            )
        }
    }
}

@Composable
private fun PortConflictSegmentedRow(
    mode: PortConflictMode,
    onModeChange: (PortConflictMode) -> Unit,
    enabled: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        WtaAdaptiveChoices(
            options = listOf(Strings.portConflictAutoKill, Strings.portConflictAlert),
            selectedIndex = if (mode == PortConflictMode.AUTO_KILL) 0 else 1,
            onSelect = { index ->
                onModeChange(if (index == 0) PortConflictMode.AUTO_KILL else PortConflictMode.ALERT)
            },
            enabled = enabled
        )
        val hint = if (mode == PortConflictMode.AUTO_KILL) {
            Strings.portConflictAutoKillHint
        } else {
            Strings.portConflictAlertHint
        }
        hint.ifDescriptionsShown()?.let { shown ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = shown,
                modifier = Modifier.animateContentSize(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
