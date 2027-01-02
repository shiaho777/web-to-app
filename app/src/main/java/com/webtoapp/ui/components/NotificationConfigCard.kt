package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.NotificationExportConfig
import com.webtoapp.data.model.NotificationAccess
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.notificationAccess
import com.webtoapp.data.model.notificationBridgeAvailable
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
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
    val reveal = LocalWtaSettingReveal.current
    val endpoints = Strings.noticeEndpoints
    val requested = reveal?.contains(endpoints) == true
    if (requested) LaunchedEffect(reveal) { onShowAdvancedChange(true) }
    WtaSettingCard(modifier = modifier) {
        WtaToggleRow(
            title = title, icon = Icons.Outlined.Notifications,
            checked = enabled, enabled = editable, onCheckedChange = onEnabledChange
        )
        AnimatedVisibility(visible, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column {
                Column(
                    Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(top = WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    if (desktop) Strings.noticeHint.ifDescriptionsShown()?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val alerts = buildList {
                        add(WtaOption(Strings.smartSound, config.sound, Icons.AutoMirrored.Outlined.VolumeUp, Strings.noticeSound, active) {
                            onConfigChange(config.copy(sound = it))
                        })
                        if (!desktop) add(WtaOption(Strings.smartVibrate, config.vibration, Icons.Outlined.Vibration, Strings.noticeVibrate, active) {
                            onConfigChange(config.copy(vibration = it))
                        })
                        add(WtaOption(Strings.smartBadge, config.badge, Icons.Outlined.FiberManualRecord, Strings.noticeBadge, active) {
                            onConfigChange(config.copy(badge = it))
                        })
                    }
                    NoticeOptions(Strings.notificationAlerts, alerts, alerts.size)
                    NoticeOptions(
                        Strings.notificationDelivery,
                        listOf(
                            WtaOption(Strings.smartBackground, config.background, Icons.Outlined.CloudDownload, Strings.noticeReceive, active) {
                                onConfigChange(config.copy(background = it))
                            },
                            WtaOption(Strings.smartUnread, config.detectUnread, Icons.Outlined.MarkEmailUnread, Strings.noticeUnread, active) {
                                onConfigChange(config.copy(detectUnread = it))
                            },
                            WtaOption(Strings.smartLinks, config.openLinks, Icons.AutoMirrored.Outlined.OpenInNew, Strings.noticeOpen, active) {
                                onConfigChange(config.copy(openLinks = it))
                            }
                        ), 3
                    )
                    WtaReveal(web.enableNativeBridge || wtaSettingRequested(Strings.notificationWebAccess)) {
                        val access = web.notificationAccess
                        val available = web.notificationBridgeAvailable(enabled, scripts)
                        NoticeOptions(
                            Strings.notificationWebAccess,
                            listOf(
                                WtaOption(Strings.nativeBridgeCapsNotificationScheduled, available && access.scheduled,
                                    label = Strings.noticeSchedule, enabled = editable && available) {
                                    onAccessChange(access.copy(scheduled = it))
                                },
                                WtaOption(Strings.nativeBridgeCapsNotificationPersistent, available && access.persistent,
                                    label = Strings.noticePersist, enabled = editable && available) {
                                    onAccessChange(access.copy(persistent = it))
                                }
                            ), 2
                        )
                        if (!scripts || !web.enableNativeBridge) {
                            Text(Strings.noticeBridgeHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (config.background || config.openLinks || requested) {
                    val configured = buildList {
                        if (config.background && config.wsUrl.isNotBlank()) add(if (config.wsUrl.trim().startsWith("https://", true)) "SSE" else "WebSocket")
                        if (config.background && config.pollUrl.isNotBlank()) add(Strings.noticePolling)
                        if (config.openLinks && config.clickUrl.isNotBlank()) add(Strings.noticeTarget)
                    }
                    WtaSettingRow(
                        title = endpoints,
                        icon = Icons.Outlined.Tune,
                        showIconPlate = false,
                        titleStyle = MaterialTheme.typography.titleSmall,
                        enabled = active,
                        onClick = { onShowAdvancedChange(true) }
                    ) {
                        Text(configured.joinToString(" · ").ifBlank { Strings.defaultLabel },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false))
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
    if (showAdvanced && visible) {
        NotificationEndpoints(config, active, onConfigChange) { onShowAdvancedChange(false) }
    }
}

@Composable
private fun NoticeOptions(title: String, options: List<WtaOption>, columns: Int) {
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(title)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        WtaOptionGrid(options, columns)
    }
}

private enum class NoticePage { LIVE, POLL, TARGET }

private enum class NoticeDetails { AUTH, REGISTER }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationEndpoints(
    config: NotificationExportConfig,
    active: Boolean,
    change: (NotificationExportConfig) -> Unit,
    close: () -> Unit
) {
    val reveal = LocalWtaSettingReveal.current
    val requested = when {
        wtaSettingRequested(Strings.notificationClickUrl) -> NoticePage.TARGET
        wtaSettingRequested(Strings.notificationPollUrl) -> NoticePage.POLL
        wtaSettingRequested(Strings.notificationWsUrl) -> NoticePage.LIVE
        else -> null
    }
    val requestedDetails = when {
        wtaSettingRequested(Strings.notificationAuthToken) || wtaSettingRequested(Strings.notificationWsHeaders) -> NoticeDetails.AUTH
        wtaSettingRequested(Strings.notificationRegisterUrl) || wtaSettingRequested(Strings.notificationRegisterHeaders) -> NoticeDetails.REGISTER
        else -> null
    }
    var details by rememberSaveable { mutableStateOf(requestedDetails) }
    val pages = buildList {
        if (config.background || requested == NoticePage.LIVE) add(NoticePage.LIVE)
        if (config.background || requested == NoticePage.POLL) add(NoticePage.POLL)
        if (config.openLinks || requested == NoticePage.TARGET) add(NoticePage.TARGET)
    }
    if (pages.isEmpty()) {
        LaunchedEffect(Unit) { close() }
        return
    }
    var page by rememberSaveable { mutableStateOf(requested ?: when {
        config.background && config.wsUrl.isNotBlank() -> NoticePage.LIVE
        config.background && config.pollUrl.isNotBlank() -> NoticePage.POLL
        config.openLinks && config.clickUrl.isNotBlank() -> NoticePage.TARGET
        else -> pages.first()
    }) }
    LaunchedEffect(reveal) {
        if (requested != null) page = requested
        if (requestedDetails != null) details = requestedDetails
    }
    val selected = page.takeIf { it in pages } ?: pages.first()
    WtaWindowDialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.imePadding().padding(16.dp).widthIn(max = 520.dp).fillMaxWidth().wrapContentHeight(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Tune, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(WtaSpacing.Small))
                    Text(Strings.noticeEndpoints, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = close) { Text(Strings.done) }
                }
                if (pages.size > 1) {
                    Spacer(Modifier.height(WtaSpacing.Small))
                    WtaAdaptiveChoices(pages.map {
                        when (it) {
                            NoticePage.LIVE -> Strings.noticeLive
                            NoticePage.POLL -> Strings.noticePolling
                            NoticePage.TARGET -> Strings.noticeTarget
                        }
                    }, pages.indexOf(selected), true) { page = pages[it] }
                }
                val pageMotion = Modifier.wtaPageChange(selected, selected.ordinal)
                key(selected) {
                    Column(
                        pageMotion.weight(1f, fill = false).verticalScroll(rememberScrollState())
                            .padding(vertical = WtaSpacing.RowHorizontal),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        if (LocalShowDescriptions.current && selected != NoticePage.TARGET) {
                            Text(Strings.noticeSourcesHint, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        @Composable
                        fun field(label: String, value: String, placeholder: String, available: Boolean, multi: Boolean = false,
                            secret: Boolean = false, update: (String) -> NotificationExportConfig) {
                            WtaTextField(
                                value = value, label = label, enabled = active && available,
                                placeholder = placeholder, singleLine = !multi, minLines = if (multi) 2 else 1,
                                maxLines = if (multi) 4 else 1,
                                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                                keyboardOptions = KeyboardOptions(keyboardType = when {
                                    secret -> KeyboardType.Password
                                    multi -> KeyboardType.Text
                                    else -> KeyboardType.Uri
                                }),
                                modifier = Modifier.fillMaxWidth().wtaSettingAnchor(label),
                                onValueChange = { change(update(it)) }
                            )
                        }
                        when (selected) {
                            NoticePage.TARGET -> field(Strings.notificationClickUrl, config.clickUrl,
                                Strings.notificationClickUrlPlaceholder, config.openLinks) { config.copy(clickUrl = it) }
                            NoticePage.LIVE -> {
                                field(Strings.notificationWsUrl, config.wsUrl, Strings.notificationWsUrlPlaceholder, config.background) {
                                    config.copy(wsUrl = it)
                                }
                                val socket = config.background && config.wsUrl.isNotBlank()
                                WtaReveal(wtaSettingChildrenVisible(Strings.notificationWsUrl, socket), spacing = WtaSpacing.ContentGap) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                        NoticeDetails.entries.forEach { item ->
                                            val auth = item == NoticeDetails.AUTH
                                            val configured = if (auth) config.authToken.isNotBlank() || config.wsHeaders.isNotBlank()
                                                else config.registerUrl.isNotBlank()
                                            val title = if (auth) Strings.noticeAuth else Strings.noticeRegister
                                            WtaChip(
                                                label = if (configured) title + " · " + Strings.configured else title,
                                                leadingIcon = if (auth) Icons.Outlined.Key else Icons.Outlined.Link,
                                                selected = details == item, showSelectedCheck = false,
                                                onClick = { details = if (details == item) null else item }
                                            )
                                        }
                                    }
                                    when (details) {
                                        NoticeDetails.AUTH -> {
                                            field(Strings.notificationAuthToken, config.authToken, Strings.notificationAuthTokenPlaceholder,
                                                socket, secret = true) { config.copy(authToken = it) }
                                            field(Strings.notificationWsHeaders, config.wsHeaders, Strings.notificationWsHeadersPlaceholder,
                                                socket, multi = true) { config.copy(wsHeaders = it) }
                                        }
                                        NoticeDetails.REGISTER -> {
                                            field(Strings.notificationRegisterUrl, config.registerUrl, Strings.notificationRegisterUrlPlaceholder,
                                                socket) { config.copy(registerUrl = it) }
                                            WtaReveal(config.registerUrl.isNotBlank() || wtaSettingRequested(Strings.notificationRegisterHeaders)) {
                                                field(Strings.notificationRegisterHeaders, config.registerHeaders, Strings.notificationRegisterHeadersPlaceholder,
                                                    socket && config.registerUrl.isNotBlank(), multi = true) { config.copy(registerHeaders = it) }
                                            }
                                        }
                                        null -> Unit
                                    }
                                }
                            }
                            NoticePage.POLL -> {
                                field(Strings.notificationPollUrl, config.pollUrl, Strings.notificationPollUrlPlaceholder,
                                    config.background) { config.copy(pollUrl = it) }
                                val polling = config.background && config.pollUrl.isNotBlank()
                                WtaReveal(wtaSettingChildrenVisible(Strings.notificationPollUrl, polling), spacing = WtaSpacing.ContentGap) {
                                    PollingOptions(config, active && polling, change)
                                    field(Strings.notificationPollHeaders, config.pollHeaders, Strings.notificationPollHeadersPlaceholder,
                                        polling, multi = true) { config.copy(pollHeaders = it) }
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
    var customInterval by rememberSaveable { mutableStateOf(config.pollIntervalMinutes !in POLL_INTERVAL_PRESETS) }
    var intervalInput by rememberSaveable { mutableStateOf(config.pollIntervalMinutes.toString()) }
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
                        intervalInput = minutes.toString()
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

        WtaLabeledChoices(
            title = Strings.notificationPollMethod, labels = listOf("GET", "POST"),
            selected = if (config.pollMethod.equals("POST", true)) 1 else 0, enabled = enabled
        ) { onConfigChange(config.copy(pollMethod = if (it == 1) "POST" else "GET")) }
    }
}
