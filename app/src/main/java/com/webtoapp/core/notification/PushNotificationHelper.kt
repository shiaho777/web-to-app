package com.webtoapp.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import java.util.concurrent.atomic.AtomicInteger

object PushNotificationHelper {
    private const val TAG = "PushNotificationHelper"

    private val nextId = AtomicInteger((System.currentTimeMillis() and 0x7fffffff).toInt())

    fun ensureChannel(
        context: Context,
        channelId: String,
        channelName: String,
        channelDescription: String
    ) {
        com.webtoapp.util.SafeNotificationChannels.ensure(
            context = context,
            id = channelId,
            name = channelName,
            importance = android.app.NotificationManager.IMPORTANCE_DEFAULT,
            description = channelDescription
        ) { setShowBadge(true) }
    }

    fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun show(
        context: Context,
        channelId: String,
        title: String,
        body: String,
        clickUrl: String = "",
        notificationId: Int = nextId.getAndIncrement(),
        preferences: com.webtoapp.core.shell.NotificationShellConfig? = null
    ): Boolean {
        try {
            if (!canPostNotifications(context)) return false
            val pendingIntent = NotificationClick.pendingIntent(context, clickUrl)
            val iconResId = context.applicationInfo.icon.takeIf { it != 0 }
                ?: android.R.drawable.ic_menu_info_details
            val resolvedTitle = title.ifBlank {
                context.applicationInfo.loadLabel(context.packageManager)?.toString()
                    ?: Strings.genericNotificationLabel
            }
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(iconResId)
                .setContentTitle(resolvedTitle)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .apply {
                    if (preferences != null && Build.VERSION.SDK_INT < 26) {
                        val sound = if (preferences.sound) android.app.Notification.DEFAULT_SOUND else 0
                        val vibration = if (preferences.vibration) android.app.Notification.DEFAULT_VIBRATE else 0
                        setDefaults(sound or vibration)
                    }
                    if (pendingIntent != null) setContentIntent(pendingIntent)
                }
                .build()
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            return true
        } catch (e: SecurityException) {
            AppLogger.e(TAG, "Notification permission unavailable", e)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to show notification", e)
        }
        return false
    }
}
