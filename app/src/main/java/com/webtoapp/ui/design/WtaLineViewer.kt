package com.webtoapp.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WtaLineViewer(
    text: String,
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    copyText: String = text
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val state = rememberLazyListState()
    val motion = progressMotionEnabled()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var cursor by rememberSaveable(text, query) { mutableIntStateOf(0) }
    val lines by key(text) {
        produceState<List<String>?>(null) {
            value = withContext(Dispatchers.Default) { text.lines() }
        }
    }
    val rows = lines.orEmpty()
    val term = query
    val matches by key(text, rows.size, term) {
        produceState<List<Int>?>(if (query.isEmpty()) emptyList() else null) {
            if (query.isNotEmpty()) {
                value = withContext(Dispatchers.Default) {
                    rows.indices.filter { index ->
                        if (index % 128 == 0) ensureActive()
                        rows[index].contains(term, ignoreCase = true)
                    }
                }
            }
        }
    }
    val results = matches.orEmpty()
    val active = results.getOrNull(cursor)
    fun step(delta: Int) {
        if (results.isNotEmpty()) cursor = (cursor + delta + results.size) % results.size
    }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }
    LaunchedEffect(active, term) {
        if (active != null) {
            if (motion) state.animateScrollToItem(active) else state.scrollToItem(active)
        }
    }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            FilledTonalIconToggleButton(
                checked = searching, shapes = IconButtonDefaults.toggleableShapes(),
                onCheckedChange = { searching = it; if (!it) query = "" }
            ) { Icon(Icons.Outlined.Search, Strings.codeEditorFind) }
            IconButton(
                onClick = { clipboard.setText(AnnotatedString(copyText)); copied = true },
                shapes = IconButtonDefaults.shapes()
            ) {
                WtaChangingIcon(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    if (copied) Strings.copied else Strings.copyAll, tint = if (copied) colors.primary else colors.onSurface)
            }
            IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Outlined.Close, Strings.close)
            }
        }
        if (subtitle != null && !searching) {
            SelectionContainer {
                Text(subtitle, Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        AnimatedVisibility(visible = searching, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                WtaSearchField(
                    query, { query = it }, placeholder = Strings.codeEditorFindHint,
                    autoFocus = true, onSearch = { step(1) }, onClose = { query = ""; searching = false }
                )
                if (query.isNotEmpty()) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                matches == null -> "…"
                                results.isEmpty() -> Strings.codeEditorNoMatches
                                else -> "${cursor + 1} / ${results.size}"
                            },
                            modifier = Modifier.weight(1f), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                        IconButton(onClick = { step(-1) }, enabled = results.size > 1) {
                            Icon(Icons.Outlined.KeyboardArrowUp, Strings.codeEditorFindPrev)
                        }
                        IconButton(onClick = { step(1) }, enabled = results.size > 1) {
                            Icon(Icons.Outlined.KeyboardArrowDown, Strings.codeEditorFindNext)
                        }
                    }
                }
            }
        }
        Surface(
            Modifier.weight(1f).fillMaxWidth().padding(10.dp),
            shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow
        ) {
            if (lines == null) WtaLoadingState() else SelectionContainer {
                LazyColumn(state = state, contentPadding = PaddingValues(vertical = 10.dp)) {
                    items(rows.size) { index ->
                        val line = rows[index]
                        val focused = active == index
                        val style = if (focused) SpanStyle(colors.onPrimary, background = colors.primary)
                            else SpanStyle(colors.onPrimaryContainer, background = colors.primaryContainer)
                        val content = remember(line, query, style) {
                            buildAnnotatedString {
                                append(line)
                                if (query.isNotEmpty()) {
                                    var start = line.indexOf(query, ignoreCase = true)
                                    while (start >= 0) {
                                        addStyle(style, start, start + query.length)
                                        start = line.indexOf(query, start + query.length, ignoreCase = true)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                            DisableSelection {
                                Text((index + 1).toString(), Modifier.widthIn(min = 38.dp).padding(end = 8.dp),
                                    color = if (focused) colors.primary else colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                            }
                            Text(content, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                                fontFamily = FontFamily.Monospace, color = colors.onSurface)
                        }
                    }
                }
            }
        }
    }
}
