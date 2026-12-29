package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.BackgroundRunExportConfig
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
fun BackgroundRunConfigCard(
    enabled: Boolean,
    config: BackgroundRunExportConfig,
    onEnabledChange: (Boolean) -> Unit,
    onConfigChange: (BackgroundRunExportConfig) -> Unit,
    modifier: Modifier = Modifier,
    editable: Boolean = true,
    desktop: Boolean = false,
    showNotification: Boolean = true
) {
    WtaSettingCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        WtaToggleRow(
            title = Strings.backgroundRunTitle,
            subtitle = if (enabled && !desktop) Strings.backgroundRunActiveSummary.ifDescriptionsShown() else null,
            icon = Icons.Outlined.Autorenew,
            checked = enabled,
            enabled = editable,
            onCheckedChange = onEnabledChange
        )
        AnimatedVisibility(visible = enabled, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column {
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.backgroundRunKeepCpuAwake,
                    subtitle = Strings.backgroundRunKeepCpuAwakeDesc.ifDescriptionsShown(),
                    icon = Icons.Outlined.Bolt,
                    checked = config.keepCpuAwake,
                    enabled = editable && enabled,
                    onCheckedChange = { onConfigChange(config.copy(keepCpuAwake = it)) }
                )
                if (showNotification) {
                    Column(
                        modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        Text(
                            text = Strings.backgroundRunNotificationSection,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        WtaTextField(
                            value = config.notificationTitle,
                            onValueChange = { onConfigChange(config.copy(notificationTitle = it)) },
                            label = Strings.backgroundRunNotificationTitle,
                            placeholder = Strings.backgroundRunNotificationTitlePlaceholder,
                            leadingIcon = Icons.Outlined.NotificationsNone,
                            enabled = editable && enabled,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        WtaTextField(
                            value = config.notificationContent,
                            onValueChange = { onConfigChange(config.copy(notificationContent = it)) },
                            label = Strings.backgroundRunNotificationContent,
                            placeholder = Strings.backgroundRunNotificationContentPlaceholder,
                            leadingIcon = Icons.Outlined.Info,
                            enabled = editable && enabled,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
