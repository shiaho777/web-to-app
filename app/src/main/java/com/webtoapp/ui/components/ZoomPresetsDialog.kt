package com.webtoapp.ui.components

import com.webtoapp.data.model.ViewportMode
import com.webtoapp.data.model.withViewport
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.formatPageZoom
import com.webtoapp.core.webview.pageZoomRange
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.theme.LocalShowDescriptions

private val PAGE_ZOOM_PRESETS = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150)
private val pageZoomPattern = Regex("""[0-9]{1,3}([.][0-9]{1,2})?""")

internal fun WebViewConfig.withPageZoom(basisPoints: Int): WebViewConfig {
    require(basisPoints in pageZoomRange)
    val percent = (basisPoints + 50) / 100
    return withViewport(ViewportMode.DEFAULT).copy(
        pageZoomPercent = percent,
        pageZoomBasisPoints = basisPoints.takeUnless { it == percent * 100 && percent in PAGE_ZOOM_PRESETS }
    )
}

internal fun parsePageZoom(input: String): Int? {
    val normalized = buildString {
        for (char in input.trim()) {
            when (char) {
                ',', '٫', '．' -> append('.')
                else -> append(char.digitToIntOrNull()?.digitToChar() ?: char)
            }
        }
    }
    if (!pageZoomPattern.matches(normalized)) return null
    return normalized.toBigDecimal().movePointRight(2).toInt().takeIf { it in pageZoomRange }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ZoomPresetsDialog(
    currentZoom: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var input by rememberSaveable(currentZoom) { mutableStateOf(formatPageZoom(currentZoom)) }
    val selected = parsePageZoom(input)
    fun select(value: Int) {
        onSelect(value)
        onDismiss()
    }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.ZoomIn,
        title = Strings.pageZoomLabel,
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = 3,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PAGE_ZOOM_PRESETS.forEach { preset ->
                        WtaChip(
                            modifier = Modifier.weight(1f),
                            selected = preset * 100 == selected,
                            onClick = { select(preset * 100) },
                            label = "$preset%",
                            showSelectedCheck = false
                        )
                    }
                }
                WtaTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(Strings.customOption) },
                    suffix = { Text("%") },
                    supportingText = if (selected == null || LocalShowDescriptions.current) {
                        { Text(Strings.pageZoomRangeHint) }
                    } else null,
                    isError = input.isNotBlank() && selected == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { selected?.let(::select) })
                )
                TextButton(onClick = { select(10000) }) { Text(Strings.pageZoomReset) }
            }
        },
        confirmButton = {
            TextButton(enabled = selected != null, onClick = { selected?.let(::select) }) {
                Text(Strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}
