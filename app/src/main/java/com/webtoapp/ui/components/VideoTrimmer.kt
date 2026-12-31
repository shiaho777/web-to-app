package com.webtoapp.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaStepButton
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTrimmer(
    videoPath: String,
    startMs: Long,
    endMs: Long,
    videoDurationMs: Long,
    onTrimChange: (startMs: Long, endMs: Long, totalDurationMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onTrimChange)
    val latestStart by rememberUpdatedState(startMs)
    val latestEnd by rememberUpdatedState(endMs)
    var retry by remember(videoPath) { mutableIntStateOf(0) }
    var startSelected by rememberSaveable(videoPath) { mutableStateOf(true) }
    var total by remember(videoPath) { mutableLongStateOf(videoDurationMs.coerceAtLeast(0L)) }
    var frame by remember(videoPath) { mutableStateOf<Bitmap?>(null) }
    var error by remember(videoPath) { mutableStateOf<String?>(null) }
    var ready by remember(videoPath) { mutableStateOf(false) }
    val minimum = minOf(1000L, total)
    val start = startMs.coerceIn(0L, total - minimum)
    val end = endMs.coerceIn(start + minimum, total)
    val position = if (startSelected) start else end
    val preview by rememberUpdatedState(if (startSelected) start else (end - 1).coerceAtLeast(start))
    LaunchedEffect(videoPath, retry) {
        ready = false
        error = null
        frame = null
        val reader = MediaMetadataRetriever()
        try {
            val duration = withContext(Dispatchers.IO) {
                when {
                    videoPath.startsWith("content://") || videoPath.startsWith("file:") ->
                        reader.setDataSource(context, Uri.parse(videoPath))
                    File(videoPath).isFile -> reader.setDataSource(videoPath)
                    else -> throw java.io.FileNotFoundException(videoPath)
                }
                reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }
            if (duration <= 0L) {
                error = Strings.loadFailed
                return@LaunchedEffect
            }
            val from = latestStart.coerceIn(0, (duration - 1000L).coerceAtLeast(0))
            val to = if (videoDurationMs <= 0L) duration else latestEnd.coerceIn(minOf(from + 1000L, duration), duration)
            if (from != latestStart || to != latestEnd || duration != videoDurationMs) change(from, to, duration)
            total = duration
            ready = true
            snapshotFlow { preview }.collectLatest { target ->
                if (frame != null) delay(80)
                val decoded = withContext(Dispatchers.IO) {
                    val time = target.coerceIn(0, duration - 1) * 1000L
                    if (Build.VERSION.SDK_INT >= 27) {
                        reader.getScaledFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST, 960, 540)
                    } else reader.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST)
                }
                frame = decoded
                error = if (decoded == null) Strings.loadFailed else null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.e("VideoTrimmer", "Cannot read video", failure)
            error = if (failure is java.io.FileNotFoundException) Strings.videoFileNotExist else Strings.loadFailed
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    reader.release()
                } catch (failure: java.io.IOException) {
                    AppLogger.e("VideoTrimmer", "Cannot close video", failure)
                }
            }
        }
    }

    fun move(first: Boolean, time: Long) {
        startSelected = first
        val from = if (first) time.coerceIn(0, end - minimum) else start
        val to = if (first) end else time.coerceIn(start + minimum, total)
        if (from != start || to != end) change(from, to, total)
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(max = 226.dp).aspectRatio(16f / 9)
            .clip(MaterialTheme.shapes.large).background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center) {
            val image = frame
            when {
                error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error.orEmpty(), color = colors.error)
                    TextButton(onClick = { retry++ }) { Text(Strings.retry) }
                }
                image == null -> WtaLoadingIndicator(size = 30.dp)
                else -> Image(image.asImageBitmap(), Strings.videoPreview,
                    Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            if (ready && error == null) {
                Surface(Modifier.align(Alignment.BottomEnd).padding(8.dp), shape = MaterialTheme.shapes.medium,
                    color = colors.inverseSurface) {
                    Text(formatTime(position), Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum",
                            textDirection = TextDirection.Ltr), color = colors.inverseOnSurface)
                }
            }
        }
        if (!ready) return@Column
        val labels = listOf(Strings.buildLogStartTime, Strings.buildLogEndTime)
        val selected = if (startSelected) 0 else 1
        WtaAdaptiveChoices(listOf("${labels[0]}  ${formatTime(start)}", "${labels[1]}  ${formatTime(end)}"),
            selected, true) { startSelected = it == 0 }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WtaStepButton(Icons.Outlined.Remove, "− ${labels[selected]}",
                if (startSelected) start > 0 else end > start + minimum) { move(startSelected, position - 100) }
            RangeSlider(
                value = start.toFloat()..end.toFloat(),
                onValueChange = { range ->
                    val first = abs(range.start - start.toFloat()) > abs(range.endInclusive - end.toFloat())
                    move(first, (if (first) range.start else range.endInclusive).roundToLong())
                },
                valueRange = 0f..total.toFloat(),
                enabled = total > minimum,
                modifier = Modifier.weight(1f)
            )
            WtaStepButton(Icons.Outlined.Add, "+ ${labels[selected]}",
                if (startSelected) start < end - minimum else end < total) { move(startSelected, position + 100) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Strings.selectedDuration.format((end - start) / 1000f),
                    style = MaterialTheme.typography.labelLarge, color = colors.primary)
                Text(Strings.totalDuration.format(total / 1000f), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
                if (LocalShowDescriptions.current) Text(Strings.trimRangeHint,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = { startSelected = true; change(0L, total, total) },
                enabled = start > 0 || end < total) { Icon(Icons.Outlined.RestartAlt, Strings.btnReset) }
        }
    }
}

private fun formatTime(ms: Long): String =
    "%d:%02d.%d".format(ms / 60000, ms / 1000 % 60, ms / 100 % 10)
