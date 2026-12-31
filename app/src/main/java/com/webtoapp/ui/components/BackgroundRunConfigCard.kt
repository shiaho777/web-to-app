package com.webtoapp.ui.components

import com.webtoapp.ui.design.WtaReveal
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.BackgroundRunExportConfig
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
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
    showNotification: Boolean = true,
    appName: String = Strings.genericAppLabel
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
                WtaToggleRow(
                    title = Strings.backgroundRunKeepCpuAwake,
                    subtitle = Strings.backgroundRunKeepCpuAwakeDesc.ifDescriptionsShown(),
                    icon = Icons.Outlined.Bolt,
                    checked = config.keepCpuAwake,
                    enabled = editable && enabled,
                    onCheckedChange = { onConfigChange(config.copy(keepCpuAwake = it)) }
                )
                WtaReveal(showNotification) {
                    Column(
                        modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        Text(Strings.backgroundRunNotificationSection, style = MaterialTheme.typography.labelLarge)
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())
                                .padding(WtaSpacing.Medium), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                                Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(config.notificationTitle.ifBlank { "$appName ${Strings.appRunningInBackground}" },
                                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(config.notificationContent.ifBlank { Strings.tapToReturnToApp },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        WtaTextField(
                            value = config.notificationTitle,
                            onValueChange = { onConfigChange(config.copy(notificationTitle = it)) },
                            label = Strings.backgroundRunNotificationTitle,
                            placeholder = Strings.backgroundRunNotificationTitlePlaceholder,
                            enabled = editable && enabled,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        WtaTextField(
                            value = config.notificationContent,
                            onValueChange = { onConfigChange(config.copy(notificationContent = it)) },
                            label = Strings.backgroundRunNotificationContent,
                            placeholder = Strings.backgroundRunNotificationContentPlaceholder,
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
