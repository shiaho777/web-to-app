package com.webtoapp.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge
            )
            Slider(
                value = percent.toFloat(),
                onValueChange = { percent = (it / TEXT_ZOOM_STEP).roundToInt() * TEXT_ZOOM_STEP },
                valueRange = textZoomRange.first.toFloat()..textZoomRange.last.toFloat(),
                steps = (textZoomRange.last - textZoomRange.first) / TEXT_ZOOM_STEP - 1,
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = label }
            )
            TextButton(onClick = {
                onSelect(null)
                onDismiss()
            }) {
                Text(Strings.pageZoomReset)
            }
        },
        confirmButton = {
            TextButton(onClick = {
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
