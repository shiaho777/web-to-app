package com.webtoapp.ui.screens.create

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.RuntimeErrorCard
import com.webtoapp.ui.components.RuntimeLoadingCard
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.ToolGlyph
import com.webtoapp.ui.screens.ToolSecondary
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.delay

@Composable
internal fun CreateAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    icon: ImageVector = Icons.Outlined.Check,
    small: Boolean = false
) {
    val showProgress = rememberProgressVisible(busy)
    WtaButton(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.wtaSettingAnchor(label).semantics {
            if (busy) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        size = if (small) WtaButtonSize.Small else WtaButtonSize.Medium,
        contentPadding = PaddingValues(horizontal = if (small) 12.dp else 16.dp, vertical = 8.dp)
    ) {
        Crossfade(showProgress, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "createAction") { loading ->
            if (loading) WtaLoadingIndicator(size = 18.dp, color = LocalContentColor.current)
            else Icon(icon, null, Modifier.size(18.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ProjectSourceActions(
    label: String,
    busy: Boolean,
    onFolder: () -> Unit,
    enabled: Boolean = true,
    onZip: (() -> Unit)? = null,
    hint: String? = null
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        hint.ifDescriptionsShown()?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalAlignment = Alignment.CenterVertically) {
            CreateAction(label, enabled && !busy, onFolder, Modifier.weight(1f), icon = Icons.Outlined.FolderOpen)
            if (onZip != null) {
                ToolSecondary(onZip, Strings.phpImportZip, Modifier.weight(1f), enabled = enabled && !busy,
                    leadingIcon = Icons.Outlined.FolderZip)
            }
        }
    }
}

@Composable
internal fun CreateDisclosure(
    title: String,
    icon: ImageVector,
    subtitle: String?,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    WtaSettingCard(modifier) {
        WtaSettingRow(
            title, subtitle = subtitle, iconContent = { ToolGlyph(icon) }, showIconPlate = false,
            titleStyle = MaterialTheme.typography.titleMediumEmphasized,
            onClick = if (locked) null else ({ open = !open })
        ) {
            if (!locked) Icon(Icons.Outlined.ExpandMore, if (open) Strings.collapse else Strings.expand, Modifier.disclosureRotation(open))
        }
        AnimatedVisibility(open || locked, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)
                .padding(top = WtaSpacing.Small, bottom = WtaSpacing.Medium), content = content)
        }
    }
}

@Composable
internal fun ProjectImportFeedback(
    busy: Boolean,
    phase: String,
    error: String?,
    throwable: Throwable?,
    scope: String,
    onDismiss: () -> Unit
) {
    val showProgress = rememberProgressVisible(busy)
    if (showProgress) {
        RuntimeLoadingCard(phase.ifBlank { Strings.importing })
    } else if (!busy && error != null) {
        RuntimeErrorCard(error, onDismiss, scope, throwable)
    }
}

@Composable
private fun rememberProgressVisible(busy: Boolean): Boolean {
    val visible by produceState(false, busy) {
        if (busy) delay(180)
        value = busy
    }
    return busy && visible
}
