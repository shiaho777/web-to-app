package com.webtoapp.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.sample.TypedSampleProject
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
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
    WtaSettingCard(modifier) {
        WtaSettingRow(title = title, subtitle = subtitle.ifDescriptionsShown(), titleStyle = MaterialTheme.typography.titleMedium)
        samples.forEach { sample ->
            WtaSectionDivider()
            WtaSettingRow(
                title = sample.name,
                subtitle = sample.description.ifDescriptionsShown(),
                icon = SvgIconMapper.getIcon(sample.icon),
                onClick = { onSelectSample(sample) }
            ) {
                Text(sample.frameworkName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Outlined.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
