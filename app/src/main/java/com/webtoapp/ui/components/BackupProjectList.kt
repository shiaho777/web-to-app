package com.webtoapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.backup.BackupReview
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.ToolReading
import com.webtoapp.ui.screens.ToolSecondary
import com.webtoapp.ui.screens.toolAccentSurface
import com.webtoapp.ui.screens.BackupNotice
import com.webtoapp.ui.screens.backupDate
import com.webtoapp.ui.screens.homeTypePresentation
import com.webtoapp.ui.theme.LocalShowDescriptions

@Composable
internal fun BackupProjectList(
    projects: List<BackupReview.Project>,
    selected: Set<Long>,
    onSelection: (Set<Long>) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    ready: Boolean = true,
    preview: BackupReview? = null,
    filename: String? = null
) {
    val showDescriptions = LocalShowDescriptions.current
    val selective = preview?.selective != false
    val allExist = preview?.let { it.selective && it.available.isEmpty() } == true
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(projects, query) {
        val term = query.trim()
        val matches = projects.indices.filter { index ->
            val project = projects[index]
            term.isEmpty() || project.name.contains(term, true) || project.category?.contains(term, true) == true ||
                project.address?.contains(term, true) == true
        }
        val (duplicates, available) = matches.partition { projects[it].duplicate }
        available + duplicates
    }
    val choices = remember(projects, visible) {
        visible.mapNotNullTo(hashSetOf()) { index -> projects[index].takeUnless { it.duplicate }?.id }
    }
    val hidden = if (selective && query.isNotBlank()) selected.count { it !in choices } else 0
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(WtaSpacing.Large),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            if (preview != null) {
                item(key = "summary") {
                    WtaSettingCard(contentPadding = PaddingValues(WtaSpacing.Large)) {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            Text(
                                when {
                                    preview.selective -> Strings.backupProjects
                                    preview.sourceBundle -> Strings.sourceCode
                                    else -> Strings.backupFull
                                },
                                style = MaterialTheme.typography.titleMediumEmphasized
                            )
                            filename?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            preview.exportedAt?.let {
                                Text(backupDate(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (projects.isNotEmpty()) {
                                Text(
                                    Strings.backupReviewCounts.format(projects.size - preview.duplicateCount, preview.duplicateCount),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                if (!selective && (!preview.sourceBundle || projects.isNotEmpty())) {
                    item(key = "warning") { BackupNotice(Strings.backupRestoreWarning, warning = true) }
                }
            } else if (showDescriptions) {
                item(key = "scope") {
                    Text(Strings.selectedBackupScope, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (projects.size >= 6 || query.isNotEmpty()) item(key = "search") {
                WtaSearchField(query, { query = it }, placeholder = Strings.searchApps)
            }
            if (hidden > 0) item(key = "hidden") {
                ToolSecondary(
                    onClick = { onSelection(selected.intersect(choices)) },
                    text = Strings.backupDeselectHidden.format(hidden),
                    size = WtaButtonSize.Small
                )
            }
            if (selective && !allExist && choices.isNotEmpty()) item(key = "select") {
                val allSelected = selected.containsAll(choices)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ToolReading(
                        Strings.selectedCount2.format(selected.size),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    ToolSecondary(
                        onClick = { onSelection(if (allSelected) selected - choices else selected + choices) },
                        text = when {
                            !allSelected -> Strings.selectAll
                            query.isNotBlank() -> Strings.deselectVisible.format(choices.size)
                            else -> Strings.deselectAll
                        },
                        size = WtaButtonSize.Small
                    )
                }
            }
            if (visible.isEmpty() && (query.isNotEmpty() || preview == null)) item {
                Text(if (query.isNotEmpty()) Strings.noSearchResult else Strings.msgNoApps)
            }
            items(visible, key = { if (selective) projects[it].id else it }) { index ->
                val project = projects[index]
                val motion = MaterialTheme.motionScheme
                BackupReviewRow(
                    project, selective, project.id in selected,
                    Modifier.animateItem(motion.fastEffectsSpec(), motion.fastSpatialSpec(), motion.fastEffectsSpec())
                ) {
                    onSelection(if (project.id in selected) selected - project.id else selected + project.id)
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Large, vertical = WtaSpacing.Small),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 3.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(WtaSpacing.Small),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allExist) {
                    WtaButton(onClick = onCancel, text = Strings.close, modifier = Modifier.fillMaxWidth())
                } else {
                    WtaButton(
                        onClick = onCancel, text = Strings.cancel, variant = WtaButtonVariant.Text,
                        modifier = Modifier.weight(1f), size = WtaButtonSize.Small
                    )
                    val action = if (preview == null) Strings.exportData else Strings.importData
                    WtaButton(
                        onClick = onConfirm,
                        text = if (selective) "$action (${selected.size})" else action,
                        enabled = ready && (!selective || selected.isNotEmpty()),
                        modifier = Modifier.weight(2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupReviewRow(
    project: BackupReview.Project,
    selective: Boolean,
    checked: Boolean,
    modifier: Modifier,
    toggle: () -> Unit
) {
    val enabled = selective && !project.duplicate
    val colors = MaterialTheme.colorScheme
    val (icon, type) = project.type.homeTypePresentation()
    val selected = enabled && checked
    val tone = colors.onSurfaceVariant
    val background by animateColorAsState(
        if (selected) colors.toolAccentSurface else colors.surfaceContainer,
        MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "backupSelection"
    )
    Row(
        modifier = modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(background)
            .then(
                if (enabled) Modifier.toggleable(
                    value = checked,
                    role = Role.Checkbox,
                    interactionSource = null,
                    indication = wtaControlIndication(),
                    onValueChange = { toggle() }
                ) else if (project.duplicate) Modifier.semantics { disabled() } else Modifier
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        WtaIconPlate(Modifier.size(WtaSize.IconPlate),
            containerColor = if (selected) colors.primary else colors.toolAccentSurface) {
            Icon(icon, null, tint = if (selected) colors.onPrimary else colors.primary, modifier = Modifier.size(WtaSize.Icon))
        }
        Column(Modifier.weight(1f)) {
            Text(
                project.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (project.duplicate) tone else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(type, project.category, project.address).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = tone,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (project.duplicate) {
                Text(Strings.backupReviewDuplicate, style = MaterialTheme.typography.labelMedium, color = tone)
            }
        }
        if (enabled) {
            Checkbox(checked = checked, onCheckedChange = null)
        }
    }
}
