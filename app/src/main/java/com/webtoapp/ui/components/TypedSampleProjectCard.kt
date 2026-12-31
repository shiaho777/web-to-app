package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.sample.TypedSampleProject
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.ToolGlyph
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.util.SvgIconMapper

@Composable
fun TypedSampleProjectsCard(
    title: String,
    subtitle: String?,
    samples: List<TypedSampleProject>,
    onSelectSample: (TypedSampleProject) -> Unit,
    modifier: Modifier = Modifier
) {
    if (samples.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    WtaSettingCard(modifier) {
        WtaSettingRow(
            title = title, subtitle = subtitle.ifDescriptionsShown(),
            iconContent = { ToolGlyph(Icons.Outlined.AutoAwesomeMotion) }, showIconPlate = false,
            titleStyle = MaterialTheme.typography.titleMediumEmphasized,
            onClick = { expanded = !expanded }
        ) {
            Text(samples.size.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand, Modifier.disclosureRotation(expanded))
        }
        AnimatedVisibility(expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column {
                for (sample in samples) {
                    WtaSettingRow(
                        title = sample.name,
                        subtitle = sample.description.ifDescriptionsShown(),
                        iconContent = { ToolGlyph(SvgIconMapper.getIcon(sample.icon)) },
                        showIconPlate = false,
                        onClick = {
                            expanded = false
                            onSelectSample(sample)
                        }
                    ) {
                        Text(sample.frameworkName, Modifier.widthIn(max = WtaSize.RowTrailingMaxWidth),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
