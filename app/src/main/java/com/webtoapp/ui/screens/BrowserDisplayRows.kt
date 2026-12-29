package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.formatPageZoom
import com.webtoapp.core.webview.supportedTextZoom
import com.webtoapp.data.model.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.components.WebTextSizeDialog
import com.webtoapp.ui.components.ZoomPresetsDialog
import com.webtoapp.ui.components.withPageZoom
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown

internal fun pageLayoutTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "页面布局"
    AppLanguage.ENGLISH -> "Page layout"
    AppLanguage.ARABIC -> "تخطيط الصفحة"
    AppLanguage.PORTUGUESE -> "Layout da página"
    AppLanguage.SPANISH -> "Diseño de página"
    AppLanguage.FRENCH -> "Mise en page"
    AppLanguage.GERMAN -> "Seitenlayout"
    AppLanguage.RUSSIAN -> "Макет страницы"
    AppLanguage.JAPANESE -> "ページレイアウト"
    AppLanguage.KOREAN -> "페이지 레이아웃"
}

internal fun manualZoomTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "允许手动缩放"
    AppLanguage.ENGLISH -> "Allow manual zoom"
    AppLanguage.ARABIC -> "السماح بالتكبير اليدوي"
    AppLanguage.PORTUGUESE -> "Permitir zoom manual"
    AppLanguage.SPANISH -> "Permitir zoom manual"
    AppLanguage.FRENCH -> "Autoriser le zoom manuel"
    AppLanguage.GERMAN -> "Manuelles Zoomen erlauben"
    AppLanguage.RUSSIAN -> "Разрешить ручное масштабирование"
    AppLanguage.JAPANESE -> "手動ズームを許可"
    AppLanguage.KOREAN -> "수동 확대 및 축소 허용"
}

internal val WebViewConfig.layoutLabel: String
    get() = when {
        pageScale != 10000 -> formatPageZoom(pageScale) + "%"
        viewportMode == ViewportMode.CUSTOM -> "${fixedViewportWidth} px"
        viewportMode == ViewportMode.DESKTOP -> Strings.viewportModeDesktop
        viewportMode == ViewportMode.FIT_SCREEN -> Strings.viewportModeFitScreen
        else -> Strings.viewportModeDefault
    }

private enum class DisplayDialog { SCALE, WIDTH, TEXT }

@Composable
internal fun BrowserDisplayRows(
    web: WebViewConfig,
    enabled: Boolean,
    change: (WebViewConfig) -> Unit
) {
    var expanded by rememberWtaSettingExpansion(pageLayoutTitle())
    var dialog by rememberSaveable { mutableStateOf<DisplayDialog?>(null) }
    val scale = web.pageScale
    val text = supportedTextZoom(web.textZoomPercent)
    WtaChoiceRow(
        title = pageLayoutTitle(), value = web.layoutLabel, enabled = enabled,
        isExpanded = expanded, onClick = { expanded = !expanded }
    )
    AnimatedVisibility(visible = expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            listOf(
                ViewportMode.DEFAULT to Strings.viewportModeDefault,
                ViewportMode.FIT_SCREEN to Strings.viewportModeFitScreen,
                ViewportMode.DESKTOP to Strings.viewportModeDesktop
            ).forEach { (mode, title) ->
                WtaSelectableRow(
                    title = title, selected = scale == 10000 && web.viewportMode == mode,
                    modifier = Modifier.wtaSettingAnchor(title), enabled = enabled,
                    onClick = { change(web.withViewport(mode)) }
                )
            }
            WtaSelectableRow(
                title = Strings.viewportCustomWidth, modifier = Modifier.wtaSettingAnchor(Strings.viewportCustomWidth),
                selected = web.activeViewport == ViewportMode.CUSTOM, enabled = enabled,
                subtitle = if (web.activeViewport == ViewportMode.CUSTOM) web.layoutLabel else Strings.viewportCustomWidthHint.ifDescriptionsShown(),
                onClick = { dialog = DisplayDialog.WIDTH }
            )
            WtaSelectableRow(
                title = Strings.pageZoomSettingLabel, modifier = Modifier.wtaSettingAnchor(Strings.pageZoomSettingLabel),
                selected = scale != 10000, enabled = enabled,
                subtitle = if (scale != 10000) web.layoutLabel else Strings.pageZoomRangeHint.ifDescriptionsShown(),
                onClick = { dialog = DisplayDialog.SCALE }
            )
        }
    }
    WtaSectionDivider()
    WtaToggleRow(
        title = manualZoomTitle(), checked = web.zoomEnabled, enabled = enabled,
        onCheckedChange = { change(web.copy(zoomEnabled = it)) }
    )
    WtaSectionDivider()
    WtaChoiceRow(
        title = Strings.webTextSize, subtitle = Strings.webTextSizeHint.ifDescriptionsShown(),
        value = text?.let { "$it%" } ?: Strings.previewValueDefault,
        enabled = enabled, onClick = { dialog = DisplayDialog.TEXT }
    )
    if (enabled) when (dialog) {
        DisplayDialog.SCALE -> ZoomPresetsDialog(scale, { change(web.withPageZoom(it)) }, { dialog = null })
        DisplayDialog.TEXT -> WebTextSizeDialog(
            currentZoom = text, onSelect = { change(web.copy(textZoomPercent = it)) }, onDismiss = { dialog = null }
        )
        DisplayDialog.WIDTH -> WidthDialog(
            current = web.fixedViewportWidth ?: desktopViewportWidth,
            select = { change(web.withViewport(ViewportMode.CUSTOM, it)) },
            dismiss = { dialog = null }
        )
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WidthDialog(current: Int, select: (Int) -> Unit, dismiss: () -> Unit) {
    var input by rememberSaveable(current) { mutableStateOf(current.toString()) }
    val width = input.toIntOrNull()?.takeIf { it in viewportWidths }
    fun accept(value: Int) {
        select(value)
        dismiss()
    }
    WtaAlertDialog(
        onDismissRequest = dismiss,
        title = Strings.viewportCustomWidth,
        content = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    listOf(320, 375, 414, 768, 980, 1024, 1280, 1920).forEach { value ->
                        WtaChip(selected = width == value, label = "$value px", onClick = { accept(value) })
                    }
                }
                WtaTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(Strings.viewportCustomWidth) }, suffix = { Text("px") },
                    isError = width == null,
                    supportingText = if (width == null || LocalShowDescriptions.current) {
                        { Text(Strings.viewportCustomWidthHint) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { width?.let(::accept) })
                )
            }
        },
        confirmButton = {
            TextButton(enabled = width != null, onClick = { width?.let(::accept) }) { Text(Strings.confirm) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(Strings.cancel) } }
    )
}

@Composable
internal fun FullscreenPaddingRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val individual = web.individualPadding
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.fullscreenPaddingPerSide, checked = individual, enabled = enabled,
        subtitle = Strings.fullscreenContentPaddingHint.ifDescriptionsShown(),
        onCheckedChange = { change(web.withPaddingMode(it)) }
    )
    @Composable
    fun slider(title: String, dp: Int, active: Boolean, update: (Int) -> WebViewConfig) {
        WtaSectionDivider()
        val value = dp.coerceIn(0, 48)
        WtaSliderRow(
            title = title, value = value.toFloat(), enabled = enabled && active,
            valueLabel = "${value}dp", valueRange = 0f..48f,
            presets = if (active && !individual) listOf(0, 8, 16, 24).map { "${it}dp" to it.toFloat() } else null,
            onValueChange = { change(update(it.toInt())) }
        )
    }
    if (!individual || wtaSettingRequested(Strings.fullscreenContentPadding)) {
        slider(Strings.fullscreenContentPadding, web.fullscreenContentPaddingDp, !individual) {
            web.copy(fullscreenContentPaddingDp = it)
        }
    }
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.fullscreenPaddingPerSide, individual),
        enter = CardExpandTransition, exit = CardCollapseTransition
    ) {
        Column {
            slider(Strings.paddingSideTop, web.fullscreenPadTop, individual) { web.copy(fullscreenContentPaddingTopDp = it) }
            slider(Strings.paddingSideBottom, web.fullscreenPadBottom, individual) { web.copy(fullscreenContentPaddingBottomDp = it) }
            slider(Strings.paddingSideLeft, web.fullscreenPadStart, individual) { web.copy(fullscreenContentPaddingStartDp = it) }
            slider(Strings.paddingSideRight, web.fullscreenPadEnd, individual) { web.copy(fullscreenContentPaddingEndDp = it) }
        }
    }
}
