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
    modifier: Modifier = Modifier,
    desktop: Boolean = false,
    bridgeSettings: (@Composable () -> Unit)? = null,
) {
    val title = Strings.notificationConfigTitle
    val visible = wtaSettingChildrenVisible(title, enabled)
    val expanded = wtaSettingChildrenVisible(Strings.advancedOptions, showAdvanced)
    WtaSettingCard(modifier = modifier) {
        Column {
            WtaToggleRow(title = title, icon = Icons.Outlined.Notifications,
                subtitle = Strings.smartHint.ifDescriptionsShown(), checked = enabled, onCheckedChange = onEnabledChange)
            AnimatedVisibility(visible = visible, enter = CardExpandTransition, exit = CardCollapseTransition) {
                Column {
                    @Composable
                    fun toggle(label: String, value: Boolean, update: (Boolean) -> NotificationExportConfig) {
                        WtaSectionDivider()
                        WtaToggleRow(title = label, checked = value, onCheckedChange = { onConfigChange(update(it)) })
                    }
                    toggle(Strings.smartBackground, config.background) { config.copy(background = it) }
                    toggle(Strings.smartUnread, config.detectUnread) { config.copy(detectUnread = it) }
                    toggle(Strings.smartSound, config.sound) { config.copy(sound = it) }
                    if (!desktop) toggle(Strings.smartVibrate, config.vibration) { config.copy(vibration = it) }
                    toggle(Strings.smartBadge, config.badge) { config.copy(badge = it) }
                    toggle(Strings.smartLinks, config.openLinks) { config.copy(openLinks = it) }
                    bridgeSettings?.invoke()
                    WtaSectionDivider()
                    WtaChoiceRow(title = Strings.advancedOptions, value = "", isExpanded = expanded,
                        onClick = { onShowAdvancedChange(!expanded) })
                    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
                        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                            @Composable
                            fun field(label: String, value: String, multi: Boolean = false, secret: Boolean = false,
                                update: (String) -> NotificationExportConfig) {
                                WtaTextField(value = value, label = label, singleLine = !multi,
                                    minLines = if (multi) 2 else 1, maxLines = if (multi) 4 else 1,
                                    visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation()
                                        else androidx.compose.ui.text.input.VisualTransformation.None,
                                    modifier = Modifier.fillMaxWidth(), onValueChange = { onConfigChange(update(it)) })
                            }
                            field(Strings.notificationClickUrl, config.clickUrl) { config.copy(clickUrl = it) }
                            field(Strings.notificationWsUrl, config.wsUrl) { config.copy(wsUrl = it) }
                            if (wtaSettingChildrenVisible(Strings.notificationWsUrl, config.wsUrl.isNotBlank())) {
                                field(Strings.notificationAuthToken, config.authToken, secret = true) { config.copy(authToken = it) }
                                field(Strings.notificationWsHeaders, config.wsHeaders, true) { config.copy(wsHeaders = it) }
                                field(Strings.notificationRegisterUrl, config.registerUrl) { config.copy(registerUrl = it) }
                                field(Strings.notificationRegisterHeaders, config.registerHeaders, true) { config.copy(registerHeaders = it) }
                            }
                            field(Strings.notificationPollUrl, config.pollUrl) { config.copy(pollUrl = it) }
                            if (wtaSettingChildrenVisible(Strings.notificationPollUrl, config.pollUrl.isNotBlank())) {
                                PollingOptions(config, onConfigChange)
                                field(Strings.notificationPollHeaders, config.pollHeaders, true) { config.copy(pollHeaders = it) }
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
private fun PollingOptions(config: NotificationExportConfig, onConfigChange: (NotificationExportConfig) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    var customInterval by remember(config.pollIntervalMinutes) {
        mutableStateOf(config.pollIntervalMinutes !in POLL_INTERVAL_PRESETS)
    }
    var intervalInput by remember(config.pollIntervalMinutes) {
        mutableStateOf(config.pollIntervalMinutes.toString())
    }
    val parsedInterval = intervalInput.toIntOrNull()
    val intervalValid = parsedInterval == null || parsedInterval >= 5

    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
        Text(
            text = Strings.notificationPollInterval,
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
                value = intervalInput,
                onValueChange = { v ->
                    intervalInput = v.filter { it.isDigit() }
                    intervalInput.toIntOrNull()?.takeIf { it >= 5 }?.let {
                        onConfigChange(config.copy(pollIntervalMinutes = it))
                    }
                },
                label = Strings.notificationPollInterval,
                supportingText = Strings.notificationPollIntervalHint.ifDescriptionsShown(),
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
                style = MaterialTheme.typography.bodyMedium
            )
            WtaChip(
                selected = config.pollMethod == "GET",
                onClick = { onConfigChange(config.copy(pollMethod = "GET")) },
                label = "GET",
                showSelectedCheck = false
            )
            WtaChip(
                selected = config.pollMethod == "POST",
                onClick = { onConfigChange(config.copy(pollMethod = "POST")) },
                label = "POST",
                showSelectedCheck = false
            )
        }

    }
}
