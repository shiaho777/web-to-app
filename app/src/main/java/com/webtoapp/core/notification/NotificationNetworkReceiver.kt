package com.webtoapp.core.notification

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellConfig

class NotificationNetworkReceiver : BroadcastReceiver() {
    companion object {
        private const val ACTION = "com.webtoapp.notification.NETWORK_READY"
        private const val TAG = "NotificationNetwork"

        @Volatile private var registered = false

        private fun operation(context: Context, flags: Int) = PendingIntent.getBroadcast(
            context, 0x574e03, Intent(context, NotificationNetworkReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_IMMUTABLE or flags
        )

        private fun eligible(context: Context, config: ShellConfig) =
            config.notificationEnabled && config.notificationConfig?.background == true &&
                !NoticeState.paused(context) && PushNotificationHelper.canPostNotifications(context)

        @Synchronized
        fun register(context: Context, config: ShellConfig) {
            if (!eligible(context, config)) {
                remove(context)
                return
            }
            if (registered && operation(context, PendingIntent.FLAG_NO_CREATE) != null) return
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            try {
                manager.registerNetworkCallback(request, requireNotNull(operation(context, 0)))
                registered = true
            } catch (error: RuntimeException) {
                AppLogger.w(TAG, "Network event registration unavailable", error)
            }
        }

        @Synchronized
        fun remove(context: Context) {
            registered = false
            val pending = operation(context, PendingIntent.FLAG_NO_CREATE) ?: return
            try {
                context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(pending)
            } catch (error: RuntimeException) {
                AppLogger.w(TAG, "Network event removal failed", error)
            } finally {
                pending.cancel()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val config = WebToAppApplication.shellMode.getConfig() ?: return
        if (!eligible(context, config)) {
            remove(context)
            return
        }
        if (NoticeState.listening(context) || NotificationPollingService.isServiceRunning()) return
        val live = NotificationSource.stream(context, config) != null
        if (!live && NotificationSource.automatic(context, config) == null && config.notificationConfig?.pollUrl.isNullOrBlank()) return
        val now = SystemClock.elapsedRealtime()
        val due = NoticeState.update(context) {
            val last = it.optLong("networkWake", -1L)
            val interval = if (live) 60000L else 300000L
            if (last >= 0L && now - last in 0L until interval) false
            else {
                it.put("networkWake", now)
                true
            }
        }
        if (due) {
            try {
                NotificationJobService.recover(context, live)
            } catch (error: RuntimeException) {
                AppLogger.w(TAG, "Recovery job unavailable", error)
            }
        }
    }
}
