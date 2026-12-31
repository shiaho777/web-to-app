package com.webtoapp.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WtaVisualChoices(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3,
    enabled: Boolean = true,
    illustration: @Composable (Int, Color) -> Unit
) {
    val scale = LocalDensity.current.fontScale
    val gap = WtaSpacing.Small
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val count = when {
            maxWidth < 225.dp * scale -> 1
            maxWidth < 276.dp * scale || labels.any { it.length > 14 } -> minOf(columns, 2)
            else -> columns
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
            labels.indices.chunked(count).forEach { indices ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    indices.forEach { i ->
                        val active = i == selected
                        val click = rememberHapticClick { onSelect(i) }
                        TonalToggleButton(
                            checked = active,
                            colors = if (LocalTonalControls.current) tonalChoiceColors() else ToggleButtonDefaults.tonalToggleButtonColors(),
                            onCheckedChange = { if (it) click() },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).fillMaxHeight().semantics {
                                role = Role.RadioButton
                                this.selected = active
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                illustration(i, LocalContentColor.current)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    if (active) Icon(Icons.Filled.CheckCircle, null, Modifier.size(14.dp))
                                    Text(labels[i], style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
