package com.webtoapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.backup.BackupReview
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.homeTypePresentation
import com.webtoapp.ui.viewmodel.BackupImport
import com.webtoapp.ui.viewmodel.ImportState
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupReviewDialog(model: BackupImport, state: ImportState.Reviewing) {
    val preview = state.preview
    val selected = state.selected
    val selective = preview.selective
    val allExist = selective && preview.available.isEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(preview, query) {
        val term = query.trim()
        preview.projects.filter {
            term.isEmpty() || it.name.contains(term, true) || it.category?.contains(term, true) == true ||
                it.address?.contains(term, true) == true
        }
    }
    val choices = remember(visible) { visible.filterNot { it.duplicate }.mapTo(hashSetOf()) { it.id } }
    val hidden = if (selective && query.isNotBlank()) selected.count { it !in choices } else 0
    val locale = Strings.lang.locale
    val date = remember(preview.exportedAt, locale) {
        preview.exportedAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(it)) }
    }
    WtaAlertDialog(
        onDismissRequest = model::dismiss,
        title = Strings.backupReviewTitle,
        confirmButton = {
            if (allExist) {
                WtaButton(onClick = model::dismiss, text = Strings.close)
            } else {
                WtaButton(
                    onClick = model::confirm,
                    text = if (selective) "${Strings.importData} (${selected.size})" else Strings.importData,
                    enabled = !selective || selected.isNotEmpty(),
                    size = WtaButtonSize.Small
                )
            }
        },
        dismissButton = {
            if (!allExist) TextButton(onClick = model::dismiss) { Text(Strings.btnCancel) }
        },
        content = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                if (date != null) item {
                    Text(date, style = MaterialTheme.typography.bodySmall)
                }
                if (!selective) item {
                    WtaStatusBanner(
                        message = if (preview.sourceBundle) Strings.backupSourceConfirm else Strings.backupFullWarning,
                        tone = WtaStatusTone.Warning,
                        messageMaxLines = Int.MAX_VALUE
                    )
                }
                if (preview.projects.isNotEmpty()) item {
                    Text(
                        Strings.backupReviewCounts.format(preview.projects.size - preview.duplicateCount, preview.duplicateCount),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (preview.projects.size >= 6) item {
                    PremiumTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(Strings.searchApps) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = if (query.isEmpty()) null else {
                            { IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, Strings.clear) } }
                        }
                    )
                }
                if (hidden > 0) item {
                    TextButton(onClick = { model.select(selected.intersect(choices)) }) {
                        Text(Strings.backupDeselectHidden.format(hidden))
                    }
                }
                if (selective && preview.available.size > 1 && choices.isNotEmpty()) item {
                    val allSelected = selected.containsAll(choices)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Strings.selectedCount2.format(selected.size),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = {
                            model.select(if (allSelected) selected - choices else selected + choices)
                        }) {
                            Text(when {
                                !allSelected -> Strings.selectAll
                                query.isNotBlank() -> Strings.deselectVisible.format(choices.size)
                                else -> Strings.deselectAll
                            })
                        }
                    }
                }
                if (visible.isEmpty() && query.isNotEmpty()) item {
                    Text(Strings.noSearchResult, style = MaterialTheme.typography.bodyMedium)
                }
                items(visible) { project ->
                    val checked = project.id in selected
                    BackupReviewRow(project, selective, checked) {
                        model.select(if (checked) selected - project.id else selected + project.id)
                    }
                }
            }
        }
    )
}

@Composable
private fun BackupReviewRow(
    project: BackupReview.Project,
    selective: Boolean,
    checked: Boolean,
    toggle: () -> Unit
) {
    val enabled = selective && !project.duplicate
    val colors = MaterialTheme.colorScheme
    val (icon, type) = project.type.homeTypePresentation()
    val tone = if (enabled && checked) colors.primary else colors.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(WtaRadius.Control))
            .background(if (enabled && checked) colors.primaryContainer.copy(alpha = 0.45f) else colors.surfaceContainerHigh)
            .then(if (enabled) Modifier.toggleable(checked, role = Role.Checkbox) { toggle() } else Modifier)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        Icon(icon, null, tint = tone, modifier = Modifier.size(22.dp))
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (project.duplicate) {
                Text(Strings.backupReviewDuplicate, style = MaterialTheme.typography.labelMedium, color = tone)
            }
        }
        if (enabled) {
            Icon(if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, null, tint = tone)
        }
    }
}
