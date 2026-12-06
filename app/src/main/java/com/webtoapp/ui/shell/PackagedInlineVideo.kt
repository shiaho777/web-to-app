package com.webtoapp.ui.shell

import android.graphics.Color
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.webkit.JavaScriptReplyProxy
import com.webtoapp.core.logging.AppLogger
import java.io.IOException
import org.json.JSONObject
import kotlin.math.roundToInt

internal data class InlineVideoRect(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val viewportWidth: Double,
    val viewportHeight: Double
) {
    companion object {
        fun from(request: JSONObject): InlineVideoRect? {
            val x = request.optDouble("x")
            val y = request.optDouble("y")
            val width = request.optDouble("width")
            val height = request.optDouble("height")
            val viewportWidth = request.optDouble("viewportWidth")
            val viewportHeight = request.optDouble("viewportHeight")
            if (x < 0.0 || y < 0.0 || !x.isFinite() || !y.isFinite() || width !in 1.0..16384.0 ||
                height !in 1.0..16384.0 || viewportWidth !in 1.0..16384.0 ||
                viewportHeight !in 1.0..16384.0 || x + width > viewportWidth + 0.01 ||
                y + height > viewportHeight + 0.01
            ) return null
            return InlineVideoRect(x, y, width, height, viewportWidth, viewportHeight)
        }
    }
}

internal class PackagedInlineVideo(
    private val webView: WebView,
    private val root: FrameLayout,
    private val path: String,
    private val muted: Boolean,
    private val reply: JavaScriptReplyProxy,
    private val onClosed: () -> Unit
) : SurfaceHolder.Callback {
    private val openedAt = SystemClock.elapsedRealtime()
    private val surface = CenteredVideoSurface(webView.context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        keepScreenOn = true
    }
    private val container = FrameLayout(webView.context).apply {
        setBackgroundColor(Color.BLACK)
        addView(surface, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
    }
    private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        rect?.let(::resize)
    }
    private var player: MediaPlayer? = null
    private var rect: InlineVideoRect? = null
    private var prepared = false
    private var playing = true
    private var surfaceReady = false
    private var closed = false
    private var firstFrameMs: Long? = null

    fun show(target: InlineVideoRect): Boolean {
        val layout = layoutParams(target) ?: return false
        rect = target
        surface.holder.addCallback(this)
        webView.addOnLayoutChangeListener(layoutListener)
        root.addView(container, layout)
        return true
    }

    fun resize(target: InlineVideoRect): Boolean {
        val layout = layoutParams(target) ?: return false
        rect = target
        val existing = container.layoutParams as? FrameLayout.LayoutParams
        if (existing == null || existing.width != layout.width || existing.height != layout.height ||
            existing.leftMargin != layout.leftMargin || existing.topMargin != layout.topMargin
        ) container.layoutParams = layout
        return true
    }

    private fun layoutParams(target: InlineVideoRect): FrameLayout.LayoutParams? {
        if (!webView.isAttachedToWindow || webView.width <= 0 || webView.height <= 0) return null
        val webOrigin = IntArray(2).also(webView::getLocationInWindow)
        val rootOrigin = IntArray(2).also(root::getLocationInWindow)
        val scaleX = webView.width / target.viewportWidth
        val scaleY = webView.height / target.viewportHeight
        val left = webOrigin[0] - rootOrigin[0] + (target.x * scaleX).roundToInt()
        val top = webOrigin[1] - rootOrigin[1] + (target.y * scaleY).roundToInt()
        val width = (target.width * scaleX).roundToInt()
        val height = (target.height * scaleY).roundToInt()
        if (left < 0 || top < 0 || width <= 0 || height <= 0 || left + width > root.width || top + height > root.height) {
            return null
        }
        return FrameLayout.LayoutParams(width, height, Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = left
            topMargin = top
        }
    }

    fun setPlaying(shouldPlay: Boolean) {
        playing = shouldPlay
        synchronizePlayback()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (closed) return
        surfaceReady = true
        val existing = player
        if (existing != null) {
            existing.setDisplay(holder)
            synchronizePlayback()
            return
        }
        val active = MediaPlayer()
        player = active
        try {
            webView.context.assets.openFd(path).use { descriptor ->
                active.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
            }
            active.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            if (muted) active.setVolume(0f, 0f)
            active.setDisplay(holder)
            active.setOnVideoSizeChangedListener { _, width, height -> surface.setVideoSize(width, height) }
            active.setOnPreparedListener {
                prepared = true
                synchronizePlayback()
            }
            active.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && firstFrameMs == null) {
                    firstFrameMs = SystemClock.elapsedRealtime() - openedAt
                    reply.sendEvent("playing", JSONObject().put("firstFrameMs", firstFrameMs))
                }
                false
            }
            active.setOnCompletionListener { close("completed") }
            active.setOnErrorListener { _, what, extra ->
                AppLogger.w("PackagedInlineVideo", "Playback failed: $what/$extra")
                close("error")
                true
            }
            active.prepareAsync()
        } catch (error: IOException) {
            AppLogger.w("PackagedInlineVideo", "Cannot open packaged video", error)
            close("error")
        } catch (error: RuntimeException) {
            AppLogger.w("PackagedInlineVideo", "Cannot prepare packaged video", error)
            close("error")
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        synchronizePlayback()
        player?.setDisplay(null)
    }

    private fun synchronizePlayback() {
        val active = player ?: return
        if (!prepared) return
        val shouldPlay = playing && surfaceReady
        if (shouldPlay == active.isPlaying) return
        if (shouldPlay) active.start() else active.pause()
    }

    fun close(outcome: String) {
        if (closed) return
        closed = true
        webView.removeOnLayoutChangeListener(layoutListener)
        surface.holder.removeCallback(this)
        val active = player
        player = null
        val metrics = packagedVideoPlaybackMetrics(active, firstFrameMs)
        try {
            active?.release()
        } finally {
            root.removeView(container)
            onClosed()
        }
        reply.sendEvent(outcome, metrics)
    }
}
