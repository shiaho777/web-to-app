package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.components.AutoRefreshCountdownChip
import com.webtoapp.ui.components.rememberAutoRefreshController
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.viewmodel.withBrowserToolbarEnabled

internal fun backPositionTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "返回按钮位置"
    AppLanguage.ENGLISH -> "Back button position"
    AppLanguage.ARABIC -> "موضع زر الرجوع"
    AppLanguage.PORTUGUESE -> "Posição do botão Voltar"
    AppLanguage.SPANISH -> "Posición del botón Atrás"
    AppLanguage.FRENCH -> "Position du bouton Retour"
    AppLanguage.GERMAN -> "Position der Zurück-Taste"
    AppLanguage.RUSSIAN -> "Положение кнопки «Назад»"
    AppLanguage.JAPANESE -> "戻るボタンの位置"
    AppLanguage.KOREAN -> "뒤로 가기 버튼 위치"
}

private fun floatingLabel(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "悬浮"
    AppLanguage.ENGLISH -> "Floating"
    AppLanguage.ARABIC -> "عائم"
    AppLanguage.PORTUGUESE -> "Flutuante"
    AppLanguage.SPANISH -> "Flotante"
    AppLanguage.FRENCH -> "Flottant"
    AppLanguage.GERMAN -> "Schwebend"
    AppLanguage.RUSSIAN -> "Плавающая"
    AppLanguage.JAPANESE -> "フローティング"
    AppLanguage.KOREAN -> "플로팅"
}

internal val BackButtonPosition.label: String
    get() = when (this) {
        BackButtonPosition.HIDDEN -> Strings.offlineDisabled
        BackButtonPosition.TOOLBAR -> Strings.browserToolbarLabel
        BackButtonPosition.FLOATING -> floatingLabel()
    }

@Composable
internal fun BrowserToolbarCard(web: WebViewConfig, editable: Boolean, change: (WebViewConfig) -> Unit) {
    WtaSettingCard { ToolbarRows(web, editable, change, compact = true) }
}

@Composable
internal fun BuildBrowserCard(
    web: WebViewConfig,
    editable: Boolean,
    desktop: Boolean,
    generated: Boolean,
    webMedia: Boolean = true,
    change: (WebViewConfig) -> Unit
) {
    val scripts = generated || web.javaScriptEnabled
    WtaSettingCard {
        BuildGroup(
            Strings.sectionWebEngine, Icons.Outlined.Language,
            enabled = editable, subtitle = if (desktop) null else Strings.sharedBrowserSettingsHint.ifDescriptionsShown()
        ) {
            BrowserContentRows(web, editable, change, generated)
            if (webMedia) {
                WtaToggleRow(
                    title = Strings.mediaAutoplayTitle,
                    subtitle = Strings.mediaAutoplayDesc.ifDescriptionsShown(),
                    checked = web.mediaAutoplayEnabled,
                    enabled = editable,
                    onCheckedChange = { change(web.copy(mediaAutoplayEnabled = it)) }
                )
            }
            BrowserDisplayRows(web, editable, change)
            WtaToggleRow(
                title = Strings.fullscreenMode, enabled = editable, checked = web.hideToolbar,
                onCheckedChange = { change(web.copy(hideToolbar = it)) }
            )
            AnimatedVisibility(
                visible = web.hideToolbar && (!desktop || scripts),
                enter = CardExpandTransition, exit = CardCollapseTransition
            ) {
                Column { FullscreenPaddingRows(web, editable && web.hideToolbar, change) }
            }
        }
        if (desktop && !scripts) return@WtaSettingCard
        BuildGroup(Strings.sectionNavigation, Icons.Outlined.TouchApp, enabled = editable) {
            ToolbarRows(web, editable, change)
            BackNavigationRows(web, editable, change, scripts)
            RefreshRows(web, editable, change)
        }
    }
}

@Composable
internal fun BrowserContentRows(
    web: WebViewConfig,
    editable: Boolean,
    change: (WebViewConfig) -> Unit,
    generated: Boolean = false
) {
    if (generated) {
        WtaToggleRow(
            title = Strings.domStorageSetting,
            subtitle = Strings.domStorageSettingHint.ifDescriptionsShown(),
            checked = web.domStorageEnabled, enabled = editable,
            onCheckedChange = { change(web.copy(domStorageEnabled = it)) }
        )
        return
    }
    WtaOptionGrid(
        listOf(
            WtaOption("JavaScript", web.javaScriptEnabled, enabled = editable) {
                change(web.copy(javaScriptEnabled = it))
            },
            WtaOption(Strings.domStorageSetting, web.domStorageEnabled, enabled = editable) {
                change(web.copy(domStorageEnabled = it))
            }
        ), 2, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
    )
}

@Composable
private fun BackPositionChoices(
    web: WebViewConfig, editable: Boolean, change: (WebViewConfig) -> Unit, modifier: Modifier = Modifier
) {
    WtaLabeledChoices(
        backPositionTitle(), BackButtonPosition.entries.map { it.label }, web.backButtonPosition.ordinal,
        modifier = modifier.padding(vertical = WtaSpacing.Tiny), enabled = editable
    ) { change(web.withBackButtonPosition(BackButtonPosition.entries[it])) }
}

@Composable
private fun ToolbarRows(web: WebViewConfig, editable: Boolean, change: (WebViewConfig) -> Unit, compact: Boolean = false) {
    val enabled = web.browserToolbarEnabled && web.hasToolbarControls
    WtaToggleRow(
        icon = Icons.Outlined.WebAsset,
        title = Strings.browserToolbarLabel,
        checked = enabled, enabled = editable,
        onCheckedChange = { change(web.withBrowserToolbarEnabled(it)) }
    )
    if (!compact) BackPositionChoices(web, editable, change, Modifier.padding(horizontal = WtaSpacing.RowHorizontal))
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.browserToolbarLabel, enabled),
        enter = CardExpandTransition,
        exit = CardCollapseTransition
    ) {
        fun item(title: String, label: String, icon: ImageVector, checked: Boolean, update: (Boolean) -> WebViewConfig) =
            WtaOption(title, checked, icon, label, enabled && editable) {
                val next = update(it)
                change(if (next.hasToolbarControls) next else next.copy(browserToolbarEnabled = false))
            }
        Column(
            Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.RowHorizontal),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            if (compact) BackPositionChoices(web, editable, change)
            if (enabled) BrowserToolbarSample(web)
            WtaOptionGrid(
                listOf(
                    item(Strings.toolbarShowTitleLabel, Strings.editorPageTitle, Icons.Outlined.Title, web.toolbarShowTitle) { web.copy(toolbarShowTitle = it) },
                    item(Strings.toolbarShowUrlLabel, Strings.editorPageUrl, Icons.Outlined.Link, web.toolbarShowUrl) { web.copy(toolbarShowUrl = it) },
                    item(Strings.toolbarShowForwardLabel, Strings.goForward, Icons.AutoMirrored.Outlined.ArrowForward, web.toolbarShowForward) { web.copy(toolbarShowForward = it) },
                    item(Strings.toolbarShowRefreshLabel, Strings.refresh, Icons.Outlined.Refresh, web.toolbarShowRefresh) { web.copy(toolbarShowRefresh = it) },
                    item(Strings.toolbarShowConsoleLabel, Strings.console, Icons.Outlined.Terminal, web.toolbarShowConsole) { web.copy(toolbarShowConsole = it) },
                    item(Strings.toolbarShowFindLabel, Strings.editorFindText, Icons.Outlined.Search, web.toolbarShowFind) { web.copy(toolbarShowFind = it) }
                ), 3
            )
        }
    }
}

@Composable
internal fun BackNavigationRows(
    web: WebViewConfig,
    enabled: Boolean,
    change: (WebViewConfig) -> Unit,
    scripts: Boolean = web.javaScriptEnabled
) {
    val behavior = backBehavior(web.backButtonBehavior, scripts)
    val canPreserve = scripts && behavior != WebViewConfig.BACK_EXIT
    BrowserPolicyRow(
        Strings.backButtonBehaviorLabel, behavior, listOf(
            WebViewConfig.BACK_GO_BACK to Strings.backButtonGoBack,
            WebViewConfig.BACK_GO_BACK_EXIT to Strings.backButtonExitAtRoot,
            WebViewConfig.BACK_EXIT to Strings.backButtonExitApp,
            WebViewConfig.BACK_JS to Strings.backButtonRunJs
        ), enabled,
        description = when (behavior) {
            WebViewConfig.BACK_GO_BACK_EXIT -> Strings.backRootHint
            WebViewConfig.BACK_EXIT -> Strings.backExitHint
            WebViewConfig.BACK_JS -> Strings.backScriptHint
            else -> Strings.backButtonBehaviorHint
        },
        optionEnabled = { it != WebViewConfig.BACK_JS || scripts }
    ) { change(web.copy(backButtonBehavior = it)) }
    WtaToggleRow(
        title = Strings.backStatePreservationTitle,
        subtitle = Strings.backStatePreservationDesc.ifDescriptionsShown(),
        enabled = enabled && canPreserve,
        checked = canPreserve && web.enableBackStatePreservation,
        onCheckedChange = { change(web.copy(enableBackStatePreservation = it)) }
    )
}

@Composable
internal fun RefreshRows(
    web: WebViewConfig,
    enabled: Boolean,
    change: (WebViewConfig) -> Unit,
    showOverscroll: Boolean = false
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        val options = buildList {
            add(WtaOption(Strings.swipeRefreshSetting, web.swipeRefreshEnabled, Icons.Outlined.SwipeDown, enabled = enabled) {
                change(web.copy(swipeRefreshEnabled = it))
            })
            add(WtaOption(Strings.autoRefreshSettingLabel, web.autoRefreshEnabled, Icons.Outlined.Autorenew, enabled = enabled) {
                change(web.copy(autoRefreshEnabled = it))
            })
            if (showOverscroll) {
                add(WtaOption(Strings.overscrollEffectSetting, web.overscrollEffectEnabled, Icons.Outlined.SwapVert, enabled = enabled) {
                    change(web.copy(overscrollEffectEnabled = it))
                })
            }
        }
        WtaOptionGrid(options, options.size)
        if (showOverscroll && web.overscrollEffectEnabled) {
            Strings.overscrollEffectSettingHint.ifDescriptionsShown()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.swipeRefreshSetting, web.swipeRefreshEnabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            val zones = listOf(SwipeRefreshZone.TOP_EDGE, SwipeRefreshZone.ANYWHERE)
            WtaLabeledChoices(
                Strings.swipeRefreshZoneLabel, listOf(Strings.editorTopEdge, Strings.editorTopAnywhere),
                zones.indexOf(web.swipeRefreshZone), enabled = enabled && web.swipeRefreshEnabled
            ) { change(web.copy(swipeRefreshZone = zones[it])) }
        }
    }
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.autoRefreshSettingLabel, web.autoRefreshEnabled),
        enter = CardExpandTransition, exit = CardCollapseTransition
    ) {
        Column {
            val active = enabled && web.autoRefreshEnabled
            WtaSliderRow(
                title = Strings.autoRefreshIntervalLabel,
                value = web.refreshIntervalSeconds.toFloat(),
                onValueChange = { change(web.copy(autoRefreshIntervalSec = it.toInt())) },
                valueLabel = Strings.autoRefreshIntervalValue(web.refreshIntervalSeconds),
                valueRange = 5f..600f, enabled = active,
                presets = listOf(30, 60, 120, 300).map { Strings.autoRefreshIntervalValue(it) to it.toFloat() }
            )
            WtaToggleRow(
                title = Strings.autoRefreshShowCountdownLabel,
                subtitle = Strings.autoRefreshShowCountdownDesc.ifDescriptionsShown(),
                checked = web.autoRefreshEnabled && web.autoRefreshShowCountdown, enabled = active,
                onCheckedChange = { change(web.copy(autoRefreshShowCountdown = it)) }
            )
            val timer = rememberAutoRefreshController(
                enabled = active && web.autoRefreshShowCountdown,
                intervalSec = web.refreshIntervalSeconds,
                sessionKey = Unit,
                onReload = {}
            )
            if (timer != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(Strings.preview, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AutoRefreshCountdownChip(timer.remainingSeconds.collectAsState().value, { timer.pauseBriefly() },
                        intervalSeconds = web.refreshIntervalSeconds)
                }
            }
        }
    }
}
