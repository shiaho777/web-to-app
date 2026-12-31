@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.WorkspaceDialog
import com.webtoapp.ui.design.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ProjectLogPanel(
    lines: List<String>,
    firstLine: Long,
    expanded: Boolean,
    toggle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var full by rememberSaveable { mutableStateOf(false) }
    val state = rememberLazyListState()
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(onClick = toggle)
                    .padding(horizontal = 6.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${Strings.viewLogs} · ${lines.size}", Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    WtaChangingIcon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        if (expanded) Strings.collapse else Strings.expand)
                }
                LogCopyButton(lines)
                WtaIconButton({ full = true }, Icons.Outlined.OpenInFull, Strings.logDetails)
            }
            AnimatedVisibility(expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
                ProjectLogRows(lines, firstLine, "", state, Modifier.fillMaxWidth().heightIn(max = 240.dp))
            }
        }
    }
    if (full) ProjectLogDialog(Strings.viewLogs, lines, firstLine) { full = false }
}

@Composable
internal fun ProjectLogDialog(
    title: String,
    lines: List<String>,
    firstLine: Long = 0,
    dismiss: () -> Unit
) {
    WorkspaceDialog(onDismissRequest = dismiss) {
        var query by rememberSaveable { mutableStateOf("") }
        val term = query.trim()
        val state = rememberLazyListState()
        val results = remember(lines, term) {
            if (term.isEmpty()) null else lines.indices.filter { lines[it].contains(term, ignoreCase = true) }
        }
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (results == null) lines.size.toString() else "${results.size} / ${lines.size}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                LogCopyButton(lines)
                WtaIconButton(dismiss, Icons.Outlined.Close, Strings.close)
            }
            WtaSearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = Strings.codeEditorFindHint)
            ProjectLogRows(lines, firstLine, term, state, Modifier.fillMaxWidth().weight(1f), results)
        }
    }
}

@Composable
private fun LogCopyButton(lines: List<String>) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    WtaIconButton({
        clipboard.setText(AnnotatedString(lines.joinToString("\n")))
        copied = true
    }, if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
        if (copied) Strings.copied else Strings.copyAll, enabled = lines.isNotEmpty())
}

@Composable
private fun ProjectLogRows(
    lines: List<String>,
    firstLine: Long,
    term: String,
    state: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier,
    results: List<Int>? = null
) {
    val colors = MaterialTheme.colorScheme
    val count = results?.size ?: lines.size
    val scope = rememberCoroutineScope()
    val animate = progressMotionEnabled()
    FollowLogTail(state, count, firstLine to lines.lastOrNull(), term.takeIf { it.isNotEmpty() })
    Box(modifier.clip(MaterialTheme.shapes.large).background(colors.surfaceContainerLow)) {
        if (count == 0 && term.isNotEmpty()) {
            Text(Strings.codeEditorNoMatches, Modifier.align(Alignment.Center), color = colors.onSurfaceVariant)
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(count, key = { firstLine + (results?.get(it) ?: it) }) { index ->
                val row = results?.get(index) ?: index
                val line = lines[row]
                val ink = when {
                    line.startsWith("[error]", true) -> colors.error
                    line.startsWith("[warning]", true) || line.startsWith("[stderr]", true) -> colors.tertiary
                    line.startsWith("[debug]", true) -> colors.onSurfaceVariant
                    line.startsWith("$ ") -> colors.primary
                    else -> colors.onSurface
                }
                val mark = SpanStyle(color = colors.onPrimaryContainer, background = colors.primaryContainer)
                val content = remember(line, term, mark) {
                    buildAnnotatedString {
                        append(line)
                        if (term.isNotEmpty()) {
                            var start = line.indexOf(term, ignoreCase = true)
                            while (start >= 0) {
                                addStyle(mark, start, start + term.length)
                                start = line.indexOf(term, start + term.length, ignoreCase = true)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((firstLine + row + 1).toString(), Modifier.widthIn(min = 28.dp),
                        style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    SelectionContainer {
                        Text(content, color = ink, style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr))
                    }
                }
            }
        }
        val more by remember(state) { derivedStateOf { state.canScrollForward && !state.isScrollInProgress } }
        AnimatedVisibility(more, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            enter = WtaPopIn, exit = WtaPopOut) {
            WtaIconButton({ scope.launch { state.scrollToLogTail(count - 1, animate) } },
                Icons.Outlined.KeyboardDoubleArrowDown, Strings.agentJumpToLatest, tonal = true)
        }
    }
}
