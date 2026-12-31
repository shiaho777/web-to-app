@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.BgmItem
import com.webtoapp.data.model.LrcData
import com.webtoapp.data.model.LrcLine
import com.webtoapp.ui.design.*

private data class LyricRow(val id: Int, val line: LrcLine)
private data class LyricDraft(val rows: List<LyricRow>, val selection: Int?)

@Composable
fun LrcEditorDialog(
    bgm: BgmItem,
    lrcData: LrcData,
    onDismiss: () -> Unit,
    onSave: (LrcData) -> Unit
) {
    val audio = rememberLyricSession(bgm.path)
    val initial = remember(lrcData) {
        lrcData.lines.sortedBy { it.startTime }.mapIndexed { index, line -> LyricRow(index, line) }
    }
    var draft by remember(initial) { mutableStateOf(LyricDraft(initial, null)) }
    val undo = remember(initial) { mutableStateListOf<LyricDraft>() }
    val redo = remember(initial) { mutableStateListOf<LyricDraft>() }
    var typing by remember { mutableStateOf<Int?>(null) }
    var nextId by remember(initial) { mutableIntStateOf(initial.size) }
    var timing by remember { mutableStateOf<Int?>(null) }
    var follow by remember { mutableStateOf(true) }
    val list = rememberLazyListState()
    val dragging by list.interactionSource.collectIsDraggedAsState()
    val animate = progressMotionEnabled()
    val rows = draft.rows
    val selected = rows.indexOfFirst { it.id == draft.selection }
    val current by remember(rows, audio) {
        derivedStateOf {
            val match = rows.binarySearchBy(audio.position) { it.line.startTime }
            if (match >= 0) match else -match - 2
        }
    }
    LaunchedEffect(dragging) { if (dragging) follow = false }
    var locate by remember { mutableIntStateOf(0) }
    val target = when {
        selected >= 0 -> selected
        follow && audio.playing && current >= 0 -> (current - 2).coerceAtLeast(0)
        else -> -1
    }
    LaunchedEffect(target, draft.selection, locate) {
        if (target >= 0 && !dragging) {
            if (animate) list.animateScrollToItem(target) else list.scrollToItem(target)
        }
    }
    fun update(next: LyricDraft, input: Int? = null) {
        if (next == draft || audio.saving) return
        if (input == null || input != typing) {
            if (undo.size >= 80) undo.removeAt(0)
            undo.add(draft)
        }
        typing = input
        redo.clear()
        draft = next
    }
    fun change(id: Int, input: Boolean = false, translated: Boolean = false, transform: (LrcLine) -> LrcLine) {
        val next = draft.rows.map { if (it.id == id) it.copy(line = transform(it.line)) else it }
        update(LyricDraft(if (input) next else next.sortedBy { it.line.startTime }, id), if (translated) id.inv() else if (input) id else null)
    }
    fun move(index: Int, to: Int) {
        if (to !in rows.indices) return
        val a = rows[index]
        val b = rows[to]
        val next = rows.toMutableList()
        next[index] = b.copy(line = b.line.copy(startTime = a.line.startTime))
        next[to] = a.copy(line = a.line.copy(startTime = b.line.startTime))
        update(LyricDraft(next, a.id))
    }
    fun add() {
        val taken = rows.mapTo(hashSetOf()) { it.line.startTime }
        var stamp = audio.snapshot() / 10 * 10
        while (stamp in taken) stamp += 10
        if (audio.duration > 0 && stamp > audio.duration) {
            stamp = audio.duration / 10 * 10
            while (stamp in taken && stamp > 0) stamp -= 10
        }
        val row = LyricRow(nextId++, LrcLine(stamp, stamp + 5000, ""))
        audio.pause()
        update(LyricDraft((rows + row).sortedBy { it.line.startTime }, row.id))
    }
    val dirty = rows != initial
    val blank = rows.indexOfFirst { it.line.text.isBlank() }
    val duplicate = rows.indices.firstOrNull { it > 0 && rows[it - 1].line.startTime == rows[it].line.startTime }
    val problem = if (blank >= 0) blank else duplicate

    LyricWorkspace(bgm, audio, dirty, onDismiss, onSave) { close, save ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            WtaIconButton(close, Icons.Outlined.Close, Strings.close)
            Column(Modifier.weight(1f)) {
                Text(Strings.editLrc, style = MaterialTheme.typography.titleMedium)
                Text(bgm.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            WtaIconButton({
                typing = null
                redo.add(draft)
                draft = undo.removeAt(undo.lastIndex)
            }, Icons.AutoMirrored.Outlined.Undo, Strings.undo, enabled = undo.isNotEmpty() && !audio.saving)
            WtaIconButton({
                typing = null
                undo.add(draft)
                draft = redo.removeAt(redo.lastIndex)
            }, Icons.AutoMirrored.Outlined.Redo, Strings.redo, enabled = redo.isNotEmpty() && !audio.saving)
            WtaIconButton({
                save(lrcData.copy(lines = rows.mapIndexed { i, row ->
                    row.line.copy(endTime = rows.getOrNull(i + 1)?.line?.startTime ?: (row.line.startTime + 5000))
                }))
            }, Icons.Outlined.Save, Strings.lrcSave, enabled = dirty && !audio.saving && problem == null &&
                rows.isNotEmpty(), tonal = true)
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (problem == null) {
                Text(Strings.lrcLineCount.format(rows.size), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val message = if (blank >= 0) Strings.lrcEmptyLine else Strings.lyricTimeConflict
                TextButton(onClick = {
                    val row = rows[problem]
                    typing = null
                    draft = draft.copy(selection = row.id)
                    locate++
                    if (blank < 0) timing = row.id
                }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                    Text("${problem + 1} · $message", color = MaterialTheme.colorScheme.error, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (audio.playing && (!follow || selected >= 0)) WtaIconButton({
                draft = draft.copy(selection = null)
                typing = null
                follow = true
            }, Icons.Outlined.MyLocation, Strings.previewLyrics, enabled = audio.playing)
            TextButton(onClick = ::add, enabled = !audio.saving) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Text(Strings.lrcAddLine)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(rows, key = { _, item -> item.id }) { index, row ->
                val line = row.line
                val active = draft.selection == row.id
                val colors = MaterialTheme.colorScheme
                val highlighted = !active && current == index && (audio.playing || audio.position > 0L)
                val accent = when {
                    highlighted -> colors.onPrimaryContainer
                    active -> colors.primary
                    else -> colors.onSurfaceVariant
                }
                val fill by animateColorAsState(
                    when {
                        active -> colors.surfaceContainer
                        highlighted -> colors.primaryContainer
                        else -> colors.background
                    }, MaterialTheme.motionScheme.fastEffectsSpec(), label = "lyricSelection")
                Surface(onClick = {
                    typing = null
                    draft = draft.copy(selection = if (active) null else row.id)
                }, modifier = Modifier.animateItem().fillMaxWidth(), shape = MaterialTheme.shapes.large, color = fill,
                    contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface) {
                    Column(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).padding(horizontal = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { audio.seek(line.startTime) }, enabled = audio.ready,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(editableStamp(line.startTime), color = accent, style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr))
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 5.dp)) {
                                Text(if (active) "${index + 1} · ${Strings.lrcTimeAdjust}" else line.text.ifBlank { Strings.lrcEmptyLine },
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (active || highlighted) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
                                if (!active) line.translation?.let {
                                    Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                        color = if (highlighted) colors.onPrimaryContainer else colors.onSurfaceVariant)
                                }
                            }
                            if (index == current && audio.playing) Icon(Icons.Outlined.GraphicEq, null, tint = accent)
                        }
                        if (active) {
                            WtaTextField(line.text, { text -> change(row.id, true) { it.copy(text = text) } },
                                Modifier.fillMaxWidth(), singleLine = true, label = Strings.translateOriginalAction, placeholder = Strings.lrcEmptyLine,
                                isError = line.text.isBlank(), enabled = !audio.saving)
                            var translating by remember(row.id) { mutableStateOf(!line.translation.isNullOrEmpty()) }
                            if (translating || !line.translation.isNullOrEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                WtaTextField(line.translation.orEmpty(), { text ->
                                    change(row.id, input = true, translated = true) { it.copy(translation = text.ifEmpty { null }) }
                                }, Modifier.fillMaxWidth(), singleLine = true, label = Strings.lyricTranslationText,
                                    enabled = !audio.saving)
                            } else {
                                TextButton(onClick = { translating = true }) {
                                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                                    Text(Strings.lyricTranslationText)
                                }
                            }
                            FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                WtaIconButton({ timing = row.id }, Icons.Outlined.Schedule, Strings.lrcTimeAdjust, tonal = true)
                                WtaIconButton({ change(row.id) { it.copy(startTime = audio.snapshot() / 10 * 10) } },
                                    Icons.Outlined.Timer, Strings.setAsCurrent, enabled = audio.ready)
                                WtaIconButton({ move(index, index - 1) }, Icons.Outlined.KeyboardArrowUp, Strings.lrcMoveUp, enabled = index > 0)
                                WtaIconButton({ move(index, index + 1) }, Icons.Outlined.KeyboardArrowDown, Strings.lrcMoveDown, enabled = index < rows.lastIndex)
                                WtaIconButton({ update(LyricDraft(rows.filterNot { it.id == row.id }, null)) },
                                    Icons.Outlined.Delete, Strings.delete)
                            }
                        }
                    }
                }
            }
        }
        LyricTransport(audio, Modifier.padding(10.dp))
    }
    rows.find { it.id == timing }?.let { row ->
        LyricTimeDialog(row.line.text, row.line.startTime, audio, { timing = null }) { stamp ->
            change(row.id) { it.copy(startTime = stamp) }
            timing = null
        }
    }
}
