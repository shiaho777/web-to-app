package com.webtoapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.host.html.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class HtmlUpdateSource(val directory: String, val entry: String)

private data class HtmlReview(
    val update: HtmlUpdate,
    val changes: HtmlChanges,
    val next: Pair<Int, String>?
)

private fun HtmlChanges.summary() = Strings.htmlChanges.format(added.size, modified.size, removed.size)

private fun HtmlRevision.label() = "#$number  ·  $version ($code)"

internal fun htmlRevisionTree(revisions: List<HtmlRevision>): List<Pair<HtmlRevision, Int>> {
    val children = revisions.groupBy { it.parent }
    val pending = ArrayDeque<Pair<HtmlRevision, Int>>()
    children[null].orEmpty().forEach { pending.addLast(it to 0) }
    return buildList {
        while (pending.isNotEmpty()) {
            val (revision, depth) = pending.removeLast()
            add(revision to depth)
            children[revision.number].orEmpty().forEach { pending.addLast(it to depth + 1) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HtmlUpdateDialog(
    app: WebApp,
    source: HtmlUpdateSource?,
    manualChanges: Boolean,
    onClose: () -> Unit,
    onApply: (HtmlUpdate) -> Unit
) {
    val context = LocalContext.current
    val config = requireNotNull(app.htmlConfig)
    val store = remember(app) { HtmlHistory(context, app) }
    var history by remember { mutableStateOf<List<Pair<HtmlRevision, Int>>?>(null) }
    var selected by remember { mutableStateOf<HtmlRevision?>(null) }
    var review by remember { mutableStateOf<HtmlReview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val browsing = source == null && selected == null
    val close = {
        if (selected != null) {
            selected = null
            review = null
            error = null
        } else onClose()
    }
    LaunchedEffect(source, selected, clearing) {
        val parent = selected
        error = null
        try {
            if (clearing) {
                withContext(Dispatchers.IO) { HtmlHistory.lock.withLock { store.clear() } }
                onClose()
                return@LaunchedEffect
            }
            if (browsing) {
                history = withContext(Dispatchers.IO) { htmlRevisionTree(store.revisions(config)) }
            } else {
                review = withContext(Dispatchers.IO) {
                    val before = store.snapshot(config)
                    val after = if (parent != null) store.read(parent)
                        else store.snapshot(File(requireNotNull(source).directory), source.entry)
                    val installed = ApkBuilder.findInstalledVersionCode(context, ApkBuilder.resolvePackageName(app))
                    HtmlReview(
                        HtmlUpdate(before, after, parent),
                        after.changesFrom(before),
                        nextHtmlVersion(app, store.revisions(config), installed)
                    )
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            AppLogger.e("HtmlHistory", "Cannot read or clear HTML history", failure)
            error = if (clearing) Strings.deleteFailed else if (browsing) Strings.versionHistoryLoadFailed
                else Strings.saveFailedCannotProcessHtml
        }
    }
    Dialog(onDismissRequest = close) {
        WtaCard(
            modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp).imePadding(),
            contentPadding = PaddingValues(0.dp)
        ) {
            TopAppBar(
                title = {
                    Text(if (browsing) Strings.versionHistoryTitle else Strings.htmlUpdateProject,
                        style = MaterialTheme.typography.titleMedium)
                },
                navigationIcon = {
                    IconButton(onClick = close) { Icon(Icons.Outlined.Close, Strings.close) }
                },
                actions = {
                    if (browsing && !clearing && (!history.isNullOrEmpty() || error != null)) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(Icons.Outlined.DeleteOutline, Strings.htmlClearHistory)
                        }
                    }
                }
            )
            when {
                error != null -> Text(error.orEmpty(), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                clearing -> WtaLoadingIndicator(Modifier.padding(24.dp))
                browsing && history != null -> {
                    val rows = history.orEmpty()
                    val date = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
                    if (rows.isEmpty()) Text(Strings.versionHistoryEmpty, Modifier.padding(16.dp))
                    LazyColumn {
                        items(rows, key = { it.first.number }) { (item, depth) ->
                            Column(Modifier.fillMaxWidth().clickable { selected = item }
                                .padding(start = (16 + depth.coerceAtMost(4) * 10).dp, end = 16.dp)
                                .padding(vertical = 12.dp)) {
                                val prefix = item.parent?.let { "#$it → " }.orEmpty()
                                Text(prefix + item.label(), style = MaterialTheme.typography.titleSmall)
                                if (item.number == rows.size) {
                                    Text(Strings.versionHistoryCurrentVersion, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(date.format(Date(item.time)), style = MaterialTheme.typography.bodySmall)
                                Text(Strings.htmlChanges.format(item.added, item.modified, item.removed),
                                    style = MaterialTheme.typography.bodySmall)
                                if (item.note.isNotBlank()) Text(item.note)
                            }
                            WtaSectionDivider()
                        }
                    }
                }
                review != null -> HtmlReviewContent(app, requireNotNull(review), manualChanges, onApply)
                else -> WtaLoadingIndicator(Modifier.padding(24.dp))
            }
        }
    }
    if (confirmClear) WtaAlertDialog(
        onDismissRequest = { confirmClear = false },
        title = Strings.htmlClearHistory,
        text = Strings.htmlClearHistoryPrompt,
        confirmButton = {
            TextButton(onClick = { confirmClear = false; clearing = true }) { Text(Strings.btnDelete) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(Strings.btnCancel) } }
    )
}

@Composable
private fun ColumnScope.HtmlReviewContent(
    app: WebApp,
    review: HtmlReview,
    manualChanges: Boolean,
    onApply: (HtmlUpdate) -> Unit
) {
    val update = review.update
    val changes = review.changes
    val changed = update.before != update.after
    val export = app.apkExportConfig
    var bump by remember { mutableStateOf(review.next != null && export?.autoVersionBump != false) }
    var note by remember { mutableStateOf("") }
    val parent = update.parent
    val version = if (bump) review.next else null
    val showHint = LocalShowDescriptions.current
    LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        item {
            if (parent != null) {
                Text(parent.label(), style = MaterialTheme.typography.titleMedium)
                if (parent.note.isNotBlank()) Text(parent.note)
            }
            Text("${Strings.entryFile}  ${update.after.entry}")
            Text(changes.summary(), color = MaterialTheme.colorScheme.primary)
            if (!changed) Text(Strings.htmlUnchanged)
            if (manualChanges) Text(Strings.htmlSaveDraftFirst, color = MaterialTheme.colorScheme.error)
        }
        if (changed && !manualChanges) {
            item {
                if (showHint) Text(Strings.htmlUpdateWarning, style = MaterialTheme.typography.bodySmall)
                WtaToggleRow(
                    title = Strings.htmlBumpVersion,
                    checked = bump,
                    onCheckedChange = { bump = it },
                    enabled = review.next != null
                )
                val currentName = export?.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0"
                val target = version?.let { " → ${it.second} (${it.first})" }.orEmpty()
                Text("APK  $currentName (${export?.customVersionCode ?: 1})$target")
            }
            item {
                WtaTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = Strings.updateReleaseNotesLabel,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        items(changes.added) { Text("+  $it") }
        items(changes.modified) { Text("~  $it") }
        items(changes.removed) { Text("−  $it", color = MaterialTheme.colorScheme.error) }
    }
    if (changed && !manualChanges) {
        Button(
            onClick = { onApply(update.copy(note = note.trim(), version = version)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(if (parent != null) Strings.htmlBranchFrom else Strings.htmlUpdateProject)
        }
    }
}
