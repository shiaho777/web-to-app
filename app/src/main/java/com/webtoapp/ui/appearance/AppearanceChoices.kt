package com.webtoapp.ui.appearance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.theme.ThemeManager

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ThemeChoices(mode: ThemeManager.DarkModeSettings, onSelect: (ThemeManager.DarkModeSettings) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val labels = listOf(Strings.followSystem, Strings.appearanceLight, Strings.appearanceDark)
    val icons = listOf(Icons.Rounded.BrightnessAuto, Icons.Rounded.LightMode, Icons.Rounded.DarkMode)
    WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
        Text(Strings.appearanceTheme, style = MaterialTheme.typography.titleMediumEmphasized)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ThemeManager.DarkModeSettings.entries.forEachIndexed { index, option ->
                val active = option == mode
                val choose = rememberHapticClick { onSelect(option) }
                ToggleButton(
                    checked = active,
                    onCheckedChange = { if (it) choose() },
                    shapes = ToggleButtonDefaults.shapes(),
                    colors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = colors.onSurfaceVariant,
                        checkedContainerColor = colors.primary,
                        checkedContentColor = colors.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight().semantics {
                        role = Role.RadioButton
                        selected = active
                    }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icons[index], null, Modifier.size(22.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(labels[index], textAlign = TextAlign.Center, style = if (active)
                            MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
