@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import com.webtoapp.ui.theme.LocalShowDescriptions

private data class TimedText(val text: String, val time: Long?, val translation: String? = null)
private data class AlignmentDraft(val lines: List<TimedText>, val cursor: Int)

private fun reconcileLyrics(previous: List<TimedText>, text: List<String>): List<TimedText> {
    val prefix = previous.indices.takeWhile { previous[it].text == text.getOrNull(it) }.size
    var suffix = 0
    while (suffix < minOf(previous.size, text.size) - prefix &&
        previous[previous.lastIndex - suffix].text == text[text.lastIndex - suffix]) suffix++
    val old = previous.subList(prefix, previous.size - suffix)
    val replacement = text.subList(prefix, text.size - suffix)
    val occurrences = old.groupBy { it.text }.mapValues { ArrayDeque(it.value) }
    val retained = replacement.map { line -> occurrences[line]?.removeFirstOrNull() }
    val used = retained.filterNotNull().toSet()
    return previous.take(prefix) + replacement.mapIndexed { index, line ->
        retained[index] ?: old.getOrNull(index)?.takeIf { it !in used && old.size == replacement.size }
            ?.copy(text = line) ?: TimedText(line, null)
    } + previous.takeLast(suffix)
}

@Composable
fun ManualLrcAlignerDialog(
    bgm: BgmItem,
    existingLrc: LrcData? = null,
    onDismiss: () -> Unit,
    onSave: (LrcData) -> Unit
) {
    val audio = rememberLyricSession(bgm.path)
    val original = remember(existingLrc) { existingLrc?.lines.orEmpty().map { TimedText(it.text, it.startTime, it.translation) } }
    val originalText = remember(original) { original.joinToString("\n") { it.text } }
    var text by remember(originalText) { mutableStateOf(originalText) }
    val input = remember(text) { text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList() }
    var step by remember { mutableIntStateOf(if (original.isEmpty()) 0 else 1) }
    var draft by remember(original) { mutableStateOf(AlignmentDraft(original, 0)) }
    val undo = remember { mutableStateListOf<AlignmentDraft>() }
    val redo = remember { mutableStateListOf<AlignmentDraft>() }
    var editing by remember { mutableStateOf<Int?>(null) }
    val lines = draft.lines
    val aligned = lines.count { it.time != null }
    val invalid = remember(lines) {
        var last = -1L
        lines.indexOfFirst { line ->
            val stamp = line.time ?: return@indexOfFirst false
            val outOfOrder = stamp <= last
            last = stamp
            outOfOrder
        }
    }
    val complete = lines.isNotEmpty() && aligned == lines.size && invalid < 0
    fun stamp(index: Int, time: Long?, advance: Boolean) {
        val before = draft
        val next = before.lines.toMutableList()
        next[index] = next[index].copy(time = time)
        val cursor = if (advance) {
            next.indices.firstOrNull { it > index && next[it].time == null }
                ?: next.indexOfFirst { it.time == null }.takeIf { it >= 0 }
                ?: (index + 1).coerceAtMost(next.lastIndex)
        } else index
        if (before.lines != next) {
            if (undo.size >= 100) undo.removeAt(0)
            undo.add(before)
            redo.clear()
        }
        draft = AlignmentDraft(next, cursor)
    }
    val dirty = originalText != text || lines != original
    LyricWorkspace(bgm, audio, dirty, onDismiss, onSave) { close, save ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            WtaIconButton(close, Icons.Outlined.Close, Strings.close)
            if (step > 0) WtaIconButton({ audio.pause(); step-- }, Icons.AutoMirrored.Outlined.ArrowBack,
                Strings.previousStep, enabled = !audio.saving)
            Column(Modifier.weight(1f)) {
                Text(listOf(Strings.inputLyrics, Strings.timeAlignment, Strings.previewConfirm)[step],
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(bgm.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                enabled = !audio.saving && (if (step == 0) input.isNotEmpty() else complete),
                onClick = {
                    audio.pause()
                    when (step) {
                        0 -> {
                            if (input != lines.map { it.text }) {
                                val merged = reconcileLyrics(lines, input)
                                draft = AlignmentDraft(merged, merged.indexOfFirst { it.time == null }.coerceAtLeast(0))
                                undo.clear()
                                redo.clear()
                            }
                            step = 1
                        }
                        1 -> {
                            audio.seek(0)
                            step = 2
                        }
                        else -> save((existingLrc ?: LrcData()).copy(lines = lines.mapIndexed { index, line ->
                            val start = requireNotNull(line.time)
                            LrcLine(start, lines.getOrNull(index + 1)?.time ?: start + 5000, line.text, line.translation)
                        }))
                    }
                }
            ) {
                if (audio.saving) WtaLoadingIndicator(size = 20.dp)
                else Text(if (step == 2) Strings.saveLrc else Strings.nextStep)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { index ->
                val width by animateDpAsState(if (step == index) 24.dp else 8.dp,
                    MaterialTheme.motionScheme.fastSpatialSpec(), label = "alignmentStep")
                val fill by animateColorAsState(if (index <= step) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.motionScheme.fastEffectsSpec(), label = "alignmentStage")
                Spacer(Modifier.size(width.coerceAtLeast(4.dp), 7.dp).background(fill, CircleShape))
            }
            Spacer(Modifier.weight(1f))
            Text(if (step == 0) Strings.totalLinesCount.format(input.size) else "$aligned / ${lines.size}",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        val motion = MaterialTheme.motionScheme
        AnimatedContent(step, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            transitionSpec = { wtaPanelTransform(motion, targetState > initialState) },
            label = "alignmentPage") { page ->
            when (page) {
                0 -> Column(Modifier.fillMaxSize().padding(bottom = 12.dp)) {
                    if (LocalShowDescriptions.current) Text(Strings.inputLyricsHint,
                        Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WtaTextField(text, { text = it }, Modifier.fillMaxWidth().weight(1f),
                        placeholder = Strings.lyricsPlaceholder)
                }
                else -> {
                    val preview = page == 2
                    val state = rememberLazyListState()
                    val animate = progressMotionEnabled()
                    val ordered = preview && complete
                    val playingIndex by remember(lines, audio, ordered) {
                        derivedStateOf {
                            val position = audio.position
                            if (ordered) {
                                val match = lines.binarySearchBy(position) { it.time ?: Long.MAX_VALUE }
                                if (match >= 0) match else -match - 2
                            } else lines.indexOfLast { it.time?.let { time -> time <= position } == true }
                        }
                    }
                    val target = if (preview) playingIndex else draft.cursor
                    LaunchedEffect(target) {
                        if (target >= 0) {
                            val top = (target - 1).coerceAtLeast(0)
                            if (animate) state.animateScrollToItem(top) else state.scrollToItem(top)
                        }
                    }
                    Column(Modifier.fillMaxSize()) {
                        if (!preview) {
                            val fraction by animateFloatAsState(aligned.toFloat() / lines.size.coerceAtLeast(1),
                                MaterialTheme.motionScheme.fastEffectsSpec(), label = "alignedLines")
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            if (invalid >= 0) TextButton(onClick = { editing = invalid }) {
                                Text("${invalid + 1} · ${Strings.lyricTimeOrder}", color = MaterialTheme.colorScheme.error)
                            } else if (LocalShowDescriptions.current) Text(Strings.alignmentHint,
                                Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state,
                            verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                            itemsIndexed(lines) { index, line ->
                                val selected = target == index
                                val colors = MaterialTheme.colorScheme
                                val accent = when {
                                    index == invalid -> colors.onErrorContainer
                                    selected -> colors.onPrimaryContainer
                                    else -> colors.onSurfaceVariant
                                }
                                val fill by animateColorAsState(when {
                                    index == invalid -> colors.errorContainer
                                    selected -> colors.primaryContainer
                                    else -> colors.background
                                },
                                    MaterialTheme.motionScheme.fastEffectsSpec(), label = "alignedSelection")
                                Surface(onClick = {
                                    if (preview) line.time?.let(audio::seek) else draft = draft.copy(cursor = index)
                                }, shape = MaterialTheme.shapes.large, color = fill,
                                    contentColor = if (selected || index == invalid) accent else colors.onSurface) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = {
                                            if (preview) line.time?.let(audio::seek) else editing = index
                                        }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                            Text(line.time?.let(::editableStamp) ?: "— ${index + 1}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr),
                                                color = accent)
                                        }
                                        Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp)) {
                                            Text(line.text, style = if (selected) MaterialTheme.typography.titleMedium
                                                else MaterialTheme.typography.bodyMedium)
                                            line.translation?.let { translation ->
                                                Text(translation, style = MaterialTheme.typography.bodySmall,
                                                    color = if (selected || index == invalid) accent else colors.onSurfaceVariant)
                                            }
                                        }
                                        when {
                                            playingIndex == index && audio.playing -> Icon(Icons.Outlined.GraphicEq, null, tint = accent)
                                            !preview && selected && line.time != null -> Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = accent)
                                            !preview && line.time == null -> Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = accent)
                                            else -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (step == 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                WtaIconButton({
                    redo.add(draft)
                    draft = undo.removeAt(undo.lastIndex)
                }, Icons.AutoMirrored.Outlined.Undo, Strings.undo, enabled = undo.isNotEmpty())
                WtaIconButton({
                    undo.add(draft)
                    draft = redo.removeAt(redo.lastIndex)
                }, Icons.AutoMirrored.Outlined.Redo, Strings.redo, enabled = redo.isNotEmpty())
                WtaIconButton({ stamp(draft.cursor, null, false) }, Icons.Outlined.RestartAlt, Strings.reTap,
                    enabled = lines.getOrNull(draft.cursor)?.time != null)
                Button(
                    onClick = rememberHapticClick { stamp(draft.cursor, audio.snapshot() / 10 * 10, true) },
                    enabled = audio.ready && lines.isNotEmpty(), modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes()
                ) {
                    Icon(Icons.Outlined.TouchApp, null)
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.tap)
                }
            }
        }
        if (step > 0) LyricTransport(audio, Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            WtaIconButton({ audio.seek(audio.position - 3000) }, Icons.Outlined.Replay, Strings.rewind3s,
                enabled = audio.ready && audio.position > 0)
        }
    }
    editing?.let { index ->
        val line = lines[index]
        LyricTimeDialog(line.text, line.time ?: audio.position, audio, { editing = null }) {
            stamp(index, it, false)
            editing = null
        }
    }
}
