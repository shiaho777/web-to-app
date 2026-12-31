package com.webtoapp.ui.shell

import com.webtoapp.ui.shared.mediaBackground
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.design.WtaFadeIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import com.webtoapp.ui.shared.applyGalleryPlaybackSpeed
import com.webtoapp.ui.shared.GalleryVideoControls
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.content.Context
import android.media.MediaPlayer
import android.media.MediaDataSource
import android.view.Surface as VideoSurface
import android.view.SurfaceHolder
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.crypto.CryptoConstants
import com.webtoapp.core.crypto.IndexedVideoAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import java.io.File
import java.io.Closeable
import java.io.RandomAccessFile
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.shared.AspectRatioSurface
import com.webtoapp.util.BoundedBitmaps
import kotlinx.coroutines.delay

@Composable
fun ShellSplashOverlay(
    splashType: String,
    lottie: com.webtoapp.data.model.LottieSplashOptions = com.webtoapp.data.model.LottieSplashOptions(),
    countdown: Int,
    videoStartMs: Long = 0,
    videoEndMs: Long = 5000,
    fillScreen: Boolean = true,
    enableAudio: Boolean = false,
    mediaPath: String? = null,
    showCountdown: Boolean = true,
    onSkip: (() -> Unit)?,
    onComplete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val assetPath = com.webtoapp.data.model.SplashType.assetPath(splashType)
    if (splashType == "LOTTIE") {
        val preview = remember(mediaPath) { mediaPath?.takeIf { java.io.File(it).isFile } }
        com.webtoapp.ui.shared.LottieSplashOverlay(lottie, preview, showCountdown, onSkip, onComplete)
        return
    }
    val videoDurationMs = videoEndMs - videoStartMs
    val contentScaleMode = if (fillScreen) ContentScale.Crop else ContentScale.Fit

    var videoRemainingMs by remember { mutableLongStateOf(videoDurationMs) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(
                if (onSkip != null) {
                    Modifier.clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { onSkip() }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        when (splashType) {
            "IMAGE" -> {

                var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

                LaunchedEffect(assetPath, mediaPath) {
                    bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        try {
                            val previewFile = mediaPath?.let { java.io.File(it) }
                            if (previewFile != null && previewFile.exists()) {
                                com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapFile(previewFile.absolutePath)
                            } else {
                                decodeMediaAsset(context, assetPath)
                            }
                        } catch (e: Exception) {
                            AppLogger.e("ShellSplash", "Failed to load splash image", e)
                            null
                        }
                    }
                }

                bitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = Strings.cdSplashScreen,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = contentScaleMode
                    )
                }
            }
            "VIDEO" -> {

                var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
                var isPlayerReady by remember { mutableStateOf(false) }
                var surface by remember { mutableStateOf<VideoSurface?>(null) }
                val previewPath = remember(mediaPath) {
                    mediaPath?.takeIf { File(it).isFile }
                }
                val input by rememberVideoInput(assetPath, previewPath)

                DisposableEffect(input, surface) {
                    val output = surface
                    val source = input
                    if (source != null && output != null && output.isValid) {
                        mediaPlayer = prepareVideo(source, output, enableAudio, false) {
                            setOnPreparedListener { player ->
                                if (mediaPlayer === player) {
                                    player.seekTo(videoStartMs.toInt())
                                    player.start()
                                    isPlayerReady = true
                                }
                            }
                            setOnCompletionListener { player ->
                                if (mediaPlayer === player) onComplete?.invoke()
                            }
                        }
                    }
                    onDispose {
                        isPlayerReady = false
                        mediaPlayer?.release()
                        mediaPlayer = null
                    }
                }

                LaunchedEffect(isPlayerReady) {
                    if (!isPlayerReady) return@LaunchedEffect
                    while (true) {
                        val mp = mediaPlayer ?: return@LaunchedEffect
                        try {
                            if (!mp.isPlaying) {
                                delay(50)
                                continue
                            }
                            val currentPos = mp.currentPosition

                            videoRemainingMs = (videoEndMs - currentPos).coerceAtLeast(0L)
                            if (currentPos >= videoEndMs) {
                                mp.pause()

                                onComplete?.invoke()
                                break
                            }
                        } catch (e: IllegalStateException) {
                            return@LaunchedEffect
                        }
                        delay(100)
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        android.view.SurfaceView(ctx).apply {
                            holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                    surface = holder.surface
                                }

                                override fun surfaceChanged(h: android.view.SurfaceHolder, f: Int, w: Int, ht: Int) {}
                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    surface = null
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )


            }
        }

        val displayTime = if (splashType == "VIDEO") ((videoRemainingMs + 999) / 1000).toInt() else countdown
        com.webtoapp.ui.shared.SplashCornerChip(
            showCountdown, displayTime, onSkip,
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)
        )
    }
}

@Composable
fun MediaContentDisplay(
    isVideo: Boolean,
    mediaConfig: com.webtoapp.core.shell.MediaShellConfig,
    mediaPath: String? = null
) {
    val context = LocalContext.current

    val previewFile = remember(mediaPath) {
        mediaPath?.let { java.io.File(it) }?.takeIf { it.isFile && it.canRead() }
    }
    val remoteUrl = remember(mediaPath) {
        mediaPath?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }
    val assetPath = remember(mediaPath, isVideo) {
        mediaPath?.takeIf { it.isNotBlank() && remoteUrl == null }
            ?: if (isVideo) "media_content.mp4" else "media_content.png"
    }

    val bgColor = mediaBackground(mediaConfig.backgroundColor)

    LaunchedEffect(mediaConfig.keepScreenOn) {
        if (mediaConfig.keepScreenOn) {
            try {
                (context as? android.app.Activity)?.window?.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                )
            } catch (e: Exception) {
                AppLogger.w("ShellMedia", "Failed to set keep-screen-on: ${e.message}")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (isVideo) {

            StandaloneVideo(
                assetPath.removePrefix("asset:///"), remoteUrl ?: previewFile?.absolutePath
                    ?: mediaPath?.takeIf { it.startsWith("content://") || it.startsWith("file://") }, mediaConfig.enableAudio,
                mediaConfig.loop, mediaConfig.autoPlay, mediaConfig.fillScreen
            )
        } else {
            val contentScaleMode = if (mediaConfig.fillScreen) ContentScale.Crop else ContentScale.Fit
            if (remoteUrl != null) {
                val request = remember(context, remoteUrl) {
                    coil.request.ImageRequest.Builder(context)
                        .data(remoteUrl)
                        .crossfade(true)
                        .build()
                }
                coil.compose.AsyncImage(
                    model = request,
                    contentDescription = Strings.cdMediaContent,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScaleMode
                )
            } else {
                var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

                LaunchedEffect(assetPath) {
                    bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        try {
                            val hostFile = previewFile
                            if (hostFile != null) {
                                com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapFile(hostFile.absolutePath)
                            } else {
                                decodeStartupImage(context, assetPath) ?: decodeMediaAsset(context, assetPath)
                            }
                        } catch (e: Exception) {
                            AppLogger.e("MediaContent", "Failed to load image media", e)
                            null
                        }
                    }
                }

                bitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = Strings.cdMediaContent,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = contentScaleMode
                    )
                }
            }
        }
    }
}

internal fun decodeMediaAsset(
    context: Context,
    path: String,
    maxDimension: Int = BoundedBitmaps.DEFAULT_MAX_DIMENSION,
    decryptor: AssetDecryptor = AssetDecryptor(context)
): android.graphics.Bitmap? {
    if (!decryptor.isEncrypted(path)) {
        return BoundedBitmaps.decodeReopenableBitmap(maxDimension) { context.assets.open(path) }
    }
    return openDecodedMedia(context, path, decryptor).use {
        BoundedBitmaps.decodeBoundedBitmapFileDescriptor(it.fd, maxDimension)
    }
}

@Composable
private fun rememberVideoInput(
    assetPath: String,
    directPath: String?
): State<((MediaPlayer) -> Unit)?> {
    val context = LocalContext.current
    return produceState<((MediaPlayer) -> Unit)?>(null, context, assetPath, directPath) {
        value = null
        if (directPath != null) {
            value = { player ->
                if (directPath.startsWith("content://") || directPath.startsWith("file://")) {
                    player.setDataSource(context, android.net.Uri.parse(directPath))
                } else player.setDataSource(directPath)
            }
            return@produceState
        }
        var decoded: Closeable? = null
        try {
            value = withContext(Dispatchers.IO) {
                val decryptor = AssetDecryptor(context)
                if (decryptor.isEncrypted(assetPath)) {
                    val indexed = decryptor.openIndexedVideo(assetPath)
                    val source: (MediaPlayer) -> Unit = if (indexed != null) {
                        decoded = indexed
                        val load: (MediaPlayer) -> Unit = { player -> player.setDataSource(indexed.mediaDataSource()) }
                        load
                    } else {
                        val file = openDecodedMedia(context, assetPath, decryptor)
                        decoded = file
                        val length = file.length()
                        val load: (MediaPlayer) -> Unit = { player -> player.setDataSource(file.fd, 0, length) }
                        load
                    }
                    source
                } else {
                    { player -> context.assets.openFd(assetPath).use { descriptor ->
                        player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                    } }
                }
            }
            awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e("ShellMedia", "Failed to prepare video source", e)
        } finally {
            decoded?.close()
        }
    }
}

private fun IndexedVideoAsset.Reader.mediaDataSource(): MediaDataSource =
    object : MediaDataSource() {
        override fun getSize(): Long = length

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
            this@mediaDataSource.readAt(position, buffer, offset, size)

        override fun close() = Unit
    }

@Composable
internal fun StandaloneVideo(
    assetPath: String,
    directPath: String?,
    enableAudio: Boolean,
    loop: Boolean,
    autoPlay: Boolean,
    fillScreen: Boolean
) {
    val input by rememberVideoInput(assetPath, directPath)
    val playback = remember(assetPath, directPath, autoPlay) { VideoPresentation(autoPlay) }
    var visible by remember(playback) { mutableStateOf(!autoPlay) }
    var interacting by remember(playback) { mutableStateOf(false) }
    var position by remember(playback) { mutableLongStateOf(0) }
    var speed by remember(playback) { mutableFloatStateOf(1f) }
    val active = playback.preparedPlayer
    val playing = playback.playing
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(active, playing, visible, interacting) {
        if (active == null) return@LaunchedEffect
        if (!playing) visible = true
        else if (visible && !interacting) {
            delay(3000)
            visible = false
        }
    }
    LaunchedEffect(active, playing, visible) {
        if (active != null && playback.preparedPlayer === active && visible) {
            do {
                position = active.currentPosition.toLong()
                delay(300)
            } while (playing && playback.preparedPlayer === active)
        }
    }
    Box(Modifier.fillMaxSize()) {
        AspectRatioSurface(
            videoWidth = playback.width, videoHeight = playback.height, fillScreen = fillScreen,
            modifier = Modifier.fillMaxSize(),
            onSurfaceCreated = { playback.attach(it.surface) },
            onSurfaceDestroyed = { playback.attach(null) }
        )
        if (active != null) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { visible = !visible })
            AnimatedVisibility(
                visible = visible, modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(motion.defaultSpatialSpec()) { it } + WtaFadeIn,
                exit = slideOutVertically(motion.fastSpatialSpec()) { it } + WtaFadeOut
            ) {
                GalleryVideoControls(position, playback.duration, playing, speed,
                    onPlayPause = playback::toggle,
                    onSeek = { target ->
                        playback.preparedPlayer?.seekTo(target.toInt())
                        position = target
                    },
                    onSpeedChange = { value ->
                        speed = value
                        playback.preparedPlayer?.let { player ->
                            if (playback.playing) player.applyGalleryPlaybackSpeed(value)
                        }
                    },
                    onSpeedMenuOpenChange = { interacting = it }
                )
            }
        }
    }
    LaunchedEffect(active, playing) {
        if (active != null && playing && playback.preparedPlayer === active ) active.applyGalleryPlaybackSpeed(speed)
    }
    DisposableEffect(playback, input, enableAudio, loop) {
        val player = input?.let { source ->
            prepareVideo(source, playback.output, enableAudio, loop) {
                setOnPreparedListener(playback::onPrepared)
                setOnVideoSizeChangedListener { _, width, height ->
                    playback.width = width
                    playback.height = height
                }
                setOnCompletionListener { playback.completed(it) }
            }
        }
        playback.player = player
        onDispose { playback.release(player) }
    }
}

private class VideoPresentation(autoPlay: Boolean) {
    var output: VideoSurface? = null
        private set
    var player: MediaPlayer? = null
    var preparedPlayer by mutableStateOf<MediaPlayer?>(null)
        private set
    var width by mutableIntStateOf(0)
    var height by mutableIntStateOf(0)
    var duration by mutableLongStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    private var playWhenReady = autoPlay

    fun attach(surface: VideoSurface?) {
        val valid = surface?.takeIf { it.isValid }
        if (output === valid) return
        output = valid
        player?.setSurface(valid)
        updatePlayback()
    }

    fun onPrepared(active: MediaPlayer) {
        if (player !== active) return
        width = active.videoWidth
        height = active.videoHeight
        duration = active.duration.toLong().coerceAtLeast(0)
        preparedPlayer = active
        updatePlayback()
    }

    fun completed(active: MediaPlayer) {
        if (preparedPlayer !== active) return
        playWhenReady = false
        playing = false
    }

    fun toggle() {
        playWhenReady = !playing
        updatePlayback()
    }

    private fun updatePlayback() {
        val active = preparedPlayer ?: return
        val shouldPlay = playWhenReady && output?.isValid == true
        if (shouldPlay && !playing) active.start()
        else if (!shouldPlay && playing) active.pause()
        playing = shouldPlay
    }

    fun release(active: MediaPlayer?) {
        if (player === active) {
            player = null
            preparedPlayer = null
            playing = false
        }
        active?.release()
    }
}

private fun prepareVideo(
    source: (MediaPlayer) -> Unit,
    surface: VideoSurface?,
    audio: Boolean,
    loop: Boolean,
    configure: MediaPlayer.() -> Unit
): MediaPlayer? {
    val player = MediaPlayer()
    return try {
        source(player)
        if (surface != null) player.setSurface(surface)
        val volume = if (audio) 1f else 0f
        player.setVolume(volume, volume)
        player.isLooping = loop
        player.configure()
        player.prepareAsync()
        player
    } catch (e: Exception) {
        player.release()
        AppLogger.e("ShellMedia", "Failed to start video player", e)
        null
    }
}

private fun openDecodedMedia(
    context: Context,
    assetPath: String,
    decryptor: AssetDecryptor
): RandomAccessFile {
    val temp = File.createTempFile("wta_media_", ".data", context.cacheDir)
    val destination = try {
        RandomAccessFile(temp, "rw")
    } catch (e: Exception) {
        temp.delete()
        throw e
    }
    try {
        check(temp.delete()) { "Could not unlink temporary media" }
        val encryptedPath = assetPath + CryptoConstants.ENCRYPTED_EXTENSION
        val asset = decryptor.openEncryptedAsset(encryptedPath)
            ?: throw java.io.IOException("Could not open encrypted media: $assetPath")
        val output = object : java.io.OutputStream() {
            override fun write(value: Int) = destination.write(value)
            override fun write(bytes: ByteArray, offset: Int, length: Int) = destination.write(bytes, offset, length)
        }
        asset.use { it.stream.copyTo(output, 64 * 1024) }
        destination.seek(0)
        return destination
    } catch (e: Exception) {
        destination.close()
        temp.delete()
        throw e
    }
}


private fun decodeStartupImage(context: Context, assetPath: String): android.graphics.Bitmap? {
    val display = context.resources.displayMetrics
    val maxDimension = maxOf(display.widthPixels, display.heightPixels)
    val target = listOf(960, 1920).firstOrNull { it >= maxDimension } ?: return null
    for (size in listOf(960, 1920).filter { it >= target }) {
        val bitmap = BoundedBitmaps.decodeReopenableBitmap(size) {
            context.assets.open("wta_startup/images/$assetPath.$size.png")
        }
        if (bitmap != null) return bitmap
    }
    return null
}
