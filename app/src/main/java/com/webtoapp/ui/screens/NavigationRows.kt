package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WebAsset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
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

private fun sharedBrowserHint(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "这里的设置会自动保存到项目，Android 和桌面应用共用。"
    AppLanguage.ENGLISH -> "These settings are saved to your project and shared by Android and desktop apps."
    AppLanguage.ARABIC -> "تُحفظ هذه الإعدادات تلقائيًا في المشروع وتُستخدم في تطبيقات Android وسطح المكتب."
    AppLanguage.PORTUGUESE -> "Estas opções são salvas automaticamente no projeto e valem para Android e desktop."
    AppLanguage.SPANISH -> "Estos ajustes se guardan en el proyecto y se usan en Android y en el escritorio."
    AppLanguage.FRENCH -> "Ces réglages sont enregistrés dans le projet et partagés entre Android et les applications de bureau."
    AppLanguage.GERMAN -> "Diese Einstellungen werden im Projekt gespeichert und gelten für Android und Desktop-Apps."
    AppLanguage.RUSSIAN -> "Эти настройки сохраняются в проекте и действуют на Android и компьютерах."
    AppLanguage.JAPANESE -> "設定はプロジェクトに自動保存され、Android 版とデスクトップ版で共有されます。"
    AppLanguage.KOREAN -> "이 설정은 프로젝트에 자동 저장되며 Android 앱과 데스크톱 앱에 함께 적용됩니다."
}

@Composable
internal fun BrowserToolbarCard(web: WebViewConfig, editable: Boolean, change: (WebViewConfig) -> Unit) {
    WtaSettingCard { ToolbarRows(web, editable, change) }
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
        WtaSection(
            title = Strings.sectionWebEngine,
            description = sharedBrowserHint().ifDescriptionsShown(),
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            Column(Modifier.fillMaxWidth()) {
                BrowserContentRows(web, editable, change, generated)
                WtaSectionDivider()
                if (webMedia) {
                    WtaToggleRow(
                        title = Strings.mediaAutoplayTitle,
                        subtitle = Strings.mediaAutoplayDesc.ifDescriptionsShown(),
                        checked = web.mediaAutoplayEnabled,
                        enabled = editable,
                        onCheckedChange = { change(web.copy(mediaAutoplayEnabled = it)) }
                    )
                    WtaSectionDivider()
                }
                BrowserDisplayRows(web, editable, change)
                WtaSectionDivider()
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
        }
        if (desktop && !scripts) return@WtaSettingCard
        WtaSectionDivider()
        WtaSection(
            title = Strings.sectionNavigation,
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            Column(Modifier.fillMaxWidth()) {
                ToolbarRows(web, editable, change)
                WtaSectionDivider()
                BackNavigationRows(web, editable, change, scripts)
                WtaSectionDivider()
                RefreshRows(web, editable, change)
            }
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
    if (!generated) {
        WtaToggleRow(
            title = "JavaScript", subtitle = Strings.enableJavaScript.ifDescriptionsShown(),
            checked = web.javaScriptEnabled, enabled = editable,
            onCheckedChange = { change(web.copy(javaScriptEnabled = it)) }
        )
        WtaSectionDivider()
    }
    WtaToggleRow(
        title = Strings.domStorageSetting,
        subtitle = Strings.domStorageSettingHint.ifDescriptionsShown(),
        checked = web.domStorageEnabled, enabled = editable,
        onCheckedChange = { change(web.copy(domStorageEnabled = it)) }
    )
}

@Composable
private fun ToolbarRows(web: WebViewConfig, editable: Boolean, change: (WebViewConfig) -> Unit) {
    val enabled = web.browserToolbarEnabled && web.hasToolbarControls
    WtaToggleRow(
        icon = Icons.Outlined.WebAsset,
        title = Strings.browserToolbarLabel,
        checked = enabled, enabled = editable,
        onCheckedChange = { change(web.withBrowserToolbarEnabled(it)) }
    )
    WtaSectionDivider()
    BrowserPolicyRow(
        backPositionTitle(), web.backButtonPosition,
        BackButtonPosition.entries.map { it to it.label }, editable
    ) { change(web.withBackButtonPosition(it)) }
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.browserToolbarLabel, enabled),
        enter = CardExpandTransition,
        exit = CardCollapseTransition
    ) {
        Column {
            @Composable
            fun item(label: String, checked: Boolean, hint: String? = null, update: (Boolean) -> WebViewConfig) {
                WtaSectionDivider()
                WtaToggleRow(
                    title = label, checked = checked, enabled = enabled && editable,
                    subtitle = hint.ifDescriptionsShown(),
                    onCheckedChange = {
                        val next = update(it)
                        change(if (next.hasToolbarControls) next else next.copy(browserToolbarEnabled = false))
                    }
                )
            }
            item(Strings.toolbarShowTitleLabel, web.toolbarShowTitle, Strings.toolbarShowTitleHint) { web.copy(toolbarShowTitle = it) }
            item(Strings.toolbarShowUrlLabel, web.toolbarShowUrl, Strings.toolbarShowUrlHint) { web.copy(toolbarShowUrl = it) }
            item(Strings.toolbarShowForwardLabel, web.toolbarShowForward) { web.copy(toolbarShowForward = it) }
            item(Strings.toolbarShowRefreshLabel, web.toolbarShowRefresh) { web.copy(toolbarShowRefresh = it) }
            item(Strings.toolbarShowConsoleLabel, web.toolbarShowConsole) { web.copy(toolbarShowConsole = it) }
            item(Strings.toolbarShowFindLabel, web.toolbarShowFind) { web.copy(toolbarShowFind = it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackNavigationRows(
    web: WebViewConfig,
    enabled: Boolean,
    change: (WebViewConfig) -> Unit,
    scripts: Boolean = web.javaScriptEnabled
) {
    val behavior = backBehavior(web.backButtonBehavior, scripts)
    val canPreserve = scripts && behavior != WebViewConfig.BACK_EXIT
    Column(
        Modifier.fillMaxWidth().wtaSettingAnchor(Strings.backButtonBehaviorLabel)
            .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        Text(Strings.backButtonBehaviorLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            listOf(
                WebViewConfig.BACK_GO_BACK to Strings.backButtonGoBack,
                WebViewConfig.BACK_GO_BACK_EXIT to Strings.backButtonExitAtRoot,
                WebViewConfig.BACK_EXIT to Strings.backButtonExitApp,
                WebViewConfig.BACK_JS to Strings.backButtonRunJs
            ).forEach { (value, label) ->
                WtaChip(
                    selected = value == behavior, label = label, showSelectedCheck = false,
                    enabled = enabled && (value != WebViewConfig.BACK_JS || scripts),
                    onClick = { change(web.copy(backButtonBehavior = value)) }
                )
            }
        }
        Strings.backButtonBehaviorHint.ifDescriptionsShown()?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.backStatePreservationTitle,
        subtitle = Strings.backStatePreservationDesc.ifDescriptionsShown(),
        enabled = enabled && canPreserve,
        checked = canPreserve && web.enableBackStatePreservation,
        onCheckedChange = { change(web.copy(enableBackStatePreservation = it)) }
    )
}

@Composable
internal fun RefreshRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    WtaToggleRow(
        title = Strings.swipeRefreshSetting, checked = web.swipeRefreshEnabled, enabled = enabled,
        onCheckedChange = { change(web.copy(swipeRefreshEnabled = it)) }
    )
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.swipeRefreshSetting, web.swipeRefreshEnabled),
        enter = CardExpandTransition, exit = CardCollapseTransition
    ) {
        Column(
            Modifier.fillMaxWidth().wtaSettingAnchor(Strings.swipeRefreshZoneLabel)
                .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            Text(Strings.swipeRefreshZoneLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            listOf(
                SwipeRefreshZone.TOP_EDGE to Strings.swipeRefreshZoneTopEdge,
                SwipeRefreshZone.ANYWHERE to Strings.swipeRefreshZoneAnywhere
            ).forEach { (zone, label) ->
                WtaSelectableRow(
                    title = label, selected = web.swipeRefreshZone == zone,
                    enabled = enabled && web.swipeRefreshEnabled,
                    onClick = { change(web.copy(swipeRefreshZone = zone)) }
                )
            }
        }
    }
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.autoRefreshSettingLabel, checked = web.autoRefreshEnabled, enabled = enabled,
        onCheckedChange = { change(web.copy(autoRefreshEnabled = it)) }
    )
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.autoRefreshSettingLabel, web.autoRefreshEnabled),
        enter = CardExpandTransition, exit = CardCollapseTransition
    ) {
        Column {
            val active = enabled && web.autoRefreshEnabled
            WtaSectionDivider()
            WtaSliderRow(
                title = Strings.autoRefreshIntervalLabel,
                value = web.refreshIntervalSeconds.toFloat(),
                onValueChange = { change(web.copy(autoRefreshIntervalSec = it.toInt())) },
                valueLabel = Strings.autoRefreshIntervalValue(web.refreshIntervalSeconds),
                valueRange = 5f..600f, enabled = active,
                presets = listOf(30, 60, 120, 300).map { Strings.autoRefreshIntervalValue(it) to it.toFloat() }
            )
            WtaSectionDivider()
            WtaToggleRow(
                title = Strings.autoRefreshShowCountdownLabel,
                subtitle = Strings.autoRefreshShowCountdownDesc.ifDescriptionsShown(),
                checked = web.autoRefreshEnabled && web.autoRefreshShowCountdown, enabled = active,
                onCheckedChange = { change(web.copy(autoRefreshShowCountdown = it)) }
            )
        }
    }
}
