package com.webtoapp.ui.shell

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.*
import com.webtoapp.core.bgm.BgmMediaNotifier
import com.webtoapp.core.bgm.BgmPreviousAction
import com.webtoapp.core.bgm.BgmTransport
import com.webtoapp.core.bgm.bgmControlEnabled
import com.webtoapp.core.bgm.bgmManualNextIndex
import com.webtoapp.core.bgm.bgmPreviousAction
import com.webtoapp.core.bgm.bgmPreviousLinearIndex
import com.webtoapp.core.bgm.toLrcText
import com.webtoapp.core.crypto.CryptoException
import com.webtoapp.core.crypto.SecureAssetLoader
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.BgmItem
import com.webtoapp.data.model.LrcData
import com.webtoapp.data.model.LrcLine
import java.io.File
import kotlinx.coroutines.delay

private val BGM_LRC_TIME_REGEX = Regex("""\[(\d{2,}):(\d{2})\.(\d{2,3})](.*)""")

internal data class BgmShuffleOrder(
    val order: List<Int> = emptyList(),
    val pos: Int = 0
) {
    fun currentIndex(): Int = order.getOrElse(pos) { 0 }
}

internal fun initialBgmOrder(size: Int, shuffle: Boolean): BgmShuffleOrder {
    if (size <= 0) return BgmShuffleOrder()
    val order = if (shuffle) (0 until size).shuffled() else (0 until size).toList()
    return BgmShuffleOrder(order, 0)
}

internal fun advanceBgmOrder(state: BgmShuffleOrder, size: Int): BgmShuffleOrder {
    if (size <= 0) return BgmShuffleOrder()
    val nextPos = state.pos + 1
    if (nextPos < state.order.size && nextPos < size) {
        return state.copy(pos = nextPos)
    }
    return BgmShuffleOrder((0 until size).shuffled(), 0)
}

internal fun ShellConfig.withSortedBgmPlaylist(): ShellConfig =
    if (bgmPlaylist.size < 2) this
    else copy(bgmPlaylist = bgmPlaylist.sortedBy { it.sortOrder })

internal fun parseLrcText(text: String): LrcData? {
    val lines = mutableListOf<LrcLine>()

    text.lines().forEach { line ->
        BGM_LRC_TIME_REGEX.find(line)?.let { match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0
            val seconds = match.groupValues[2].toLongOrNull() ?: 0
            val millis = match.groupValues[3].let {
                if (it.length == 2) it.toLong() * 10 else it.toLong()
            }
            val lyricText = match.groupValues[4].trim()

            if (lyricText.isNotEmpty()) {
                val startTime = minutes * 60000 + seconds * 1000 + millis
                val previous = lines.lastOrNull()
                if (previous != null && previous.startTime == startTime && previous.translation == null) {
                    lines[lines.lastIndex] = previous.copy(translation = lyricText)
                } else {
                    lines.add(LrcLine(startTime = startTime, endTime = startTime + 5000, text = lyricText))
                }
            }
        }
    }

    for (i in 0 until lines.size - 1) {
        lines[i] = lines[i].copy(endTime = lines[i + 1].startTime)
    }

    return if (lines.isNotEmpty()) LrcData(lines = lines) else null
}

class BgmPlayerState internal constructor(
    private val context: Context,
    config: ShellConfig,
    private val previewTracks: List<BgmItem>?
) {
    val config = config.withSortedBgmPlaylist()
    private val secureAssetLoader by lazy { SecureAssetLoader.getInstance(context) }
    private val tempFiles = mutableMapOf<String, File>()
    private var player: MediaPlayer? = null
    private var currentIndex = 0
    private var order = BgmShuffleOrder()
    private var released = false
    var title by mutableStateOf("")
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var currentLrcData by mutableStateOf<LrcData?>(null)
        private set
    var currentLrcLineIndex by mutableIntStateOf(-1)
        private set

    internal val transport = BgmTransport().also {
        it.play = ::play
        it.pause = ::pause
        it.next = ::next
        it.previous = ::previous
        it.seek = ::seek
    }

    fun toggle() {
        if (isPlaying) pause() else play()
    }

    internal fun startInitial() {
        order = initialBgmOrder(config.bgmPlaylist.size, config.bgmPlayMode == "SHUFFLE")
        preparePlayer(order.currentIndex(), config.bgmAutoPlay)
    }

    private fun play() {
        if (released) return
        val mp = player
        if (mp == null) {
            preparePlayer(currentIndex, true)
            return
        }
        try {
            mp.start()
            isPlaying = true
        } catch (e: IllegalStateException) {
            AppLogger.e("BgmPlayer", "Cannot resume track", e)
            clearPlayer()
        }
    }

    fun pause() {
        if (!isPlaying) return
        try {
            player?.pause()
        } catch (e: IllegalStateException) {
            AppLogger.e("BgmPlayer", "Cannot pause track", e)
            clearPlayer()
        }
        isPlaying = false
    }

    fun next() {
        val size = config.bgmPlaylist.size
        if (size == 0) return
        val index = if (config.bgmPlayMode == "SHUFFLE") {
            if (order.order.isEmpty()) order = initialBgmOrder(size, true)
            order = advanceBgmOrder(order, size)
            order.currentIndex()
        } else {
            bgmManualNextIndex(currentIndex, size)
        }
        preparePlayer(index, autoStart = true)
    }

    fun previous() {
        val size = config.bgmPlaylist.size
        if (size == 0) return
        val position = player?.currentPosition?.toLong() ?: 0L
        if (bgmPreviousAction(position) == BgmPreviousAction.RESTART) {
            seek(0L)
            return
        }
        val index = if (config.bgmPlayMode == "SHUFFLE") {
            if (order.order.isEmpty()) order = initialBgmOrder(size, true)
            order = order.copy(pos = bgmPreviousLinearIndex(order.pos, order.order.size))
            order.currentIndex()
        } else {
            bgmPreviousLinearIndex(currentIndex, size)
        }
        preparePlayer(index, autoStart = true)
    }

    var elapsed by mutableStateOf(0L)
        private set
    var duration by mutableStateOf(0L)
        private set
    var coverPath by mutableStateOf<String?>(null)
        private set

    internal suspend fun coverModel(path: String): Any? {
        if (previewTracks != null && !path.startsWith("asset:///")) return path
        val asset = normalizeBgmAssetPath(path)
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (secureAssetLoader.isEncrypted(asset)) {
                try {
                    secureAssetLoader.openAssetStream(asset)?.use { it.readBytes() }
                } catch (e: CryptoException) {
                    AppLogger.w("BgmPlayer", "Cannot load cover: $asset", e)
                    null
                } catch (e: java.io.IOException) {
                    AppLogger.w("BgmPlayer", "Cannot read cover: $asset", e)
                    null
                }
            } else "file:///android_asset/$asset"
        }
    }

    internal fun seek(positionMs: Long) {
        val mp = player ?: return
        val target = positionMs.coerceIn(0L, mp.duration.coerceAtLeast(0).toLong())
        mp.seekTo(target.toInt())
        updateLyrics(target)
    }

    private fun updateLyrics(positionMs: Long) {
        elapsed = positionMs
        currentLrcLineIndex = currentLrcData?.lines?.indexOfLast { it.startTime <= positionMs } ?: -1
    }

    internal fun refreshLyrics() {
        player?.let { updateLyrics(it.currentPosition.toLong()) }
    }

    internal fun publish(notifier: BgmMediaNotifier) {
        val mp = player
        if (mp == null) {
            notifier.hide()
            return
        }
        notifier.publish(title, isPlaying, mp.currentPosition.toLong(), mp.duration.toLong())
    }

    private fun clearPlayer() {
        val mp = player
        player = null
        mp?.release()
        isPlaying = false
        currentLrcData = null
        currentLrcLineIndex = -1
        elapsed = 0L
        duration = 0L
        coverPath = null
        title = ""
    }

    internal fun release() {
        released = true
        clearPlayer()
        tempFiles.values.forEach { it.delete() }
        tempFiles.clear()
    }

    private fun preparePlayer(index: Int, autoStart: Boolean) {
        if (released) return
        val item = config.bgmPlaylist.getOrNull(index) ?: return
        clearPlayer()
        currentIndex = index
        try {
            val mp = MediaPlayer()
            player = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val preview = previewTracks?.get(index)
            if (preview != null && !preview.path.startsWith("asset:///")) {
                mp.setDataSource(preview.path)
            } else {
                setBgmDataSource(mp, preview?.path ?: item.assetPath)
            }
            mp.setVolume(config.bgmVolume, config.bgmVolume)
            mp.isLooping = config.bgmPlayMode == "LOOP" && config.bgmPlaylist.size == 1
            mp.setOnCompletionListener { if (player === it) onCompleted() }
            mp.setOnErrorListener { failed, what, extra ->
                if (player === failed) {
                    AppLogger.e("BgmPlayer", "Playback error $what/$extra")
                    clearPlayer()
                }
                true
            }
            mp.prepare()
            duration = mp.duration.coerceAtLeast(0).toLong()
            coverPath = preview?.coverPath ?: item.coverAssetPath
            title = item.name
            if (config.bgmShowLyrics && item.lrcAssetPath != null) {
                currentLrcData = loadLrc(item.lrcAssetPath, preview)
            }
            if (autoStart) play()
        } catch (e: Exception) {
            clearPlayer()
            AppLogger.e("BgmPlayer", "Cannot prepare track: ${item.name}", e)
        }
    }

    private fun onCompleted() {
        val size = config.bgmPlaylist.size
        if (size == 0) {
            isPlaying = false
            return
        }
        val nextIndex = when (config.bgmPlayMode) {
            "SHUFFLE" -> {
                order = advanceBgmOrder(order, size)
                order.currentIndex()
            }
            "SEQUENTIAL" -> {
                val current = currentIndex
                if (current + 1 < size) current + 1 else -1
            }
            else -> bgmManualNextIndex(currentIndex, size)
        }
        if (nextIndex in 0 until size) {
            preparePlayer(nextIndex, autoStart = true)
        } else {
            isPlaying = false
        }
    }

    private fun normalizeBgmAssetPath(path: String): String {
        return path.removePrefix("assets/").removePrefix("asset:///")
    }

    private fun setBgmDataSource(player: MediaPlayer, assetPath: String) {
        val normalizedPath = normalizeBgmAssetPath(assetPath)
        if (secureAssetLoader.isEncrypted(normalizedPath)) {
            val cachedFile = tempFiles[normalizedPath]
            if (cachedFile != null && cachedFile.exists()) {
                player.setDataSource(cachedFile.absolutePath)
                return
            }

            val tempFile = File.createTempFile("shell_bgm_", ".mp3", context.cacheDir)
            tempFiles[normalizedPath] = tempFile
            val stream = secureAssetLoader.openAssetStream(normalizedPath)
                ?: throw java.io.IOException("BGM 资源不可读: $normalizedPath")
            stream.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output, 64 * 1024)
                }
            }
            player.setDataSource(tempFile.absolutePath)
            AppLogger.d("ShellActivity", "BGM 解密加载成功: $normalizedPath (${tempFile.length()} bytes)")
            return
        }

        context.assets.openFd(normalizedPath).use { afd ->
            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        }
    }

    private fun loadLrc(path: String, preview: BgmItem?): LrcData? {
        val text = if (preview == null) {
            try {
                secureAssetLoader.loadAssetAsString(normalizeBgmAssetPath(path))
            } catch (e: CryptoException) {
                AppLogger.w("BgmPlayer", "Cannot load lyrics: $path", e)
                null
            }
        } else {
            preview.lrcData?.toLrcText()
        }
        return text?.let(::parseLrcText)
    }
}

@Composable
internal fun rememberBgmPlayerState(
    context: Context,
    config: ShellConfig?,
    enabled: Boolean,
    previewTracks: List<BgmItem>? = null
): BgmPlayerState? {
    if (!enabled || config == null || !config.bgmEnabled || config.bgmPlaylist.isEmpty()) return null
    val session = remember(context, config, previewTracks) {
        BgmPlayerState(context, config, previewTracks)
    }
    DisposableEffect(session) {
        session.startInitial()
        onDispose { session.release() }
    }
    if (session.isPlaying && (session.currentLrcData != null || bgmControlEnabled(config.bgmShowFloatingPlayer))) {
        LaunchedEffect(session) {
            while (true) {
                session.refreshLyrics()
                delay(100)
            }
        }
    }
    if (bgmControlEnabled(config.bgmShowNotificationPlayer)) {
        val notifier = remember(session) { BgmMediaNotifier(context, session.transport) }
        DisposableEffect(notifier) {
            onDispose { notifier.release() }
        }
        LaunchedEffect(notifier) {
            while (true) {
                session.publish(notifier)
                delay(500)
            }
        }
    }
    return session
}
