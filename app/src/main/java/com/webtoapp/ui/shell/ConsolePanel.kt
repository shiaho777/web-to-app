package com.webtoapp.ui.shell

import kotlinx.coroutines.launch
import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.WtaPopIn
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.ui.design.scrollToLogTail
import com.webtoapp.ui.design.WtaSheet
import com.webtoapp.ui.design.WtaLineViewer
import com.webtoapp.ui.design.FollowLogTail
import com.webtoapp.ui.design.WtaSearchField
import java.util.Date
import androidx.compose.foundation.horizontalScroll
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaTextField
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.animation.animateContentSize
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import androidx.compose.ui.text.style.TextOverflow

enum class ConsoleLevel {
    LOG, INFO, WARNING, ERROR, DEBUG
}

data class ConsoleLogEntry(
    val level: ConsoleLevel,
    val message: String,
    val source: String,
    val lineNumber: Int,
    val timestamp: Long
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConsolePanel(
    consoleMessages: List<ConsoleLogEntry>,
    isExpanded: Boolean,
    onExpandToggle: () -> Unit,
    onClear: () -> Unit,
    onRunScript: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    allowInput: Boolean = true
) {
    var scriptInput by remember { mutableStateOf("") }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motion = progressMotionEnabled()
    val showLatest by remember(listState) { derivedStateOf { listState.canScrollForward && !listState.isScrollInProgress } }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val timeFormat = remember { java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.getDefault()) }

    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var level by remember { mutableStateOf<ConsoleLevel?>(null) }
    val term = if (isExpanded) query.trim() else ""
    val filter = if (isExpanded) level else null
    val filtering = term.isNotBlank() || filter != null
    val visibleEntries = if (!filtering) consoleMessages else consoleMessages.filter {
        (filter == null || it.level == filter) &&
            (term.isBlank() || it.message.contains(term, true) || it.source.contains(term, true) || it.level.name.contains(term, true))
    }
    fun ConsoleLogEntry.location(): String {
        val file = source.removePrefix("https://appassets.androidplatform.net/").trimEnd('/')
        return if (file.isEmpty()) lineNumber.toString() else "$file:$lineNumber"
    }
    var detail by remember { mutableStateOf<ConsoleLogEntry?>(null) }
    fun run() {
        if (scriptInput.isBlank()) return
        onRunScript(scriptInput)
        scriptInput = ""
    }
    fun copy(text: String, notice: String) {
        clipboardManager.setText(AnnotatedString(text))
        Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
    }
    fun ConsoleLogEntry.formatted() =
        "[${timeFormat.format(Date(timestamp))}] [$level] $message ($source:$lineNumber)"

    FollowLogTail(
        state = listState,
        count = visibleEntries.size,
        last = visibleEntries.lastOrNull(),
        filter = if (filtering) term to filter else null
    )
    val rotation by animateFloatAsState(
        if (isExpanded) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "consoleExpand"
    )
    val height = if (isExpanded) 460.dp else if (allowInput) 272.dp else 208.dp
    Surface(
        modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).height(height),
        color = colors.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp))
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(Strings.console, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMediumEmphasized)
                if (!isExpanded) {
                    val issues = consoleMessages.count { it.level == ConsoleLevel.ERROR || it.level == ConsoleLevel.WARNING }
                    if (issues > 0) Badge(containerColor = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer) { Text(issues.toString()) }
                }
                IconButton(
                    enabled = visibleEntries.isNotEmpty(),
                    onClick = { copy(visibleEntries.joinToString("\n") { it.formatted() }, if (filtering) Strings.msgCopied else Strings.copiedAllLogs) },
                    shapes = IconButtonDefaults.shapes()
                ) { Icon(Icons.Outlined.ContentCopy, if (filtering) Strings.copy else Strings.copyAll) }
                IconButton(onClick = { query = ""; level = null; onClear() }, enabled = consoleMessages.isNotEmpty(), shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Outlined.Delete, Strings.clear)
                }
                FilledTonalIconToggleButton(checked = isExpanded, onCheckedChange = { onExpandToggle() },
                    shapes = IconButtonDefaults.toggleableShapes()) {
                    Icon(Icons.Filled.ExpandLess, if (isExpanded) Strings.collapse else Strings.expand, Modifier.rotate(rotation))
                }
                IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Filled.Close, Strings.close) }
            }
            if (isExpanded && (consoleMessages.isNotEmpty() || query.isNotEmpty() || level != null)) {
                WtaSearchField(query, { query = it }, Modifier.padding(horizontal = 12.dp))
                val counts = consoleMessages.groupingBy { it.level }.eachCount()
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WtaChip(level == null, { level = null }, "${Strings.all} · ${consoleMessages.size}", showSelectedCheck = false)
                    ConsoleLevel.entries.forEach { type ->
                        val count = counts[type] ?: 0
                        if (count > 0 || type == level) {
                            WtaChip(type == level, { level = type }, "${type.name} · $count", showSelectedCheck = false)
                        }
                    }
                }
            }
            if (visibleEntries.isEmpty()) {
                Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Terminal, null, tint = colors.primary)
                    Text(if (consoleMessages.isEmpty()) Strings.noConsoleMessages else Strings.noSearchResult, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(visibleEntries.size) { index ->
                            val entry = visibleEntries[index]
                            val icon = when (entry.level) {
                                ConsoleLevel.ERROR -> Icons.Filled.Error
                                ConsoleLevel.WARNING -> Icons.Filled.Warning
                                ConsoleLevel.DEBUG -> Icons.Filled.BugReport
                                ConsoleLevel.INFO -> Icons.Filled.Info
                                ConsoleLevel.LOG -> Icons.Filled.Description
                            }
                            val ink = when (entry.level) {
                                ConsoleLevel.ERROR -> colors.error
                                ConsoleLevel.WARNING -> colors.tertiary
                                ConsoleLevel.INFO -> colors.primary
                                else -> colors.onSurfaceVariant
                            }
                            ListItem(
                                onClick = { detail = entry },
                                shapes = ListItemDefaults.segmentedShapes(index, visibleEntries.size),
                                colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow,
                                    contentColor = colors.onSurface, leadingContentColor = ink,
                                    trailingContentColor = colors.onSurfaceVariant, supportingContentColor = colors.onSurfaceVariant),
                                leadingContent = { Icon(icon, entry.level.name, Modifier.size(20.dp)) },
                                supportingContent = {
                                    Text("${timeFormat.format(Date(entry.timestamp))}  ${entry.location()}",
                                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                trailingContent = {
                                    IconButton(onClick = { copy(entry.message, Strings.msgCopied) }, shapes = IconButtonDefaults.shapes()) {
                                        Icon(Icons.Outlined.ContentCopy, Strings.copy, Modifier.size(18.dp))
                                    }
                                }
                            ) {
                                Text(entry.message, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                                    maxLines = if (isExpanded) 6 else 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showLatest && !filtering,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 6.dp),
                        enter = WtaPopIn, exit = WtaPopOut
                    ) {
                        FilledTonalIconButton(
                            onClick = { scope.launch { listState.scrollToLogTail(visibleEntries.lastIndex, motion) } },
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, Strings.agentJumpToLatest)
                        }
                    }
                }
            }
            if (allowInput) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WtaTextField(
                        scriptInput, { scriptInput = it }, Modifier.weight(1f),
                        label = null,
                        placeholder = { Text(Strings.inputJavaScript, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Outlined.Terminal, null, tint = colors.primary) },
                        singleLine = true, shape = CircleShape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { run() }),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    )
                    FilledIconButton(onClick = ::run, enabled = scriptInput.isNotBlank(), shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Filled.PlayArrow, Strings.run)
                    }
                }
            }
        }
    }
    detail?.let { entry ->
        WtaSheet(onDismiss = { detail = null }) { close ->
            WtaLineViewer(
                text = entry.message,
                title = Strings.logDetails,
                onClose = { close { detail = null } },
                modifier = Modifier.fillMaxWidth().fillMaxHeight(.86f),
                subtitle = "${entry.level}  ·  ${timeFormat.format(Date(entry.timestamp))}  ·  ${entry.location()}",
                copyText = entry.formatted()
            )
        }
    }
}
