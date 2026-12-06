package com.webtoapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaChip

val PAGE_ZOOM_PRESETS: List<Int> = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoomPresetsDialog(
    currentZoom: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    title: String = Strings.pageZoomLabel,
    presets: List<Int> = PAGE_ZOOM_PRESETS
) {
    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.ZoomIn,
        title = title,
        content = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    WtaChip(
                        selected = preset == currentZoom,
                        onClick = { onSelect(preset); onDismiss() },
                        label = "$preset%",
                        showSelectedCheck = false
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(null); onDismiss() }) {
                Text(Strings.pageZoomReset)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}
