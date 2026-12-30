package com.webtoapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieDrawable
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.LottieScale
import com.webtoapp.data.model.LottieSplashOptions
import com.webtoapp.ui.components.ColorPickerDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.shared.LottieSplashPlayer
import com.webtoapp.util.SplashAnimation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun LottieSplashSettings(
    path: String,
    options: LottieSplashOptions,
    onChange: (LottieSplashOptions) -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    var animation by remember(path) { mutableStateOf<LottieDrawable?>(null) }
    var failed by remember(path) { mutableStateOf(false) }
    var showColors by remember { mutableStateOf(false) }
    var restart by remember(path) { mutableIntStateOf(0) }
    var playing by remember(path, options.speed, options.cycles) { mutableStateOf(true) }
    var ended by remember(path, options.speed, options.cycles) { mutableStateOf(false) }
    fun replay() {
        restart++
        ended = false
        playing = true
    }
    LaunchedEffect(path) {
        try {
            animation = withContext(Dispatchers.IO) { SplashAnimation.load(context, path) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(Strings.splashPreview, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = { if (ended) replay() else playing = !playing }, enabled = animation != null) {
            if (playing) Icon(Icons.Outlined.Pause, Strings.pause)
            else Icon(Icons.Outlined.PlayArrow, Strings.play)
        }
        IconButton(onClick = ::replay, enabled = animation != null) {
            Icon(Icons.Outlined.Replay, Strings.lottieReplay)
        }
        IconButton(onClick = onRemove) { Icon(Icons.Outlined.DeleteOutline, Strings.remove) }
    }
    Surface(Modifier.fillMaxWidth().height(184.dp), shape = MaterialTheme.shapes.medium) {
        Box(contentAlignment = Alignment.Center) {
            val loaded = animation
            when {
                failed -> Text(Strings.lottieInvalid, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                loaded == null -> CircularProgressIndicator()
                else -> key(restart) {
                    LottieSplashPlayer(loaded, options, playing, Modifier.fillMaxSize()) {
                        playing = false
                        ended = true
                    }
                }
            }
        }
    }
    val hex = "#%06X".format(options.background and 0xFFFFFF)
    Surface(onClick = { showColors = true }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            Text(Strings.backgroundColor, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(hex, style = MaterialTheme.typography.bodySmall)
            Box(Modifier.size(24.dp).background(Color(options.background), MaterialTheme.shapes.small))
        }
    }
    if (showColors) {
        ColorPickerDialog(hex, {
            onChange(options.copy(background = android.graphics.Color.parseColor(it)))
            showColors = false
        }, { showColors = false }, opaqueOnly = true)
    }
    WtaLabeledChoices(Strings.lottieScale, listOf(Strings.lrcPosCenter, Strings.viewportModeFitScreen, Strings.fillScreen),
        options.scale.ordinal) { onChange(options.copy(scale = LottieScale.entries[it])) }
    AnimationSlider(Strings.mediaPlaybackSpeed, "${options.speed}×", options.speed, 0.25f..3f, 10) {
        onChange(options.copy(speed = (it * 4).roundToInt() / 4f))
    }
    AnimationSlider(Strings.lottiePlays, options.cycles.toString(), options.cycles.toFloat(), 1f..10f, 8) {
        onChange(options.copy(plays = it.roundToInt()))
    }
    animation?.let {
        Text(Strings.totalDuration.format(options.totalMillis(checkNotNull(it.composition).duration) / 1000f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AnimationSlider(title: String, label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, change: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
        Slider(value, change, valueRange = range, steps = steps)
    }
}
