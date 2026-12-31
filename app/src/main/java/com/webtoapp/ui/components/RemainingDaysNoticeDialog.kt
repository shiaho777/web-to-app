package com.webtoapp.ui.components

import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaReading
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.webtoapp.core.activation.RemainingDaysNotice
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.announcement.MessageSurface

@Composable
fun RemainingDaysNoticeDialog(notice: RemainingDaysNotice, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    MessageSurface(colors.surface, colors.onSurface, colors.primary, colors.onPrimary, Strings.gotIt, false, onDismiss) {
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(Modifier.padding(end = 32.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Schedule, null, tint = colors.primary)
                Text(Strings.remainingDaysOnLaunchTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            val description = Strings.remainingDaysOnLaunchMessage(notice.days, notice.hours)
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(notice.days to Strings.days, notice.hours to Strings.hours).forEach { (number, unit) ->
                    Column(Modifier.weight(1f).background(colors.primaryContainer.copy(alpha = .46f), RoundedCornerShape(WtaRadius.StatTile))
                        .padding(vertical = 16.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        WtaReading(number.toString(), color = colors.primary,
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
                        Text(unit, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
