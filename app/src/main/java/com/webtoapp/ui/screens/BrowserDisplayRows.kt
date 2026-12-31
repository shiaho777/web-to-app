package com.webtoapp.ui.screens

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.formatPageZoom
import com.webtoapp.core.webview.pageZoomRange
import com.webtoapp.core.webview.supportedTextZoom
import com.webtoapp.data.model.*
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
    var dialog by rememberSaveable { mutableStateOf<DisplayDialog?>(null) }
    val scale = web.pageScale
    val text = supportedTextZoom(web.textZoomPercent)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
            .wtaSettingAnchor(pageLayoutTitle()).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Text(Strings.viewportModeTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (web.activeViewport == ViewportMode.DESKTOP) {
                Text("$desktopViewportWidth px", style = MaterialTheme.typography.labelLarge)
            }
        }
        val presets = listOf(
            Pair(ViewportMode.DEFAULT, Strings.viewportModeDefault),
            Pair(ViewportMode.FIT_SCREEN, Strings.viewportModeFitScreen),
            Pair(ViewportMode.DESKTOP, Strings.viewportModeDesktop)
        )
        val selected = presets.indexOfFirst { scale == 10000 && it.first == web.viewportMode }
        if (selected >= 0) {
            WtaCategoryTabs(presets.map { it.second }, selected, embedded = true, enabled = enabled) {
                change(web.withViewport(presets[it].first))
            }
        } else {
            WtaAdaptiveChoices(presets.map { it.second }, selected, enabled) { change(web.withViewport(presets[it].first)) }
        }
        if (web.activeViewport == ViewportMode.FIT_SCREEN && LocalShowDescriptions.current) {
            Text(Strings.viewportFitHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val custom = web.activeViewport == ViewportMode.CUSTOM
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { dialog = DisplayDialog.WIDTH }, enabled = enabled,
                modifier = Modifier.wtaSettingAnchor(Strings.viewportCustomWidth)) {
                Text(if (custom) Strings.viewportCustomWidth + " · " + web.layoutLabel else Strings.viewportCustomWidth)
            }
            TextButton(onClick = { dialog = DisplayDialog.SCALE }, enabled = enabled,
                modifier = Modifier.wtaSettingAnchor(Strings.pageZoomSettingLabel)) {
                Text(if (scale != 10000) Strings.pageZoomSettingLabel + " · " + web.layoutLabel else Strings.pageZoomSettingLabel)
            }
        }
    }
    WtaToggleRow(
        title = manualZoomTitle(), checked = web.zoomEnabled, enabled = enabled,
        onCheckedChange = { change(web.copy(zoomEnabled = it)) }
    )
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
    val edges = listOf(Strings.paddingSideTop, Strings.paddingSideBottom, Strings.paddingSideLeft, Strings.paddingSideRight)
    val values = listOf(web.fullscreenPadTop, web.fullscreenPadBottom, web.fullscreenPadStart, web.fullscreenPadEnd)
    val reveal = LocalWtaSettingReveal.current
    var selected by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(reveal) {
        val index = edges.indexOfFirst { reveal?.contains(it) == true }
        if (index >= 0) selected = index
    }
    val separate = wtaSettingChildrenVisible(Strings.fullscreenPaddingPerSide, individual)
    val value = (if (separate) values[selected] else web.fullscreenContentPaddingDp).coerceIn(0, 48)
    val editable = enabled && separate == individual
    fun update(next: Int) {
        if (editable) change(when {
            !separate -> web.copy(fullscreenContentPaddingDp = next)
            selected == 0 -> web.copy(fullscreenContentPaddingTopDp = next)
            selected == 1 -> web.copy(fullscreenContentPaddingBottomDp = next)
            selected == 2 -> web.copy(fullscreenContentPaddingStartDp = next)
            else -> web.copy(fullscreenContentPaddingEndDp = next)
        })
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap)
            .wtaSettingAnchor(Strings.fullscreenContentPadding)
    ) {
        WtaReveal(separate) {
            WtaSegmentedRow(
                options = edges, selectedIndex = selected, onSelect = { selected = it },
                modifier = Modifier.wtaSettingAnchor(edges[selected]),
                preview = { index, chosen ->
                    Text(values[index].toString() + "dp",
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Text(if (separate) edges[selected] else Strings.fullscreenContentPadding,
                modifier = Modifier.widthIn(max = 110.dp), style = MaterialTheme.typography.labelLarge)
            Slider(value.toFloat(), { update(it.toInt()) }, Modifier.weight(1f), enabled = editable, valueRange = 0f..48f)
            Text(value.toString() + "dp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        WtaReveal(!separate) {
            Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                listOf(0, 8, 16, 24).forEach { dp ->
                    WtaChip(label = dp.toString() + "dp", selected = value == dp, onClick = { update(dp) },
                        enabled = editable, modifier = Modifier.weight(1f), showSelectedCheck = false)
                }
            }
        }
    }
}
