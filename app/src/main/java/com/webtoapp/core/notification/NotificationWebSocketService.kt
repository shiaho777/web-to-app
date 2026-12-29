package com.webtoapp.core.notification

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.WakeLockCompat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class NotificationWebSocketService : Service() {

    companion object {
        private const val TAG = "NotificationWebSocketService"
        private const val CHANNEL_ID = "websocket_notification_channel"
        private const val FOREGROUND_NOTIFICATION_ID = 10003
        private const val PREFS_NAME = "websocket_notification_config"
        private const val ACTION_RESTART = "com.webtoapp.action.RESTART_WEBSOCKET_NOTIFICATION"
        private const val ACTION_STOP = "com.webtoapp.action.STOP_WEBSOCKET_NOTIFICATION"
        private const val RESTART_REQUEST_CODE = 41003
        private const val RESTART_DELAY_MS = 30_000L
        private const val MIN_RECONNECT_MS = 2_000L
        private const val MAX_RECONNECT_MS = 60_000L
        private const val PING_INTERVAL_MS = 30_000L

        private const val EXTRA_WS_URL = "ws_url"
        private const val EXTRA_WS_HEADERS = "ws_headers"
        private const val EXTRA_REGISTER_URL = "register_url"
        private const val EXTRA_REGISTER_HEADERS = "register_headers"
        private const val EXTRA_AUTH_TOKEN = "auth_token"
        private const val EXTRA_CLICK_URL = "click_url"
        private const val EXTRA_APP_NAME = "app_name"
        private const val PREF_DEVICE_ID = "device_id"

        @Volatile
        private var isRunning = false

        @Volatile
        private var stopRequested = false

        fun start(
            context: Context,
            appName: String = "",
            wsUrl: String,
            wsHeaders: String = "",
            registerUrl: String = "",
            registerHeaders: String = "",
            authToken: String = "",
            clickUrl: String = ""
        ) {
            if (isRunning) {
                AppLogger.w(TAG, "WebSocket notification service already running")
                return
            }
            stopRequested = false
            if (wsUrl.isBlank()) {
                AppLogger.w(TAG, "WebSocket URL is blank, skip start")
                return
            }

            val intent = Intent(context, NotificationWebSocketService::class.java).apply {
                putExtra(EXTRA_WS_URL, wsUrl)
                putExtra(EXTRA_WS_HEADERS, wsHeaders)
                putExtra(EXTRA_REGISTER_URL, registerUrl)
                putExtra(EXTRA_REGISTER_HEADERS, registerHeaders)
                putExtra(EXTRA_AUTH_TOKEN, authToken)
                putExtra(EXTRA_CLICK_URL, clickUrl)
                putExtra(EXTRA_APP_NAME, appName)
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                AppLogger.i(TAG, "WebSocket notification service start requested")
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to start WebSocket notification service", e)
            }
        }

        fun stop(context: Context) {
            try {
                stopRequested = true
                clearPersistedConfig(context)
                cancelRestart(context)
                context.stopService(Intent(context, NotificationWebSocketService::class.java))
                AppLogger.i(TAG, "WebSocket notification service stop requested")
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to stop WebSocket notification service", e)
            }
        }

        fun isServiceRunning(): Boolean = isRunning

        fun restoreIfNeeded(context: Context) {
            if (isRunning) return
            val intent = restoreIntent(context) ?: return
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                AppLogger.i(TAG, "WebSocket notification service restored from persistence")
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to restore WebSocket notification service", e)
            }
        }

        private fun clearPersistedConfig(context: Context) {
            val deviceId = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREF_DEVICE_ID, null)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
            if (!deviceId.isNullOrBlank()) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(PREF_DEVICE_ID, deviceId)
                    .apply()
            }
        }

        private fun persistConfig(
            context: Context,
            appName: String,
            wsUrl: String,
            wsHeaders: String,
            registerUrl: String,
            registerHeaders: String,
            authToken: String,
            clickUrl: String
        ) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(EXTRA_APP_NAME, appName)
                .putString(EXTRA_WS_URL, wsUrl)
                .putString(EXTRA_WS_HEADERS, wsHeaders)
                .putString(EXTRA_REGISTER_URL, registerUrl)
                .putString(EXTRA_REGISTER_HEADERS, registerHeaders)
                .putString(EXTRA_AUTH_TOKEN, authToken)
                .putString(EXTRA_CLICK_URL, clickUrl)
                .apply()
        }

        private fun restoreIntent(context: Context): Intent? {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val wsUrl = prefs.getString(EXTRA_WS_URL, "") ?: ""
            if (wsUrl.isBlank()) return null
            return Intent(context, NotificationWebSocketService::class.java).apply {
                putExtra(EXTRA_APP_NAME, prefs.getString(EXTRA_APP_NAME, "") ?: "")
                putExtra(EXTRA_WS_URL, wsUrl)
                putExtra(EXTRA_WS_HEADERS, prefs.getString(EXTRA_WS_HEADERS, "") ?: "")
                putExtra(EXTRA_REGISTER_URL, prefs.getString(EXTRA_REGISTER_URL, "") ?: "")
                putExtra(EXTRA_REGISTER_HEADERS, prefs.getString(EXTRA_REGISTER_HEADERS, "") ?: "")
                putExtra(EXTRA_AUTH_TOKEN, prefs.getString(EXTRA_AUTH_TOKEN, "") ?: "")
                putExtra(EXTRA_CLICK_URL, prefs.getString(EXTRA_CLICK_URL, "") ?: "")
            }
        }

        fun scheduleRestart(context: Context) {
            try {
                val intent = Intent(context, NotificationWebSocketService::class.java).apply {
                    action = ACTION_RESTART
                }
                val pending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(
                        context,
                        RESTART_REQUEST_CODE,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                } else {
                    PendingIntent.getService(
                        context,
                        RESTART_REQUEST_CODE,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val triggerAt = SystemClock.elapsedRealtime() + RESTART_DELAY_MS
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
                } else {
                    alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to schedule WebSocket restart", e)
            }
        }

        private fun cancelRestart(context: Context) {
            try {
                val intent = Intent(context, NotificationWebSocketService::class.java).apply {
                    action = ACTION_RESTART
                }
                val pending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(
                        context,
                        RESTART_REQUEST_CODE,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
                    )
                } else {
                    PendingIntent.getService(
                        context,
                        RESTART_REQUEST_CODE,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
                    )
                }
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                alarmManager.cancel(pending)
            } catch (_: Exception) {
            }
        }

        fun getOrCreateDeviceId(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = prefs.getString(PREF_DEVICE_ID, null)
            if (!existing.isNullOrBlank()) return existing
            val androidId = try {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            } catch (_: Exception) {
                null
            }
            val deviceId = if (!androidId.isNullOrBlank()) {
                "android_$androidId"
            } else {
                "android_${UUID.randomUUID()}"
            }
            prefs.edit().putString(PREF_DEVICE_ID, deviceId).apply()
            return deviceId
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var eventStream: okhttp3.Call? = null
    private var lease: java.io.RandomAccessFile? = null
    private var publicStream = false
    private var okHttpClient: OkHttpClient? = null
    private val connecting = AtomicBoolean(false)
    private val shouldReconnect = AtomicBoolean(true)
    private val reconnectAttempt = AtomicInteger(0)
    private val lastMessageAt = AtomicLong(0L)

    private var wsUrl: String = ""
    private var wsHeaders: String = ""
    private var registerUrl: String = ""
    private var registerHeaders: String = ""
    private var authToken: String = ""
    private var clickUrl: String = ""
    private var appName: String = ""
    private var deviceId: String = ""

    private var networkMonitor: android.net.ConnectivityManager.NetworkCallback? = null

    private fun monitorNetwork() {
        if (Build.VERSION.SDK_INT < 24 || networkMonitor != null) return
        val manager = getSystemService(android.net.ConnectivityManager::class.java) ?: return
        val listener = object : android.net.ConnectivityManager.NetworkCallback() {
            private var current: android.net.Network? = null
            private var observed = false

            override fun onAvailable(network: android.net.Network) {
                val changed = observed && network != current
                current = network
                observed = true
                mainHandler.post {
                    if (networkMonitor !== this || !isRunning || stopRequested) return@post
                    if (!changed && (connected.get() || connecting.get())) return@post
                    mainHandler.removeCallbacks(reconnectRunnable)
                    reconnectAttempt.set(0)
                    if (changed) {
                        closeWebSocket()
                        connecting.set(false)
                    }
                    connectWebSocket(force = true)
                }
            }

            override fun onLost(network: android.net.Network) {
                if (current == network) current = null
            }
        }
        try {
            networkMonitor = listener
            manager.registerDefaultNetworkCallback(listener)
        } catch (error: RuntimeException) {
            networkMonitor = null
            AppLogger.w(TAG, "Cannot observe default network", error)
        }
    }

    private val reconnectRunnable = Runnable { connectWebSocket(force = true) }
    private val pingRunnable = object : Runnable {
        override fun run() {
            try {
                val socket = webSocket
                if (socket != null && !publicStream) {
                    socket.send("""{"type":"ping","ts":${System.currentTimeMillis()}}""")
                }
            } catch (_: Exception) {
            }
            if (isRunning && !PushNotificationHelper.canPostNotifications(this@NotificationWebSocketService)) {
                stopRequested = true
                shouldReconnect.set(false)
                stopSelfGracefully()
            }
            if (isRunning) {
                mainHandler.postDelayed(this, PING_INTERVAL_MS)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        deviceId = getOrCreateDeviceId(this)
        okHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isRunning) {
            try {
                val earlyNotification = createForegroundNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        FOREGROUND_NOTIFICATION_ID,
                        earlyNotification,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(FOREGROUND_NOTIFICATION_ID, earlyNotification)
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "early startForeground failed", e)
            }
        }

        if (intent?.action == ACTION_STOP) {
            SmartNotifications.pause(this)
            stopRequested = true
            shouldReconnect.set(false)
            stopSelfGracefully()
            return START_NOT_STICKY
        }

        val mode = com.webtoapp.WebToAppApplication.shellMode
        val config = if (mode.isShellMode()) mode.getConfig() else null
        val approved = config?.let { NotificationSource.stream(this, it) }
        if (NoticeState.paused(this) || !PushNotificationHelper.canPostNotifications(this) ||
            config != null && approved == null) {
            stopRequested = true
            stopSelfGracefully()
            return START_NOT_STICKY
        }
        if (isRunning && (intent?.action == ACTION_RESTART || wsUrl == approved)) return START_STICKY
        if (intent?.action == ACTION_RESTART) {
            val restored = restoreIntent(this)
            if (restored != null) {
                return onStartCommand(restored, flags, startId)
            }
            stopSelf()
            return START_NOT_STICKY
        }

        wsUrl = intent?.getStringExtra(EXTRA_WS_URL).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_WS_URL, "") ?: ""
        }
        wsHeaders = intent?.getStringExtra(EXTRA_WS_HEADERS).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_WS_HEADERS, "") ?: ""
        }
        registerUrl = intent?.getStringExtra(EXTRA_REGISTER_URL).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_REGISTER_URL, "") ?: ""
        }
        registerHeaders = intent?.getStringExtra(EXTRA_REGISTER_HEADERS).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_REGISTER_HEADERS, "") ?: ""
        }
        authToken = intent?.getStringExtra(EXTRA_AUTH_TOKEN).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_AUTH_TOKEN, "") ?: ""
        }
        clickUrl = intent?.getStringExtra(EXTRA_CLICK_URL).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_CLICK_URL, "") ?: ""
        }
        appName = intent?.getStringExtra(EXTRA_APP_NAME).orEmpty().ifBlank {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(EXTRA_APP_NAME, "") ?: ""
        }

        if (config != null && approved != null) {
            val item = requireNotNull(config.notificationConfig)
            publicStream = item.wsUrl.isBlank()
            wsUrl = approved
            wsHeaders = if (publicStream) "" else item.wsHeaders
            registerUrl = if (publicStream) "" else item.registerUrl
            registerHeaders = if (publicStream) "" else item.registerHeaders
            authToken = if (publicStream) "" else item.authToken
            clickUrl = item.clickUrl
            appName = config.appName
        }
        if (wsUrl.isBlank()) {
            AppLogger.w(TAG, "Missing WebSocket URL, stopping service")
            stopSelf()
            return START_NOT_STICKY
        }

        if (lease == null) lease = NoticeState.acquire(this)
        if (lease == null) {
            stopRequested = true
            stopSelf()
            return START_NOT_STICKY
        }
        if (isRunning) {
            closeWebSocket()
            mainHandler.removeCallbacks(reconnectRunnable)
            connecting.set(false)
        }
        NoticeState.update(this) { it.put("listening", NoticeState.hash(wsUrl)) }
        stopRequested = false
        cancelRestart(this)
        persistConfig(this, appName, wsUrl, wsHeaders, registerUrl, registerHeaders, authToken, clickUrl)
        shouldReconnect.set(true)
        isRunning = true

        try {
            val notification = createForegroundNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "startForeground failed", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (config != null) NotificationJobService.streamStarted(this)
        Thread {
            try {
                maybeRegisterDevice()
            } catch (e: Exception) {
                AppLogger.e(TAG, "Device registration failed", e)
            }
            mainHandler.post {
                if (!isRunning || stopRequested) return@post
                monitorNetwork()
                connectWebSocket(force = true)
            }
        }.start()

        mainHandler.removeCallbacks(pingRunnable)
        mainHandler.postDelayed(pingRunnable, PING_INTERVAL_MS)
        mainHandler.removeCallbacks(recovery)
        mainHandler.postDelayed(recovery,10000L)

        AppLogger.i(TAG, "Notification stream started")
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        networkMonitor?.let { listener ->
            networkMonitor = null
            try {
                getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(listener)
            } catch (error: RuntimeException) {
                AppLogger.w(TAG, "Network callback removal failed", error)
            }
        }
        mainHandler.removeCallbacks(recovery)
        connecting.set(false)
        mainHandler.removeCallbacks(reconnectRunnable)
        mainHandler.removeCallbacks(pingRunnable)
        closeWebSocket()
        releaseWakeLock()
        lease?.close()
        lease = null
        val current = com.webtoapp.WebToAppApplication.shellMode.getConfig()
        if (!stopRequested && shouldReconnect.get() && current != null &&
            NotificationSource.stream(this, current) == wsUrl && !NoticeState.paused(this)) {
            scheduleRestart(this)
        }
        shouldReconnect.set(false)
        super.onDestroy()
    }

    private fun stopSelfGracefully() {
        isRunning = false
        mainHandler.removeCallbacks(recovery)
        connecting.set(false)
        mainHandler.removeCallbacks(reconnectRunnable)
        mainHandler.removeCallbacks(pingRunnable)
        closeWebSocket()
        releaseWakeLock()
        stopSelf()
    }

    private fun connectWebSocket(force: Boolean) {
        if (!shouldReconnect.get() || !isRunning || stopRequested) return
        if (wsUrl.isBlank()) return
        if (!force && webSocket != null) return
        if (!connecting.compareAndSet(false, true)) return

        closeWebSocket()
        acquireWakeLock()

        try {
            val events = wsUrl.startsWith("https://", true)
            val builder = Request.Builder().url(if (events) wsUrl else normalizeWsUrl(wsUrl))
            parseHeaders(wsHeaders).forEach { (k, v) -> builder.header(k, v) }
            if (authToken.isNotBlank() && !parseHeaders(wsHeaders).keys.any { it.equals("Authorization", true) }) {
                builder.header("Authorization", "Bearer $authToken")
            }
            if (!publicStream) builder.header("X-Device-Id", deviceId)
            if (!publicStream && appName.isNotBlank() && appName.all { it.code in 32..126 }) {
                builder.header("X-App-Name", appName)
            }

            val client = okHttpClient ?: return
            if (events) {
                val reader = NotificationEvents(this, wsUrl)
                val call = client.newBuilder().readTimeout(95, TimeUnit.SECONDS).build().newCall(reader.prepare(builder))
                eventStream = call
                Thread({
                    try {
                        call.execute().use { response ->
                            reader.read(response, {
                                if (eventStream === call) {
                                    connected.set(true)
                                    connecting.set(false)
                                    reconnectAttempt.set(0)
                                    updateForegroundNotification(true)
                                    SmartNotifications.settings()?.takeIf { it.background && it.pollUrl.isNotBlank() }?.let(::refresh)
                                }
                            }, { eventStream === call && isRunning && !stopRequested }) { text -> handleIncomingMessage(text) }
                        }
                    } catch (error: Exception) {
                        if (!call.isCanceled()) AppLogger.w(TAG, "Event stream disconnected")
                    } finally {
                        mainHandler.post {
                            if (eventStream === call) {
                                eventStream = null
                                connecting.set(false)
                                connected.set(false)
                                updateForegroundNotification(false)
                                scheduleReconnect()
                            }
                        }
                    }
                }, "notification-events").start()
                return
            }
            webSocket = client.newWebSocket(builder.build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (webSocket !== this@NotificationWebSocketService.webSocket) return
                    connecting.set(false)
                    connected.set(true)
                    SmartNotifications.settings()?.takeIf { it.background && it.type == "smart" && it.pollUrl.isNotBlank() }?.let(::refresh)
                    reconnectAttempt.set(0)
                    lastMessageAt.set(System.currentTimeMillis())
                    AppLogger.i(TAG, "WebSocket connected")
                    if (!publicStream) try {
                        val hello = JSONObject()
                            .put("type", "hello")
                            .put("deviceId", deviceId)
                            .put("platform", "android")
                            .put("appName", appName)
                            .put("ts", System.currentTimeMillis())
                        if (authToken.isNotBlank()) hello.put("token", authToken)
                        SmartNotifications.resumeHello(this@NotificationWebSocketService, wsUrl, hello)
                        webSocket.send(hello.toString())
                    } catch (e: Exception) {
                        AppLogger.e(TAG, "Failed to send hello", e)
                    }
                    updateForegroundNotification(connected = true)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    lastMessageAt.set(System.currentTimeMillis())
                    if (webSocket === this@NotificationWebSocketService.webSocket) handleIncomingMessage(text)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    lastMessageAt.set(System.currentTimeMillis())
                    if (webSocket === this@NotificationWebSocketService.webSocket && bytes.size <= 1048576) handleIncomingMessage(bytes.utf8())
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (webSocket !== this@NotificationWebSocketService.webSocket) return
                    connecting.set(false)
                    AppLogger.w(TAG, "WebSocket closed: $code")
                    connected.set(false)
                    this@NotificationWebSocketService.webSocket = null
                    updateForegroundNotification(connected = false)
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (webSocket !== this@NotificationWebSocketService.webSocket) return
                    connecting.set(false)
                    AppLogger.e(TAG, "WebSocket failure", t)
                    connected.set(false)
                    this@NotificationWebSocketService.webSocket = null
                    updateForegroundNotification(connected = false)
                    scheduleReconnect()
                }
            })
        } catch (e: Exception) {
            connecting.set(false)
            AppLogger.e(TAG, "Failed to connect WebSocket", e)
            scheduleReconnect()
        } finally {
            releaseWakeLock()
        }
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect.get() || !isRunning) return
        val attempt = reconnectAttempt.incrementAndGet()
        val delay = (MIN_RECONNECT_MS * (1L shl (attempt - 1).coerceAtMost(5)))
            .coerceAtMost(MAX_RECONNECT_MS)
        mainHandler.removeCallbacks(reconnectRunnable)
        mainHandler.postDelayed(reconnectRunnable, delay)
        AppLogger.i(TAG, "Reconnect scheduled in ${delay}ms (attempt=$attempt)")
    }

    private fun closeWebSocket() {
        connected.set(false)
        val previous = eventStream
        eventStream = null
        previous?.cancel()
        try {
            webSocket?.close(1000, "shutdown")
        } catch (_: Exception) {
        }
        try {
            webSocket?.cancel()
        } catch (_: Exception) {
        }
        webSocket = null
    }

    private fun maybeRegisterDevice() {
        if (registerUrl.isBlank()) return
        val client = okHttpClient ?: return
        val payload = JSONObject()
            .put("deviceId", deviceId)
            .put("platform", "android")
            .put("appName", appName)
            .put("ts", System.currentTimeMillis())
        if (authToken.isNotBlank()) payload.put("token", authToken)

        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder().url(registerUrl).post(body)
        parseHeaders(registerHeaders).forEach { (k, v) -> builder.header(k, v) }
        if (authToken.isNotBlank() && !parseHeaders(registerHeaders).keys.any { it.equals("Authorization", true) }) {
            builder.header("Authorization", "Bearer $authToken")
        }
        builder.header("X-Device-Id", deviceId)

        client.newCall(builder.build()).execute().use { response ->
            AppLogger.i(TAG, "Register response: ${response.code}")
        }
    }

    private fun handleIncomingMessage(raw: String): Boolean {
        if (!isRunning || stopRequested) return false
        val url = wsUrl.takeIf { !publicStream && it.startsWith("ws", true) }
        val accepted = SmartNotifications.receive(this,raw,appName,clickUrl,false,url)
        if (!accepted) webSocket?.cancel()
        return accepted
    }

    private val fetching = AtomicBoolean(false)
    private val connected = AtomicBoolean(false)
    private val lastRecovery = AtomicLong(0L)
    private val recovery = object : Runnable {
        override fun run() {
            val config = SmartNotifications.settings() ?: return
            if (!isRunning || stopRequested || !config.background || config.type != "smart" || config.pollUrl.isBlank()) return
            if (!connected.get()) refresh(config)
            mainHandler.postDelayed(this, config.pollIntervalMinutes.coerceIn(5,1440) * 60000L)
        }
    }

    private fun refresh(config: com.webtoapp.core.shell.NotificationShellConfig) {
        val client = okHttpClient ?: return
        val now = SystemClock.elapsedRealtime()
        val last = lastRecovery.get()
        if (last > 0 && now - last < 60000L || !fetching.compareAndSet(false,true)) return
        lastRecovery.set(now)
        Thread {
            try {
                val request = Request.Builder().url(config.pollUrl).header("Accept","application/json")
                SmartNotifications.headers(config.pollHeaders).forEach { (name,value) -> request.header(name,value) }
                if (config.pollMethod.equals("POST",true)) request.post("".toRequestBody())
                client.newBuilder().callTimeout(25,TimeUnit.SECONDS).followRedirects(false).build()
                    .newCall(request.build()).execute().use { response ->
                        if (response.isSuccessful && isRunning && !stopRequested) {
                            val payload = response.peekBody(1048577L).string()
                            SmartNotifications.receive(this,payload,appName,clickUrl,true)
                        }
                    }
            } catch (error: Exception) {
                AppLogger.w(TAG,"Notification recovery failed",error)
            } finally {
                fetching.set(false)
            }
        }.start()
    }

    private fun createNotificationChannel() {
        com.webtoapp.util.SafeNotificationChannels.ensure(
            context = this,
            id = CHANNEL_ID,
            name = Strings.smartListening,
            importance = NotificationManager.IMPORTANCE_DEFAULT,
            description = Strings.smartListening
        ) { setShowBadge(true) }
    }

    private fun createForegroundNotification(connected: Boolean = false): Notification {
        val stopIntent = Intent(this, NotificationWebSocketService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val iconResId = applicationInfo.icon.takeIf { it != 0 } ?: android.R.drawable.ic_menu_info_details
        val title = (if (appName.isNotBlank()) appName else Strings.genericAppLabel) +
            " - " + Strings.notificationConfigTitle
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(Strings.smartListening)
            .setSmallIcon(iconResId)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(NotificationClick.pendingIntent(this, ""))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                Strings.stop,
                stopPendingIntent
            )
            .build()
    }

    private fun updateForegroundNotification(connected: Boolean) {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(FOREGROUND_NOTIFICATION_ID, createForegroundNotification(connected))
        } catch (_: Exception) {
        }
    }

    private fun normalizeWsUrl(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("ws://") || trimmed.startsWith("wss://") -> trimmed
            trimmed.startsWith("https://") -> "wss://" + trimmed.removePrefix("https://")
            trimmed.startsWith("http://") -> "ws://" + trimmed.removePrefix("http://")
            else -> trimmed
        }
    }

    private fun parseHeaders(raw: String) = SmartNotifications.headers(raw)

    private fun acquireWakeLock() {
        synchronized(this) {
            if (wakeLock?.isHeld == true) return
            wakeLock = WakeLockCompat.acquire(this, "WebToApp:WebSocketWakeLock", 15_000L)
        }
    }

    private fun releaseWakeLock() {
        synchronized(this) {
            WakeLockCompat.release(wakeLock)
            wakeLock = null
        }
    }
}
