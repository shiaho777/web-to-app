package com.webtoapp.ui.shell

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
            .background(Color.Black)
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
        val showNumber = showCountdown && displayTime > 0
        val showSkip = onSkip != null
        if (com.webtoapp.ui.shared.splashCornerChipVisible(showCountdown, displayTime, showSkip)) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp),
                shape = MaterialTheme.shapes.small,
                color = Color.Black.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showNumber) {
                        Text(
                            text = "${displayTime}s",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (showSkip) {
                        if (showNumber) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "|",
                                color = Color.White.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = Strings.skip,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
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

    val bgColor = remember(mediaConfig.backgroundColor) {
        try {
            Color(android.graphics.Color.parseColor(mediaConfig.backgroundColor))
        } catch (e: Exception) {
            Color.Black
        }
    }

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

            val playback = remember(mediaConfig.autoPlay) { VideoPresentation(mediaConfig.autoPlay) }
            val input by rememberVideoInput(assetPath, remoteUrl ?: previewFile?.absolutePath)
            var videoWidth by remember { mutableIntStateOf(0) }
            var videoHeight by remember { mutableIntStateOf(0) }

            AspectRatioSurface(
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                fillScreen = mediaConfig.fillScreen,
                modifier = Modifier.fillMaxSize(),
                onSurfaceCreated = { playback.attach(it.surface) },
                onSurfaceDestroyed = { playback.attach(null) }
            )

            DisposableEffect(playback, input, mediaConfig.enableAudio, mediaConfig.loop) {
                val player = input?.let { source ->
                    prepareVideo(source, playback.output, mediaConfig.enableAudio, mediaConfig.loop) {
                        setOnPreparedListener {
                            videoWidth = it.videoWidth
                            videoHeight = it.videoHeight
                            playback.onPrepared(it)
                        }
                        setOnVideoSizeChangedListener { _, width, height ->
                            videoWidth = width
                            videoHeight = height
                        }
                    }
                }
                playback.player = player
                onDispose { playback.release(player) }
            }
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
            value = { player -> player.setDataSource(directPath) }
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

private class VideoPresentation(private val autoPlay: Boolean) {
    var output: VideoSurface? = null
        private set
    var player: MediaPlayer? = null
    private var prepared = false

    fun attach(surface: VideoSurface?) {
        val valid = surface?.takeIf { it.isValid }
        if (output === valid) return
        output = valid
        player?.let { active ->
            active.setSurface(valid)
            if (prepared) {
                if (valid != null && autoPlay) active.start()
                else if (active.isPlaying) active.pause()
            }
        }
    }

    fun onPrepared(active: MediaPlayer) {
        if (player !== active) return
        prepared = true
        if (autoPlay && output?.isValid == true) active.start()
    }

    fun release(active: MediaPlayer?) {
        if (player === active) {
            player = null
            prepared = false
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
