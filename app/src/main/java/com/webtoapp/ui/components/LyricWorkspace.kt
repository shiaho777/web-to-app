@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.BgmItem
import com.webtoapp.data.model.LrcData
import com.webtoapp.ui.design.*
import com.webtoapp.ui.shared.PlaybackButton
import com.webtoapp.util.BgmStorage
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun lyricTime(ms: Long): String =
    "%02d:%02d.%02d".format(Locale.ROOT, ms / 60000, ms / 1000 % 60, ms % 1000 / 10)

internal fun editableStamp(ms: Long): String =
    if (ms % 10 == 0L) lyricTime(ms) else lyricTime(ms) + (ms % 10)

private val stampPattern = Regex("""(\d{1,5}):([0-5]\d)(?:[.,](\d{1,3}))?""")

private fun parseStamp(text: String): Long? {
    val (_, minutes, seconds, fraction) = stampPattern.matchEntire(text.trim())?.groupValues ?: return null
    return minutes.toLong() * 60000 + seconds.toLong() * 1000 + fraction.padEnd(3, '0').toLong()
}

@Stable
internal class LyricSession {
    var player by mutableStateOf<MediaPlayer?>(null)
    var completed by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var duration by mutableLongStateOf(0L)
    var position by mutableLongStateOf(0L)
    var failed by mutableStateOf(false)
    var attempt by mutableIntStateOf(0)
    var saving by mutableStateOf(false)
    var saveFailed by mutableStateOf(false)
    var leaving by mutableStateOf(false)
    val ready get() = player != null && !failed

    fun pause() {
        if (playing && ready) player?.pause()
        playing = false
    }

    fun toggle() {
        val audio = player ?: return
        if (!ready) return
        if (playing) pause() else {
            if (position >= duration) seek(0)
            completed = false
            audio.start()
            playing = true
        }
    }

    fun seek(time: Long) {
        if (!ready) return
        position = time.coerceIn(0L, duration)
        if (android.os.Build.VERSION.SDK_INT >= 26) player?.seekTo(position, MediaPlayer.SEEK_CLOSEST)
        else player?.seekTo(position.toInt())
    }

    fun snapshot(): Long = if (playing && ready) player?.currentPosition?.toLong() ?: position else position
}

@Composable
internal fun rememberLyricSession(path: String, trackPosition: Boolean = true): LyricSession {
    val context = LocalContext.current
    val session = remember(path) { LyricSession() }
    DisposableEffect(session, session.attempt) {
        val audio = MediaPlayer()
        session.failed = false
        audio.setOnPreparedListener {
            session.duration = it.duration.toLong().coerceAtLeast(0)
            session.player = it
            if (session.position > 0L) session.seek(session.position)
        }
        audio.setOnCompletionListener {
            session.playing = false
            session.position = session.duration
            session.completed = true
        }
        audio.setOnErrorListener { _, what, extra ->
            AppLogger.e("LyricSession", "Player failed $what / $extra")
            session.playing = false
            session.failed = true
            true
        }
        try {
            when {
                path.startsWith("asset:///") -> context.assets.openFd(path.removePrefix("asset:///")).use {
                    audio.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
                path.startsWith("content:") || path.startsWith("file:") -> audio.setDataSource(context, Uri.parse(path))
                else -> audio.setDataSource(path)
            }
            audio.prepareAsync()
        } catch (failure: Exception) {
            AppLogger.e("LyricSession", "Cannot open audio", failure)
            session.failed = true
        }
        onDispose {
            audio.setOnPreparedListener(null)
            audio.setOnCompletionListener(null)
            audio.setOnErrorListener(null)
            audio.release()
            session.playing = false
            session.player = null
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { session.pause() }
    LaunchedEffect(session, session.playing, trackPosition) {
        while (trackPosition && session.playing && session.ready) {
            session.position = session.snapshot()
            delay(50)
        }
    }
    return session
}

@Composable
internal fun LyricWorkspace(
    bgm: BgmItem,
    session: LyricSession,
    dirty: Boolean,
    onDismiss: () -> Unit,
    onSave: (LrcData) -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit, save: (LrcData) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun close() {
        if (session.saving) return
        session.pause()
        if (dirty) session.leaving = true else onDismiss()
    }
    fun save(data: LrcData) {
        if (session.saving) return
        session.pause()
        session.saving = true
        session.saveFailed = false
        scope.launch {
            val saved = withContext(Dispatchers.IO) { BgmStorage.saveLrc(context, bgm.path, data) }
            session.saving = false
            if (saved) onSave(data) else session.saveFailed = true
        }
    }
    WorkspaceDialog(onDismissRequest = ::close, dismissEnabled = !session.saving) {
        Column(Modifier.fillMaxSize().imePadding()) {
            AnimatedVisibility(session.saveFailed || session.failed, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (session.saveFailed) Strings.saveFailed else Strings.loadFailed,
                        Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    if (session.failed) TextButton(onClick = { session.attempt++ }) { Text(Strings.retry) }
                }
            }
            if (session.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            content(::close, ::save)
        }
    }
    if (session.leaving) WtaAlertDialog(
        title = Strings.unsavedChangesTitle,
        text = Strings.unsavedChangesMessage,
        onDismissRequest = { session.leaving = false },
        dismissButton = { TextButton(onClick = { session.leaving = false }) { Text(Strings.cancel) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(Strings.discardChanges, color = MaterialTheme.colorScheme.error) } }
    )
}

@Composable
internal fun LyricTransport(
    session: LyricSession,
    modifier: Modifier = Modifier,
    skipSeconds: Int = 5,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val skip = skipSeconds * 1000L
    var scrub by remember(session) { mutableStateOf<Long?>(null) }
    val clock = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr)
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = WtaDefaults.floatingContainer,
        shadowElevation = 3.dp) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(lyricTime(scrub ?: session.position), style = clock,
                    color = if (scrub != null) colors.primary else colors.onSurface)
                Slider(
                    value = (scrub ?: session.position).toFloat().coerceIn(0f, session.duration.coerceAtLeast(1L).toFloat()),
                    valueRange = 0f..session.duration.coerceAtLeast(1L).toFloat(),
                    enabled = session.ready && session.duration > 0,
                    modifier = Modifier.weight(1f),
                    onValueChange = { scrub = it.toLong() },
                    onValueChangeFinished = { scrub?.let(session::seek); scrub = null }
                )
                Text(lyricTime(session.duration), style = clock, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                WtaIconButton({ session.seek(session.position - skip) },
                    if (skipSeconds == 10) Icons.Outlined.Replay10 else Icons.Outlined.Replay5,
                    if (skipSeconds == 10) Strings.backward10s else Strings.lrcBackward5s, enabled = session.ready && session.position > 0)
                if (session.ready) PlaybackButton(session.playing, session::toggle, 48.dp)
                else Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (session.failed) WtaIconButton({ session.attempt++ }, Icons.Outlined.Refresh, Strings.retry)
                    else WtaLoadingIndicator(size = 26.dp)
                }
                WtaIconButton({ session.seek(session.position + skip) },
                    if (skipSeconds == 10) Icons.Outlined.Forward10 else Icons.Outlined.Forward5,
                    if (skipSeconds == 10) Strings.forward10s else Strings.lrcForward5s, enabled = session.ready && session.position < session.duration)
                actions()
            }
        }
    }
}

@Composable
internal fun LyricTimeDialog(
    title: String,
    initial: Long,
    session: LyricSession,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var raw by rememberSaveable { mutableStateOf(editableStamp(initial)) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    val stride = listOf(10L, 100L, 1000L)[step]
    val maximum = session.duration.takeIf { it > 0 } ?: Int.MAX_VALUE.toLong()
    val value = parseStamp(raw)?.takeIf { it <= maximum }
    WtaAlertDialog(
        title = Strings.lrcTimeAdjust,
        onDismissRequest = onDismiss,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title.ifBlank { Strings.lrcEmptyLine }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                WtaTextField(raw, { raw = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = "00:00.00", isError = value == null,
                    supportingText = if (value == null) "00:00.00 – ${editableStamp(maximum)}" else null,
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace,
                        textDirection = TextDirection.Ltr),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { value?.let(onConfirm) }))
                WtaAdaptiveChoices(listOf("10 ms", "100 ms", "1 s"), step, true) { step = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WtaStepButton(Icons.Outlined.Remove, "− $stride ms", value != null && value > 0) {
                        raw = editableStamp(((value ?: 0L) - stride).coerceAtLeast(0))
                    }
                    TextButton(modifier = Modifier.weight(1f), enabled = session.ready, onClick = {
                        raw = editableStamp(session.snapshot())
                    }) { Text(Strings.setAsCurrent) }
                    WtaStepButton(Icons.Outlined.Add, "+ $stride ms", value != null && value < maximum) {
                        raw = editableStamp(((value ?: 0L) + stride).coerceAtMost(maximum))
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { value?.let(onConfirm) }, enabled = value != null) { Text(Strings.btnConfirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancel) } }
    )
}
