package com.webtoapp.core.webview

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.support.v4.media.session.MediaSessionCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MediaSessionCore(
    private val activity: Activity,
    private val onCommand: (command: String, value: Double) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val artworkScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val artworkDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var artworkJob: Job? = null
    @Volatile
    private var released = false

    private fun post(block: () -> Unit) {
        if (!released) mainHandler.post {
            if (!released) block()
        }
    }

    private val mediaSession = MediaSession(
        activity,
        "WebToAppMediaSession"
    )

    private var title = ""
    private var artist = ""
    private var album = ""
    private var artworkUrl = ""

    private var artworkBitmap: Bitmap? = null
    private var loadedArtworkUrl = ""

    private var durationSeconds = 0.0
    private var positionSeconds = 0.0
    private var playbackRate = 1.0f

    private var lastPositionUpdateMs = 0L

    private var playbackState = PlaybackState.STATE_NONE

    private var playbackActiveListener: ((Boolean) -> Unit)? = null
    private var lastNotifiedActive: Boolean? = null

    private var hasActivePlaybackSession = false

    private var teardownRunnable: Runnable? = null

    private val supportedActions = mutableSetOf<String>()

    internal var playbackStatePublishCount = 0
        private set

    @Volatile
    private var lastNotification: Notification? = null

    init {
        createLaunchPendingIntent()?.let { pendingIntent ->
            mediaSession.setSessionActivity(pendingIntent)
        }

        mediaSession.setCallback(
            object : MediaSession.Callback() {
                override fun onPlay() {
                    onCommand("play", 0.0)
                }

                override fun onPause() {
                    onCommand("pause", 0.0)
                }

                override fun onStop() {
                    onCommand("stop", 0.0)
                }

                override fun onSeekTo(position: Long) {
                    onCommand(
                        "seekto",
                        position.toDouble() / 1000.0
                    )
                }

                override fun onSkipToPrevious() {
                    onCommand("previoustrack", 0.0)
                }

                override fun onSkipToNext() {
                    onCommand("nexttrack", 0.0)
                }

                override fun onRewind() {
                    onCommand("seekbackward", 10.0)
                }

                override fun onFastForward() {
                    onCommand("seekforward", 10.0)
                }

                override fun onCustomAction(action: String, extras: Bundle?) {
                    when (action) {
                        "seekbackward" -> onCommand("seekbackward", 10.0)
                        "seekforward" -> onCommand("seekforward", 10.0)
                        else -> onCommand(action, 0.0)
                    }
                }
            }
        )
    }

    fun updateMetadata(
        newTitle: String?,
        newArtist: String?,
        newAlbum: String?,
        newArtworkUrl: String?
    ) {
        post {
            val incomingBlank =
                newTitle.isNullOrBlank() &&
                    newArtist.isNullOrBlank() &&
                    newAlbum.isNullOrBlank() &&
                    newArtworkUrl.isNullOrBlank()

            val currentBlank =
                title.isBlank() &&
                    artist.isBlank() &&
                    album.isBlank() &&
                    artworkUrl.isBlank()

            if (incomingBlank && !currentBlank) {
                return@post
            }

            if (title == newTitle.orEmpty() && artist == newArtist.orEmpty() &&
                album == newAlbum.orEmpty() && artworkUrl == newArtworkUrl.orEmpty()
            ) return@post

            title = newTitle.orEmpty()
            artist = newArtist.orEmpty()
            album = newAlbum.orEmpty()

            val normalizedArtwork = newArtworkUrl.orEmpty()

            if (artworkUrl != normalizedArtwork) {
                artworkUrl = normalizedArtwork
                loadArtwork(normalizedArtwork)
            }

            updateNotification()
        }
    }

    fun updatePlaybackState(state: Int) {
        post { applyPlaybackStateEvent(state) }
    }

    fun updatePosition(
        duration: Double,
        position: Double,
        rate: Double
    ) {
        post {
            val durationChanged =
                kotlin.math.abs(durationSeconds - duration) >= 0.5

            durationSeconds =
                duration.takeIf { it.isFinite() && it > 0.0 } ?: 0.0

            positionSeconds =
                position.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0

            playbackRate =
                rate.takeIf { it.isFinite() && it > 0.0 }
                    ?.toFloat()
                    ?: 1.0f

            lastPositionUpdateMs = SystemClock.elapsedRealtime()

            applyPlaybackState()

            if (durationChanged) {
                applyMetadata()
            }
        }
    }

    fun setActionSupported(
        action: String?,
        supported: Boolean
    ) {
        if (action.isNullOrBlank()) {
            return
        }

        post {
            val changed = if (supported) supportedActions.add(action) else supportedActions.remove(action)
            if (!changed) return@post
            applyPlaybackState()
            updateNotification()
        }
    }

    fun updateArtwork(bitmap: Bitmap?) {
        post {
            artworkJob?.cancel()
            artworkBitmap = bitmap
            loadedArtworkUrl = ""

            updateNotification()
        }
    }

    internal fun interpolatedPositionSeconds(
        nowMs: Long = SystemClock.elapsedRealtime()
    ): Double {
        if (playbackState != PlaybackState.STATE_PLAYING ||
            lastPositionUpdateMs <= 0L
        ) {
            return positionSeconds
        }

        val elapsedSeconds =
            ((nowMs - lastPositionUpdateMs).coerceAtLeast(0L)) / 1000.0

        val advanced = positionSeconds + elapsedSeconds * playbackRate

        return if (durationSeconds > 0.0) {
            kotlin.math.min(advanced, durationSeconds)
        } else {
            advanced
        }
    }

    private fun applyPlaybackStateEvent(state: Int) {
        if (state == playbackState) {
            return
        }

        if (playbackState == PlaybackState.STATE_PLAYING &&
            state != PlaybackState.STATE_PLAYING
        ) {
            positionSeconds = interpolatedPositionSeconds()
            lastPositionUpdateMs = SystemClock.elapsedRealtime()
        } else if (state == PlaybackState.STATE_PLAYING) {
            lastPositionUpdateMs = SystemClock.elapsedRealtime()
        }

        playbackState = state
        if (state == PlaybackState.STATE_PLAYING || (state != PlaybackState.STATE_NONE && activeCore?.get() == null)) {
            activeCore = WeakReference(this)
        }
        notifyPlaybackActive()

        publish()
        if (state == PlaybackState.STATE_PLAYING) {
            lastNotification = buildNotification()
            WebMediaPlaybackService.start(activity.applicationContext, mediaSession.sessionToken)
        }
    }

    fun setPlaybackActiveListener(listener: ((Boolean) -> Unit)?) {
        playbackActiveListener = listener
        if (listener == null) {
            lastNotifiedActive = null
            return
        }
        notifyPlaybackActive(force = true)
    }

    private fun isActivePlayback(state: Int): Boolean =
        state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING

    private fun notifyPlaybackActive(force: Boolean = false) {
        val active = isActivePlayback(playbackState)
        if (!force && lastNotifiedActive == active) return
        lastNotifiedActive = active
        playbackActiveListener?.invoke(active)
    }

    private fun cancelTeardown() {
        teardownRunnable?.let { runnable ->
            mainHandler.removeCallbacks(runnable)
        }
        teardownRunnable = null
    }

    private fun scheduleTeardown() {
        cancelTeardown()

        val runnable = Runnable {
            teardownRunnable = null

            if (playbackState == PlaybackState.STATE_NONE &&
                (
                    hasActivePlaybackSession ||
                        mediaSession.isActive ||
                        lastNotification != null
                    )
            ) {
                clearPlayback()
            }
        }

        teardownRunnable = runnable
        mainHandler.postDelayed(runnable, TEARDOWN_GRACE_MS)
    }

    private fun publish() {
        if (playbackState == PlaybackState.STATE_NONE) {
            if (hasActivePlaybackSession || mediaSession.isActive || lastNotification != null) {
                scheduleTeardown()
            }
            return
        }

        cancelTeardown()

        hasActivePlaybackSession = true

        applyMetadata()
        applyPlaybackState()

        mediaSession.isActive = true

        updateNotification()
    }

    private fun applyMetadata() {
        val metadata = MediaMetadata.Builder()
            .putString(
                MediaMetadata.METADATA_KEY_TITLE,
                title.ifBlank { appLabel() }
            )
            .putString(
                MediaMetadata.METADATA_KEY_ARTIST,
                artist
            )
            .putString(
                MediaMetadata.METADATA_KEY_ALBUM,
                album
            )
            .putLong(
                MediaMetadata.METADATA_KEY_DURATION,
                (durationSeconds * 1000.0).toLong()
            )

        artworkBitmap?.let { bitmap ->
            metadata.putBitmap(
                MediaMetadata.METADATA_KEY_ART,
                bitmap
            )

            metadata.putBitmap(
                MediaMetadata.METADATA_KEY_ALBUM_ART,
                bitmap
            )

            metadata.putBitmap(
                MediaMetadata.METADATA_KEY_DISPLAY_ICON,
                bitmap
            )
        }

        mediaSession.setMetadata(metadata.build())
    }

    private fun applyPlaybackState() {
        var actions =
            PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_SEEK_TO

        if ("previoustrack" in supportedActions) {
            actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        }

        if ("nexttrack" in supportedActions) {
            actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        }

        if ("seekbackward" in supportedActions) {
            actions = actions or PlaybackState.ACTION_REWIND
        }

        if ("seekforward" in supportedActions) {
            actions = actions or PlaybackState.ACTION_FAST_FORWARD
        }

        val isPlaying = playbackState == PlaybackState.STATE_PLAYING

        val stateBuilder = PlaybackState.Builder()
            .setActions(actions)
            .setState(
                playbackState,
                (interpolatedPositionSeconds() * 1000.0).toLong(),
                if (isPlaying) playbackRate else 0.0f
            )

        if ("seekbackward" in supportedActions) {
            stateBuilder.addCustomAction(
                PlaybackState.CustomAction.Builder(
                    "seekbackward",
                    "Seek backward",
                    android.R.drawable.ic_media_rew
                ).build()
            )
        }

        if ("seekforward" in supportedActions) {
            stateBuilder.addCustomAction(
                PlaybackState.CustomAction.Builder(
                    "seekforward",
                    "Seek forward",
                    android.R.drawable.ic_media_ff
                ).build()
            )
        }

        stateBuilder.addCustomAction(
            PlaybackState.CustomAction.Builder(
                "stop",
                "Stop",
                android.R.drawable.ic_menu_close_clear_cancel
            ).build()
        )

        playbackStatePublishCount++

        mediaSession.setPlaybackState(stateBuilder.build())
    }

    private var notificationPending = false
    private val postNotification = Runnable {
        notificationPending = false
        if (released || playbackState == PlaybackState.STATE_NONE) return@Runnable
        applyMetadata()
        if (activeCore?.get() === this) {
            lastNotification = buildNotification()
            WebMediaPlaybackService.updateNotification(activity.applicationContext, lastNotification)
        }
    }

    private fun updateNotification() {
        if (playbackState == PlaybackState.STATE_NONE) return
        if (!notificationPending) {
            notificationPending = true
            mainHandler.postDelayed(postNotification, 150L)
        }
    }

    private fun buildNotification(): Notification {
        val builder = NotificationCompat.Builder(
            activity,
            WebMediaPlaybackService.CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title.ifBlank { appLabel() })
            .setContentText(
                artist.ifBlank {
                    album.ifBlank { "Media playback" }
                }
            )
            .setSubText(album.takeIf { it.isNotBlank() })
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(
                playbackState == PlaybackState.STATE_PLAYING
            )
            .setContentIntent(createLaunchPendingIntent())
            .setDeleteIntent(
                WebMediaPlaybackService.commandPendingIntent(
                    activity, mediaSession.sessionToken,
                    "stop"
                )
            )

        artworkBitmap?.let(builder::setLargeIcon)

        val compactActionIndexes = mutableListOf<Int>()
        var actionIndex = 0

        if ("seekbackward" in supportedActions) {
            builder.addAction(
                android.R.drawable.ic_media_rew,
                "Seek backward",
                WebMediaPlaybackService.commandPendingIntent(
                    activity, mediaSession.sessionToken,
                    "seekbackward"
                )
            )

            actionIndex++
        }

        if ("previoustrack" in supportedActions) {
            builder.addAction(
                android.R.drawable.ic_media_previous,
                "Previous",
                WebMediaPlaybackService.commandPendingIntent(
                    activity, mediaSession.sessionToken,
                    "previoustrack"
                )
            )

            compactActionIndexes.add(actionIndex)
            actionIndex++
        }

        val isPlaying =
            playbackState == PlaybackState.STATE_PLAYING

        builder.addAction(
            if (isPlaying) {
                android.R.drawable.ic_media_pause
            } else {
                android.R.drawable.ic_media_play
            },
            if (isPlaying) "Pause" else "Play",
            WebMediaPlaybackService.commandPendingIntent(
                activity, mediaSession.sessionToken,
                if (isPlaying) "pause" else "play"
            )
        )

        compactActionIndexes.add(actionIndex)
        actionIndex++

        if ("nexttrack" in supportedActions) {
            builder.addAction(
                android.R.drawable.ic_media_next,
                "Next",
                WebMediaPlaybackService.commandPendingIntent(
                    activity, mediaSession.sessionToken,
                    "nexttrack"
                )
            )

            compactActionIndexes.add(actionIndex)
            actionIndex++
        }

        if ("seekforward" in supportedActions) {
            builder.addAction(
                android.R.drawable.ic_media_ff,
                "Seek forward",
                WebMediaPlaybackService.commandPendingIntent(
                    activity, mediaSession.sessionToken,
                    "seekforward"
                )
            )

            actionIndex++
        }

        val mediaStyle = MediaStyle()
            .setMediaSession(
                MediaSessionCompat.Token.fromToken(mediaSession.sessionToken)
            )
            .setShowCancelButton(true)
            .setCancelButtonIntent(
                WebMediaPlaybackService.commandPendingIntent(
                    activity, mediaSession.sessionToken,
                    "stop"
                )
            )

        if (compactActionIndexes.isNotEmpty()) {
            mediaStyle.setShowActionsInCompactView(
                *compactActionIndexes
                    .take(3)
                    .toIntArray()
            )
        }

        builder.setStyle(mediaStyle)

        return builder.build()
    }

    private fun createLaunchPendingIntent(): PendingIntent? {
        val launchIntent =
            activity.packageManager.getLaunchIntentForPackage(
                activity.packageName
            ) ?: return null

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )

        return PendingIntent.getActivity(
            activity,
            3101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadArtwork(url: String) {
        artworkJob?.cancel()
        if (url == loadedArtworkUrl && artworkBitmap != null) return
        artworkBitmap = null
        loadedArtworkUrl = ""
        if (url.isBlank()) return
        artworkJob = artworkScope.launch {
            val bitmap = withContext(artworkDispatcher) { downloadBitmap(url) }
            if (released || artworkUrl != url) return@launch
            artworkBitmap = bitmap
            loadedArtworkUrl = url
            updateNotification()
        }
    }

    private fun downloadBitmap(url: String): Bitmap? {
        val connection = try {
            URL(url).openConnection() as? HttpURLConnection ?: return null
        } catch (_: java.io.IOException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = true
            connection.inputStream.use {
                com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapStream(it, 1024)
            }
        } catch (_: java.io.IOException) {
            null
        } catch (_: SecurityException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun appLabel(): String {
        return activity.applicationInfo
            .loadLabel(activity.packageManager)
            .toString()
    }

    fun clearPlayback() {
        mainHandler.removeCallbacksAndMessages(null)
        teardownRunnable = null

        hasActivePlaybackSession = false

        playbackState = PlaybackState.STATE_NONE
        notifyPlaybackActive()
        positionSeconds = 0.0
        durationSeconds = 0.0
        lastPositionUpdateMs = 0L

        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setState(
                    PlaybackState.STATE_NONE,
                    0L,
                    1.0f
                )
                .build()
        )

        mediaSession.isActive = false

        notificationPending = false
        artworkJob?.cancel()
        artworkUrl = ""
        artworkBitmap = null
        loadedArtworkUrl = ""
        lastNotification = null
        if (activeCore?.get() === this) {
            activeCore = null
            WebMediaPlaybackService.updateNotification(activity.applicationContext, null)
        }
    }

    fun release() {
        if (released) return
        released = true
        artworkScope.cancel()
        clearPlayback()
        playbackActiveListener = null
        mediaSession.setCallback(null)
        mediaSession.release()
    }

    companion object {
        private const val TEARDOWN_GRACE_MS = 2_500L

        private var activeCore: WeakReference<MediaSessionCore>? = null

        internal fun foregroundNotification(token: MediaSession.Token?): Notification? =
            activeCore?.get()?.takeIf { it.mediaSession.sessionToken == token }?.lastNotification
    }
}
