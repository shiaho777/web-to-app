package com.webtoapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaSpacing

@Composable
internal fun MediaColorChoices(selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)) {
        Text(Strings.backgroundColor, style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("#000000", "#FFFFFF", "#121212", "#1B1B1B", "#2D2D2D", "#444444", "#707070", "#BDBDBD",
                "#172554", "#064E3B", "#4C1D95", "#881337").forEach { hex ->
                val active = selected.equals(hex, true)
                Surface(
                    onClick = { onSelect(hex) }, modifier = Modifier.size(40.dp), shape = CircleShape,
                    color = Color(android.graphics.Color.parseColor(hex)),
                    border = if (active) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    if (active) Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Check, Strings.colorSelected, tint = if (hex in listOf("#FFFFFF", "#BDBDBD")) Color.Black else Color.White)
                    }
                }
            }
        }
    }
}
