package com.webtoapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.ui.design.wtaPressScale
import com.webtoapp.ui.theme.LocalShowDescriptions

@Composable
internal fun HtmlFileSlot(
    label: String,
    icon: ImageVector,
    file: HtmlFile,
    required: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onClear: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onSelect,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().wtaPressScale(interaction, 0.985f),
        shape = MaterialTheme.shapes.medium,
        color = colors.primaryContainer.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = colors.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                    if (required) {
                        Spacer(Modifier.width(4.dp))
                        Text("*", style = MaterialTheme.typography.bodyMedium, color = colors.error)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        file.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (LocalShowDescriptions.current) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "• " + Strings.orWriteDirectly,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            IconButton(onClick = onEdit, enabled = enabled, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Edit, Strings.editCode, Modifier.size(18.dp), tint = colors.primary)
            }
            IconButton(onClick = onClear, enabled = enabled, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, Strings.clearFile, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            }
        }
    }
}
