package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.NotificationExportConfig
import com.webtoapp.data.model.NotificationAccess
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.notificationAccess
import com.webtoapp.data.model.notificationBridgeAvailable
import com.webtoapp.ui.design.wtaSettingRequested
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.wtaSettingChildrenVisible
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.theme.ifDescriptionsShown

private val POLL_INTERVAL_PRESETS = listOf(5, 15, 30, 60, 120)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationConfigCard(
    enabled: Boolean,
    config: NotificationExportConfig,
    onEnabledChange: (Boolean) -> Unit,
    onConfigChange: (NotificationExportConfig) -> Unit,
    showAdvanced: Boolean,
    onShowAdvancedChange: (Boolean) -> Unit,
    web: WebViewConfig,
    onAccessChange: (NotificationAccess) -> Unit,
    modifier: Modifier = Modifier,
    desktop: Boolean = false,
    editable: Boolean = true,
    scripts: Boolean = web.javaScriptEnabled
) {
    val title = Strings.notificationConfigTitle
    val active = editable && enabled
    val visible = wtaSettingChildrenVisible(title, enabled)
    val expanded = wtaSettingChildrenVisible(Strings.advancedOptions, showAdvanced)
    WtaSettingCard(modifier = modifier) {
        Column {
            WtaToggleRow(title = title, icon = Icons.Outlined.Notifications,
                subtitle = Strings.smartHint.ifDescriptionsShown(), checked = enabled, enabled = editable, onCheckedChange = onEnabledChange)
            AnimatedVisibility(visible = visible, enter = CardExpandTransition, exit = CardCollapseTransition) {
                Column {
                    @Composable
                    fun toggle(label: String, value: Boolean, update: (Boolean) -> NotificationExportConfig) {
                        WtaSectionDivider()
                        WtaToggleRow(title = label, checked = value, enabled = active, onCheckedChange = { onConfigChange(update(it)) })
                    }
                    toggle(Strings.smartBackground, config.background) { config.copy(background = it) }
                    toggle(Strings.smartUnread, config.detectUnread) { config.copy(detectUnread = it) }
                    toggle(Strings.smartSound, config.sound) { config.copy(sound = it) }
                    if (!desktop) toggle(Strings.smartVibrate, config.vibration) { config.copy(vibration = it) }
                    toggle(Strings.smartBadge, config.badge) { config.copy(badge = it) }
                    toggle(Strings.smartLinks, config.openLinks) { config.copy(openLinks = it) }
                    val access = web.notificationAccess
                    if (web.enableNativeBridge || wtaSettingRequested(Strings.nativeBridgeCapsNotificationScheduled) ||
                        wtaSettingRequested(Strings.nativeBridgeCapsNotificationPersistent)) {
                        val available = web.notificationBridgeAvailable(enabled, scripts)
                        WtaSectionDivider()
                        WtaToggleRow(
                            title = Strings.nativeBridgeCapsNotificationScheduled,
                            checked = available && access.scheduled, enabled = editable && available,
                            onCheckedChange = { onAccessChange(access.copy(scheduled = it)) }
                        )
                        WtaSectionDivider()
                        WtaToggleRow(
                            title = Strings.nativeBridgeCapsNotificationPersistent,
                            checked = available && access.persistent, enabled = editable && available,
                            onCheckedChange = { onAccessChange(access.copy(persistent = it)) }
                        )
                    }
                    if (config.background || config.openLinks || wtaSettingRequested(Strings.advancedOptions)) {
                        WtaSectionDivider()
                        WtaChoiceRow(title = Strings.advancedOptions, value = "", enabled = active, isExpanded = expanded,
                            onClick = { onShowAdvancedChange(!expanded) })
                        AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
                            Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                                @Composable
                                fun field(label: String, value: String, multi: Boolean = false, secret: Boolean = false,
                                    available: Boolean = config.background,
                                    update: (String) -> NotificationExportConfig) {
                                    WtaTextField(value = value, label = label, enabled = active && available, singleLine = !multi,
                                        minLines = if (multi) 2 else 1, maxLines = if (multi) 4 else 1,
                                        visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation()
                                            else androidx.compose.ui.text.input.VisualTransformation.None,
                                        modifier = Modifier.fillMaxWidth().wtaSettingAnchor(label), onValueChange = { onConfigChange(update(it)) })
                                }
                                if (config.openLinks || wtaSettingRequested(Strings.notificationClickUrl)) {
                                    field(Strings.notificationClickUrl, config.clickUrl, available = config.openLinks) {
                                        config.copy(clickUrl = it)
                                    }
                                }
                                if (config.background || wtaSettingRequested(Strings.notificationWsUrl) ||
                                    wtaSettingRequested(Strings.notificationPollUrl)) {
                                    field(Strings.notificationWsUrl, config.wsUrl) { config.copy(wsUrl = it) }
                                    val socket = config.background && config.wsUrl.isNotBlank()
                                    if (wtaSettingChildrenVisible(Strings.notificationWsUrl, socket)) {
                                        field(Strings.notificationAuthToken, config.authToken, secret = true, available = socket) { config.copy(authToken = it) }
                                        field(Strings.notificationWsHeaders, config.wsHeaders, true, available = socket) { config.copy(wsHeaders = it) }
                                        field(Strings.notificationRegisterUrl, config.registerUrl, available = socket) { config.copy(registerUrl = it) }
                                        if (config.registerUrl.isNotBlank() || wtaSettingRequested(Strings.notificationRegisterHeaders)) {
                                            field(Strings.notificationRegisterHeaders, config.registerHeaders, true,
                                                available = socket && config.registerUrl.isNotBlank()) { config.copy(registerHeaders = it) }
                                        }
                                    }
                                    field(Strings.notificationPollUrl, config.pollUrl) { config.copy(pollUrl = it) }
                                    val polling = config.background && config.pollUrl.isNotBlank()
                                    if (wtaSettingChildrenVisible(Strings.notificationPollUrl, polling)) {
                                        PollingOptions(config, active && polling, onConfigChange)
                                        field(Strings.notificationPollHeaders, config.pollHeaders, true, available = polling) { config.copy(pollHeaders = it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollingOptions(config: NotificationExportConfig, enabled: Boolean, onConfigChange: (NotificationExportConfig) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    var customInterval by remember(config.pollIntervalMinutes) {
        mutableStateOf(config.pollIntervalMinutes !in POLL_INTERVAL_PRESETS)
    }
    var intervalInput by remember(config.pollIntervalMinutes) {
        mutableStateOf(config.pollIntervalMinutes.toString())
    }
    val parsedInterval = intervalInput.toIntOrNull()
    val intervalValid = parsedInterval != null && parsedInterval in 5..1440

    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
        Text(
            text = Strings.notificationPollInterval,
            modifier = Modifier.wtaSettingAnchor(Strings.notificationPollInterval),
            style = MaterialTheme.typography.labelMedium,
            color = primary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            POLL_INTERVAL_PRESETS.forEach { minutes ->
                WtaChip(
                    enabled = enabled,
                    selected = !customInterval && config.pollIntervalMinutes == minutes,
                    onClick = {
                        customInterval = false
                        onConfigChange(config.copy(pollIntervalMinutes = minutes))
                    },
                    label = Strings.screenAwakeTimeoutValue(minutes),
                    showSelectedCheck = false
                )
            }
            WtaChip(
                enabled = enabled,
                selected = customInterval,
                onClick = { customInterval = true },
                label = Strings.customOption,
                showSelectedCheck = false
            )
        }
        AnimatedVisibility(
            visible = customInterval,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            WtaTextField(
                value = intervalInput, enabled = enabled,
                onValueChange = { v ->
                    intervalInput = v.filter { it.isDigit() }
                    intervalInput.toIntOrNull()?.takeIf { it in 5..1440 }?.let {
                        onConfigChange(config.copy(pollIntervalMinutes = it))
                    }
                },
                label = Strings.notificationPollInterval,
                supportingText = if (!intervalValid) "5–1440" else Strings.notificationPollIntervalHint.ifDescriptionsShown(),
                isError = !intervalValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            Text(
                text = Strings.notificationPollMethod,
                modifier = Modifier.wtaSettingAnchor(Strings.notificationPollMethod),
                style = MaterialTheme.typography.bodyMedium
            )
            WtaChip(
                enabled = enabled,
                selected = config.pollMethod == "GET",
                onClick = { onConfigChange(config.copy(pollMethod = "GET")) },
                label = "GET",
                showSelectedCheck = false
            )
            WtaChip(
                enabled = enabled,
                selected = config.pollMethod == "POST",
                onClick = { onConfigChange(config.copy(pollMethod = "POST")) },
                label = "POST",
                showSelectedCheck = false
            )
        }

    }
}
