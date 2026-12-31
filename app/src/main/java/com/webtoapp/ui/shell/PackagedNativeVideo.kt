package com.webtoapp.ui.shell

import androidx.activity.ComponentDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.shared.GalleryVideoControls
import com.webtoapp.ui.shared.applyGalleryPlaybackSpeed
import kotlinx.coroutines.delay
import android.content.Context
import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.MediaCodecList
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import java.io.IOException
import org.json.JSONObject
import kotlin.math.roundToInt

internal object PackagedNativeVideoCatalog {
    fun read(assets: AssetManager, root: String): Map<String, String> =
        PackagedAssetCatalog.read(assets, root, "wta-native-video.json", ".mp4")

    fun decode(manifest: String): Map<String, String> = PackagedAssetCatalog.decode(manifest, ".mp4")
}

internal class PackagedNativeVideoHost(
    private val activity: ShellActivity,
    routeUrl: String,
    private val videos: Map<String, String>,
    private val composition: CompositionContext,
) : DefaultLifecycleObserver {
    private val origin = Uri.parse(routeUrl).let { "${it.scheme}://${it.encodedAuthority}" }
    private var attachedView: WebView? = null
    private var dialog: PackagedVideoDialog? = null
    private var inline: PackagedInlineVideo? = null

    fun attach(view: WebView) {
        if (view === attachedView || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        close()
        WebViewCompat.addWebMessageListener(view, CHANNEL, setOf(origin)) { sender, message, source, mainFrame, reply ->
            if (sender !== attachedView || !mainFrame || source.toString().trimEnd('/') != origin) {
                return@addWebMessageListener
            }
            if (message.type != WebMessageCompat.TYPE_STRING) return@addWebMessageListener
            val input = message.data?.takeIf { it.length <= 1024 } ?: return@addWebMessageListener
            if (input.startsWith('{')) {
                handleInline(sender, input, reply)
                return@addWebMessageListener
            }
            val path = input.takeIf { it.length <= 64 }?.let(videos::get)
            when {
                path == null -> reply.sendEvent("unavailable")
                isBusy() -> reply.sendEvent("busy")
                else -> dialog = PackagedVideoDialog(activity, path, reply, composition) { dialog = null }.also { it.show() }
            }
        }
        attachedView = view
        activity.lifecycle.addObserver(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        closeInline()
        dialog?.dismiss()
    }

    fun closeInline() {
        inline?.close("closed")
    }

    fun close() {
        closeInline()
        dialog?.dismiss()
        attachedView?.let { WebViewCompat.removeWebMessageListener(it, CHANNEL) }
        attachedView = null
        activity.lifecycle.removeObserver(this)
    }

    private fun isBusy(): Boolean = dialog != null || inline != null ||
        !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    private fun handleInline(view: WebView, input: String, reply: JavaScriptReplyProxy) {
        val request = runCatching { JSONObject(input) }.getOrNull()
        when (request?.optString("action")) {
            "showInline" -> {
                val path = videos[request.optString("id")]
                val rect = InlineVideoRect.from(request)
                val root = activity.findViewById<FrameLayout>(android.R.id.content)
                when {
                    path == null -> reply.sendEvent("unavailable")
                    rect == null || root == null || Build.VERSION.SDK_INT < 24 -> reply.sendEvent("invalid")
                    isBusy() -> reply.sendEvent("busy")
                    else -> {
                        val session = PackagedInlineVideo(view, root, path, request.optBoolean("muted"), reply) { inline = null }
                        inline = session
                        if (!session.show(rect)) session.close("invalid")
                    }
                }
            }
            "resizeInline" -> {
                val rect = InlineVideoRect.from(request)
                if (rect == null || inline?.resize(rect) != true) reply.sendEvent("invalid")
            }
            "pauseInline" -> inline?.setPlaying(false)
            "resumeInline" -> inline?.setPlaying(true)
            "closeInline" -> closeInline()
            else -> reply.sendEvent("invalid")
        }
    }

    private companion object {
        const val CHANNEL = "WebToAppNativeVideo"
    }
}

private class PackagedVideoDialog(
    context: Context,
    private val path: String,
    private val reply: JavaScriptReplyProxy,
    composition: CompositionContext,
    onClosed: () -> Unit,
) : ComponentDialog(context, android.R.style.Theme_Material_NoActionBar_Fullscreen), SurfaceHolder.Callback {
    private val openedAt = SystemClock.elapsedRealtime()
    private var firstFrameMs: Long? = null
    private var player: MediaPlayer? = null
    private var finalMetrics: JSONObject? = null
    private var outcome = "closed"
    private val surface = CenteredVideoSurface(context)
    private var ready by mutableStateOf(false)
    private var playing by mutableStateOf(false)
    private var speed by mutableFloatStateOf(1f)
    private var position by mutableLongStateOf(0L)
    private var duration by mutableLongStateOf(0L)

    init {
        val frame = FrameLayout(context)
        val match = FrameLayout.LayoutParams.MATCH_PARENT
        frame.addView(surface, FrameLayout.LayoutParams(match, match, Gravity.CENTER))
        val overlay = ComposeView(context).apply {
            setParentCompositionContext(composition)
            setContent {
                val background = MaterialTheme.colorScheme.surfaceContainerLowest
                SideEffect { frame.setBackgroundColor(background.toArgb()) }
                Controls()
            }
        }
        frame.addView(overlay, FrameLayout.LayoutParams(match, match))
        setContentView(frame)
        surface.holder.addCallback(this)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setOnDismissListener { onClosed() }
    }

    private fun togglePlayback() {
        val active = player ?: return
        if (!ready) return
        if (playing) {
            active.pause()
            position = active.currentPosition.toLong()
            playing = false
        } else {
            active.applyGalleryPlaybackSpeed(speed)
            active.start()
            playing = true
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun Controls() {
        var shown by remember { mutableStateOf(true) }
        var interacting by remember { mutableStateOf(false) }
        LaunchedEffect(ready, playing) {
            while (ready && playing) {
                position = player?.currentPosition?.toLong() ?: break
                delay(250)
            }
        }
        LaunchedEffect(shown, playing, interacting, ready) {
            if (shown && ready && playing && !interacting) {
                delay(3500)
                shown = false
            }
        }
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { shown = !shown }.safeDrawingPadding()
        ) {
            if (!ready) WtaLoadingIndicator(Modifier.align(Alignment.Center))
            AnimatedVisibility(
                visible = shown || !ready, enter = WtaFadeIn, exit = WtaFadeOut,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
            ) {
                FilledTonalIconButton(onClick = { dismiss() }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Filled.Close, Strings.close)
                }
            }
            AnimatedVisibility(
                visible = ready && shown, enter = WtaFadeIn, exit = WtaFadeOut,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                GalleryVideoControls(
                    currentPosition = position, duration = duration, isPlaying = playing,
                    playbackSpeed = speed, onPlayPause = ::togglePlayback,
                    onSeek = { target ->
                        if (ready) {
                            position = target
                            player?.seekTo(target.toInt())
                        }
                    },
                    onSpeedChange = { value ->
                        speed = value
                        if (playing) player?.applyGalleryPlaybackSpeed(value)
                    },
                    onSpeedMenuOpenChange = { interacting = it }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val existing = player
        if (existing != null) {
            existing.setDisplay(holder)
            finalMetrics = null
            return
        }
        val active = MediaPlayer()
        player = active
        try {
            context.assets.openFd(path).use { descriptor ->
                active.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            active.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            active.setDisplay(holder)
            active.setOnVideoSizeChangedListener { _, width, height -> surface.setVideoSize(width, height) }
            active.setOnPreparedListener {
                if (it === player) {
                    duration = it.duration.toLong().coerceAtLeast(0L)
                    it.start()
                    playing = true
                    ready = true
                }
            }
            active.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && firstFrameMs == null) {
                    val time = SystemClock.elapsedRealtime() - openedAt
                    firstFrameMs = time
                    reply.sendEvent("playing", JSONObject().put("firstFrameMs", time))
                }
                false
            }
            active.setOnErrorListener { _, what, extra ->
                AppLogger.w("PackagedNativeVideo", "Playback failed: $what/$extra")
                finish("error")
                true
            }
            active.setOnCompletionListener { finish("completed") }
            active.prepareAsync()
        } catch (error: IOException) {
            AppLogger.w("PackagedNativeVideo", "Cannot open packaged video", error)
            finish("error")
        } catch (error: RuntimeException) {
            AppLogger.w("PackagedNativeVideo", "Cannot prepare packaged video", error)
            finish("error")
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        player?.let {
            if (finalMetrics == null) finalMetrics = packagedVideoPlaybackMetrics(it, firstFrameMs)
            it.setDisplay(null)
        }
    }

    override fun dismiss() {
        if (finalMetrics == null) finalMetrics = packagedVideoPlaybackMetrics(player, firstFrameMs)
        super.dismiss()
    }

    override fun onStop() {
        ready = false
        playing = false
        val active = player
        player = null
        val metrics = try {
            finalMetrics ?: packagedVideoPlaybackMetrics(active, firstFrameMs)
        } finally {
            active?.release()
            super.onStop()
        }
        reply.sendEvent(outcome, metrics)
    }

    private fun finish(event: String) {
        outcome = event
        dismiss()
    }

}

@Suppress("DEPRECATION")
internal fun packagedVideoPlaybackMetrics(active: MediaPlayer?, firstFrameMs: Long?): JSONObject {
    val result = JSONObject().put("firstFrameMs", firstFrameMs)
    if (active == null || firstFrameMs == null || Build.VERSION.SDK_INT < 26) return result
    try {
        val metrics = active.metrics ?: return result
        (metrics[MediaPlayer.MetricsConstants.FRAMES] as? Number)?.let {
            result.put("videoFrames", it.toLong())
        }
        (metrics[MediaPlayer.MetricsConstants.FRAMES_DROPPED] as? Number)?.let {
            result.put("droppedFrames", it.toLong())
        }
        val codec = metrics.getString(MediaPlayer.MetricsConstants.CODEC_VIDEO)
        if (!codec.isNullOrBlank()) {
            result.put("decoder", codec)
            if (Build.VERSION.SDK_INT >= 29) {
                val info = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { it.name == codec }
                if (info != null) result.put("hardwareAccelerated", info.isHardwareAccelerated)
            }
        }
    } catch (error: RuntimeException) {
        AppLogger.w("PackagedNativeVideo", "Cannot read playback metrics", error)
    }
    return result
}

internal class CenteredVideoSurface(context: Context) : SurfaceView(context) {
    private var aspectRatio = 0f

    fun setVideoSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        aspectRatio = width.toFloat() / height
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (aspectRatio == 0f) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(
            minOf(width, (height * aspectRatio).roundToInt()),
            minOf(height, (width / aspectRatio).roundToInt())
        )
    }
}

internal fun JavaScriptReplyProxy.sendEvent(event: String, data: JSONObject = JSONObject()) {
    postMessage(data.put("event", event).toString())
}
