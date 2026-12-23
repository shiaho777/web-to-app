package com.webtoapp.core.webview

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.SafeNotificationChannels
import com.webtoapp.util.WakeLockCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

class WebMediaPlaybackService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var controller: MediaController? = null
    private var callback: MediaController.Callback? = null
    private var latestStart = 0
    private val handler = Handler(Looper.getMainLooper())
    private val renewLock = Runnable { acquireWakeLock() }

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStart = startId
        val token = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_SESSION, MediaSession.Token::class.java) }
        if (!promote(token)) {
            finishPlayback(remove = true)
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_PLAYING -> {
                if (token == null) acquireWakeLock() else observe(MediaController(this, token))
            }
            ACTION_PAUSED -> finishPlayback(remove = false)
            ACTION_MEDIA_COMMAND -> {
                if (token == null) {
                    finishPlayback(remove = true)
                    return START_NOT_STICKY
                }
                val target = MediaController(this, token)
                val controls = target.transportControls
                when (intent.getStringExtra(EXTRA_COMMAND)) {
                    "play" -> controls.play()
                    "pause" -> controls.pause()
                    "stop" -> controls.stop()
                    "nexttrack" -> controls.skipToNext()
                    "previoustrack" -> controls.skipToPrevious()
                    "seekforward" -> controls.fastForward()
                    "seekbackward" -> controls.rewind()
                }
                observe(target)
            }
            else -> finishPlayback(remove = true)
        }
        return START_NOT_STICKY
    }

    internal fun observe(target: MediaController) {
        detachController()
        controller = target
        val listener = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (controller === target) applyState(state)
            }

            override fun onSessionDestroyed() {
                if (controller === target) finishPlayback(remove = true)
            }
        }
        callback = listener
        target.registerCallback(listener, handler)
        applyState(target.playbackState)
    }

    private fun applyState(state: PlaybackState?) {
        when (state?.state) {
            PlaybackState.STATE_PLAYING -> if (wakeLock == null) acquireWakeLock()
            PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING -> finishPlayback(remove = false)
            else -> finishPlayback(remove = true)
        }
    }

    private fun detachController() {
        callback?.let { controller?.unregisterCallback(it) }
        controller = null
        callback = null
    }

    private fun finishPlayback(remove: Boolean) {
        detachController()
        releaseWakeLock()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (remove) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(remove)
        }
        stopSelfResult(latestStart)
    }

    override fun onDestroy() {
        detachController()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promote(token: MediaSession.Token?): Boolean {
        val notification = MediaSessionCore.foregroundNotification(token)
            ?: NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(applicationInfo.loadLabel(packageManager))
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setOnlyAlertOnce(true)
                .build()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                @Suppress("DEPRECATION")
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: RuntimeException) {
            AppLogger.w(TAG, "Media foreground promotion failed", e)
            false
        }
    }

    private fun acquireWakeLock() {
        val previous = wakeLock
        wakeLock = WakeLockCompat.acquire(this, "$packageName:WebMediaPlayback", WAKE_LOCK_TIMEOUT)
        WakeLockCompat.release(previous)
        handler.removeCallbacks(renewLock)
        if (wakeLock != null && controller != null) handler.postDelayed(renewLock, WAKE_LOCK_TIMEOUT / 2)
    }

    private fun releaseWakeLock() {
        handler.removeCallbacks(renewLock)
        WakeLockCompat.release(wakeLock)
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "wta_media_session"
        const val NOTIFICATION_ID = 3100
        private const val TAG = "WebMediaPlayback"
        private const val ACTION_PLAYING = "com.webtoapp.media.PLAYING"
        private const val ACTION_PAUSED = "com.webtoapp.media.PAUSED"
        private const val ACTION_MEDIA_COMMAND = "com.webtoapp.media.COMMAND"
        private const val EXTRA_COMMAND = "command"
        private const val EXTRA_SESSION = "session"
        private const val WAKE_LOCK_TIMEOUT = 4L * 60L * 60L * 1000L
        private val notifications = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        private val revision = AtomicLong()

        private fun ensureChannel(context: Context) {
            SafeNotificationChannels.ensure(context, CHANNEL_ID, "Media playback", NotificationManager.IMPORTANCE_LOW) {
                setShowBadge(false)
            }
        }

        internal fun updateNotification(context: Context, notification: Notification?) {
            val version = revision.incrementAndGet()
            notifications.launch {
                if (version != revision.get()) return@launch
                val manager = context.getSystemService(NotificationManager::class.java) ?: return@launch
                try {
                    if (notification == null) {
                        manager.cancel(NOTIFICATION_ID)
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            manager.getNotificationChannel(CHANNEL_ID) == null
                        ) ensureChannel(context)
                        if (version == revision.get()) manager.notify(NOTIFICATION_ID, notification)
                    }
                } catch (e: SecurityException) {
                    AppLogger.w(TAG, "Media notification access denied", e)
                }
            }
        }

        internal fun start(context: Context, token: MediaSession.Token) {
            val intent = Intent(context, WebMediaPlaybackService::class.java)
                .setAction(ACTION_PLAYING)
                .putExtra(EXTRA_SESSION, token)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: RuntimeException) {
                AppLogger.w(TAG, "Media service start rejected", e)
            }
        }

        internal fun commandPendingIntent(
            context: Context,
            token: MediaSession.Token,
            command: String
        ): PendingIntent {
            val intent = Intent(context, WebMediaPlaybackService::class.java)
                .setAction(ACTION_MEDIA_COMMAND)
                .putExtra(EXTRA_SESSION, token)
                .putExtra(EXTRA_COMMAND, command)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, command.hashCode(), intent, flags)
            } else {
                PendingIntent.getService(context, command.hashCode(), intent, flags)
            }
        }
    }
}
