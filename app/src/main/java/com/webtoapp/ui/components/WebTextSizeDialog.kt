package com.webtoapp.ui.components

import androidx.compose.material3.Button
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.webtoapp.ui.design.WtaFineSlider
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.textZoomRange
import com.webtoapp.ui.design.WtaAlertDialog
import kotlin.math.roundToInt

private const val TEXT_ZOOM_STEP = 5

@Composable
internal fun WebTextSizeDialog(
    currentZoom: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var percent by rememberSaveable(currentZoom) { mutableIntStateOf(currentZoom ?: 100) }
    val label = "$percent%"

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.FormatSize,
        title = Strings.webTextSize,
        content = {
            val previewSize = 16f * percent / 100
            Text(
                text = Strings.webTextSize,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
                textAlign = TextAlign.Center,
                fontSize = previewSize.sp,
                lineHeight = (previewSize * 1.35f).sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            WtaFineSlider(Strings.preview, percent, textZoomRange, Modifier.padding(top = 12.dp),
                step = TEXT_ZOOM_STEP, display = label) { percent = it }
            TextButton(onClick = {
                onSelect(null)
                onDismiss()
            }) {
                Text(Strings.pageZoomReset)
            }
        },
        confirmButton = {
            Button(onClick = {
                onSelect(percent)
                onDismiss()
            }) {
                Text(Strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}
