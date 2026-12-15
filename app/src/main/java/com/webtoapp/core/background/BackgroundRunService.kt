package com.webtoapp.core.background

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
import com.webtoapp.core.logging.AppLogger
import androidx.core.app.NotificationCompat
import com.webtoapp.R
import com.webtoapp.core.i18n.Strings
import com.webtoapp.util.SafeNotificationChannels
import com.webtoapp.util.WakeLockCompat

class BackgroundRunService : Service() {

    companion object {
        private const val TAG = "BackgroundRunService"
        private const val CHANNEL_ID = "background_run_channel"
        private const val NOTIFICATION_ID = 10001
        private const val WAKELOCK_TIMEOUT_MS = 4 * 60 * 60 * 1000L
        private const val WAKELOCK_RENEWAL_INTERVAL_MS = 3 * 60 * 60 * 1000L
        private const val ACTION_STOP = "com.webtoapp.action.STOP_BACKGROUND_RUN"
        private const val ACTION_RESTART = "com.webtoapp.action.RESTART_BACKGROUND_RUN"
        private const val PREFS_NAME = "background_run_config"
        private const val PREFS_ONCE = "background_run_once"
        private const val KEY_BATTERY_EXEMPTION_ASKED = "battery_exemption_asked"
        private const val RESTART_REQUEST_CODE = 41001
        private const val RESTART_DELAY_MS = 60_000L

        private const val EXTRA_APP_NAME = "app_name"
        private const val EXTRA_NOTIFICATION_TITLE = "notification_title"
        private const val EXTRA_NOTIFICATION_CONTENT = "notification_content"
        private const val EXTRA_KEEP_CPU_AWAKE = "keep_cpu_awake"

        private var isRunning = false

        fun start(
            context: Context,
            appName: String = "",
            notificationTitle: String? = null,
            notificationContent: String? = null,
            keepCpuAwake: Boolean = true
        ) {
            val intent = Intent(context, BackgroundRunService::class.java).apply {
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_NOTIFICATION_TITLE, notificationTitle)
                putExtra(EXTRA_NOTIFICATION_CONTENT, notificationContent)
                putExtra(EXTRA_KEEP_CPU_AWAKE, keepCpuAwake)
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                AppLogger.w(TAG, "后台运行服务启动请求已发送")
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to start background service", e)
            }
        }

        fun stop(context: Context) {
            try {
                clearPersistedConfig(context)
                cancelRestart(context)
                context.stopService(Intent(context, BackgroundRunService::class.java))
                AppLogger.w(TAG, "后台运行服务停止请求已发送")
            } catch (e: Exception) {
                AppLogger.e(TAG, "停止后台运行服务失败", e)
            }
        }

        fun isServiceRunning(): Boolean = isRunning

        fun requestIgnoreBatteryOptimizations(context: Context) {
            try {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == false) {
                    val intent = Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                    ).apply {
                        data = android.net.Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    AppLogger.i(TAG, "已请求忽略电池优化")
                } else {
                    AppLogger.i(TAG, "已在电池优化白名单中")
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "请求忽略电池优化失败", e)
            }
        }

        fun maybeRequestBatteryExemption(context: Context) {
            try {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    ?: return
                if (powerManager.isIgnoringBatteryOptimizations(context.packageName)) return
                val oncePrefs = context.getSharedPreferences(PREFS_ONCE, Context.MODE_PRIVATE)
                if (oncePrefs.getBoolean(KEY_BATTERY_EXEMPTION_ASKED, false)) return
                oncePrefs.edit().putBoolean(KEY_BATTERY_EXEMPTION_ASKED, true).apply()
                requestIgnoreBatteryOptimizations(context)
            } catch (e: Exception) {
                AppLogger.e(TAG, "电池豁免请求失败", e)
            }
        }

        private fun persistConfig(
            context: Context,
            appName: String,
            notificationTitle: String?,
            notificationContent: String?,
            keepCpuAwake: Boolean
        ) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(EXTRA_APP_NAME, appName)
                .putString(EXTRA_NOTIFICATION_TITLE, notificationTitle)
                .putString(EXTRA_NOTIFICATION_CONTENT, notificationContent)
                .putBoolean(EXTRA_KEEP_CPU_AWAKE, keepCpuAwake)
                .apply()
        }

        private fun clearPersistedConfig(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        }

        private fun restoreIntent(context: Context): Intent? {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val appName = prefs.getString(EXTRA_APP_NAME, "") ?: ""
            val keepCpuAwake = prefs.getBoolean(EXTRA_KEEP_CPU_AWAKE, true)
            val notificationTitle = prefs.getString(EXTRA_NOTIFICATION_TITLE, null)
            val notificationContent = prefs.getString(EXTRA_NOTIFICATION_CONTENT, null)

            if (!prefs.contains(EXTRA_KEEP_CPU_AWAKE)) {
                return null
            }

            return Intent(context, BackgroundRunService::class.java).apply {
                action = ACTION_RESTART
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_NOTIFICATION_TITLE, notificationTitle)
                putExtra(EXTRA_NOTIFICATION_CONTENT, notificationContent)
                putExtra(EXTRA_KEEP_CPU_AWAKE, keepCpuAwake)
            }
        }

        private fun cancelRestart(context: Context) {
            runCatching { cancelRestartAlarm(context) }
                .onFailure { AppLogger.w(TAG, "Failed to cancel background restart", it) }
        }

        private fun cancelRestartAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, BackgroundRunService::class.java).apply { action = ACTION_RESTART }
            val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
            pendingIntent?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
        }

        private fun scheduleRestart(context: Context, reason: String) {
            val restartIntent = restoreIntent(context) ?: run {
                AppLogger.w(TAG, "无可恢复配置，跳过后台服务重启调度: $reason")
                return
            }
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    context,
                    RESTART_REQUEST_CODE,
                    restartIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getService(
                    context,
                    RESTART_REQUEST_CODE,
                    restartIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            val triggerAtMs = SystemClock.elapsedRealtime() + RESTART_DELAY_MS
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtMs,
                pendingIntent
            )
            AppLogger.w(TAG, "已调度后台服务重启: reason=$reason, delay=${RESTART_DELAY_MS}ms")
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var allowAutoRestart: Boolean = false
    private val wakeLockRenewalHandler = Handler(Looper.getMainLooper())
    private val wakeLockRenewalRunnable = object : Runnable {
        override fun run() {
            if (!allowAutoRestart || wakeLock == null) return
            releaseWakeLock()
            acquireWakeLock()
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppLogger.w(TAG, "后台运行服务创建")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        if (intent?.action == ACTION_STOP) return stopRunning()
        val request = if (intent == null || intent.action == ACTION_RESTART) {
            restoreIntent(this) ?: return stopRunning()
        } else {
            intent
        }
        val appName = request.getStringExtra(EXTRA_APP_NAME).orEmpty()
        val notificationTitle = request.getStringExtra(EXTRA_NOTIFICATION_TITLE)
        val notificationContent = request.getStringExtra(EXTRA_NOTIFICATION_CONTENT)
        val keepCpuAwake = request.getBooleanExtra(EXTRA_KEEP_CPU_AWAKE, true)

        try {
            val notification = createNotification(
                title = notificationTitle ?: (if (appName.isNotEmpty()) appName else Strings.genericAppLabel) + " ${Strings.appRunningInBackground}",
                content = notificationContent ?: Strings.tapToReturnToApp
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {

                startForeground(NOTIFICATION_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
        } catch (e: Exception) {
            AppLogger.e(TAG, "startForeground 失败，服务无法启动", e)
            return stopRunning()
        }

        persistConfig(this, appName, notificationTitle, notificationContent, keepCpuAwake)
        allowAutoRestart = true
        cancelRestart(this)
        if (keepCpuAwake) acquireWakeLock() else releaseWakeLock()

        AppLogger.w(TAG, "Background service started: appName=$appName, keepCpuAwake=$keepCpuAwake")

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopRunning(): Int {
        allowAutoRestart = false
        isRunning = false
        releaseWakeLock()
        clearPersistedConfig(this)
        cancelRestart(this)
        stopSelf()
        return START_NOT_STICKY
    }

    private fun restartIfEnabled(reason: String) {
        if (!allowAutoRestart) return
        runCatching { scheduleRestart(this, reason) }
            .onFailure { AppLogger.w(TAG, "Failed to schedule background restart", it) }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        restartIfEnabled("task_removed")
    }

    override fun onDestroy() {
        isRunning = false
        releaseWakeLock()
        restartIfEnabled("service_destroyed")
        allowAutoRestart = false
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        SafeNotificationChannels.ensure(
            context = this,
            id = CHANNEL_ID,
            name = Strings.backgroundRunChannelName.ifBlank { "Background" },
            importance = NotificationManager.IMPORTANCE_LOW,
            description = Strings.backgroundRunChannelDescription
        ) {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
    }

    private fun createNotification(title: String, content: String): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val stopIntent = Intent(this, BackgroundRunService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconResId = applicationInfo.icon.takeIf { it != 0 } ?: R.mipmap.ic_launcher

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(iconResId)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .apply {
                if (pendingIntent != null) {
                    setContentIntent(pendingIntent)
                }
            }
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                Strings.backgroundRunStop,
                stopPendingIntent
            )
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLockRenewalHandler.removeCallbacks(wakeLockRenewalRunnable)

        wakeLock = WakeLockCompat.acquire(
            this,
            "WebToApp:BackgroundRunWakeLock",
            WAKELOCK_TIMEOUT_MS
        )
        if (wakeLock?.isHeld == true) {
            wakeLockRenewalHandler.postDelayed(wakeLockRenewalRunnable, WAKELOCK_RENEWAL_INTERVAL_MS)
            AppLogger.w(TAG, "WakeLock 已获取 (超时=${WAKELOCK_TIMEOUT_MS}ms)")
        }
    }

    private fun releaseWakeLock() {
        wakeLockRenewalHandler.removeCallbacks(wakeLockRenewalRunnable)
        if (wakeLock?.isHeld == true) {
            AppLogger.w(TAG, "WakeLock 已释放")
        }
        WakeLockCompat.release(wakeLock)
        wakeLock = null
    }
}
