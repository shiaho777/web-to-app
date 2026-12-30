package com.webtoapp.ui.shared

import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.airbnb.lottie.LottieDrawable
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.SplashAnimation
import com.webtoapp.data.model.LottieScale
import com.webtoapp.data.model.LottieSplashOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun LottieSplashPlayer(
    drawable: LottieDrawable,
    options: LottieSplashOptions,
    playing: Boolean,
    modifier: Modifier = Modifier,
    onSeconds: (Int) -> Unit = {},
    onFinished: () -> Unit
) {
    val finished by rememberUpdatedState(onFinished)
    val seconds by rememberUpdatedState(onSeconds)
    val cycle = options.cycleMillis(checkNotNull(drawable.composition).duration)
    val total = cycle * options.cycles
    val elapsed = remember(drawable, cycle, total) { mutableLongStateOf(0L) }
    AndroidView(
        factory = { ImageView(it) },
        modifier = modifier.background(Color(options.background)),
        update = { view ->
            if (view.drawable !== drawable) view.setImageDrawable(drawable)
            view.scaleType = when (options.scale) {
                LottieScale.CENTER -> ImageView.ScaleType.CENTER
                LottieScale.FIT -> ImageView.ScaleType.FIT_CENTER
                LottieScale.CROP -> ImageView.ScaleType.CENTER_CROP
            }
        }
    )
    LaunchedEffect(drawable, elapsed, playing) {
        if (elapsed.longValue == 0L) drawable.progress = 0f
        if (!playing) return@LaunchedEffect
        val start = withFrameNanos { it } - elapsed.longValue * 1_000_000
        var last = -1
        while (elapsed.longValue < total) {
            val ms = withFrameNanos { (it - start) / 1_000_000 }.coerceIn(0L, total)
            elapsed.longValue = ms
            drawable.progress = if (ms == total) 1f else (ms % cycle).toFloat() / cycle
            val remaining = ((total - ms + 999) / 1000).toInt()
            if (last != remaining) {
                seconds(remaining)
                last = remaining
            }
        }
        finished()
    }
}

@Composable
internal fun LottieSplashOverlay(
    options: LottieSplashOptions,
    path: String?,
    showCountdown: Boolean,
    onSkip: (() -> Unit)?,
    onComplete: (() -> Unit)?
) {
    val context = LocalContext.current
    val complete by rememberUpdatedState(onComplete)
    var done by remember(path) { mutableStateOf(false) }
    var seconds by remember(path) { mutableIntStateOf(0) }
    var animation by remember(path) { mutableStateOf<LottieDrawable?>(null) }
    fun finish(action: (() -> Unit)?) {
        if (!done) {
            done = true
            action?.invoke()
        }
    }
    LaunchedEffect(path) {
        try {
            animation = withContext(Dispatchers.IO) { SplashAnimation.load(context, path) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w("LottieSplash", "Cannot load animation", e)
            finish(complete)
        }
    }
    LaunchedEffect(path, animation, done) {
        if (done) return@LaunchedEffect
        delay(animation?.let { options.totalMillis(checkNotNull(it.composition).duration) + 1500L } ?: 5000L)
        finish(complete)
    }
    val skip: (() -> Unit)? = onSkip?.let { { finish(it) } }
    Box(Modifier.fillMaxSize().background(Color(options.background)).clickable(enabled = skip != null) { skip?.invoke() }) {
        animation?.let {
            LottieSplashPlayer(it, options, !done, Modifier.fillMaxSize(), { value -> seconds = value }) { finish(complete) }
        }
        SplashCornerChip(showCountdown, seconds, skip, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp))
    }
}
