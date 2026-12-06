package com.webtoapp.core.host

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal enum class HostPermission {
    NOTIFICATIONS,
    LEGACY_STORAGE;

    fun runtimePermissions(sdk: Int = Build.VERSION.SDK_INT): List<String> = when (this) {
        NOTIFICATIONS -> if (sdk >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyList()
        }

        LEGACY_STORAGE -> when {
            sdk <= Build.VERSION_CODES.P -> listOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            sdk < Build.VERSION_CODES.TIRAMISU -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            else -> emptyList()
        }
    }

    fun missingRuntimePermissions(context: Context): List<String> = runtimePermissions().filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }

    fun isGranted(context: Context): Boolean = when (this) {
        NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        LEGACY_STORAGE -> missingRuntimePermissions(context).isEmpty()
    }

    fun settingsIntent(packageName: String, sdk: Int = Build.VERSION.SDK_INT): Intent =
        if (this == NOTIFICATIONS && sdk >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            appDetailsIntent(packageName)
        }

    fun openSettings(context: Context): Boolean {
        val intent = settingsIntent(context.packageName)
        return launchSettings(context, intent) ||
            (intent.action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS &&
                launchSettings(context, appDetailsIntent(context.packageName)))
    }

    private fun launchSettings(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    companion object {
        fun manageable(sdk: Int = Build.VERSION.SDK_INT): List<HostPermission> = entries.filter {
            it == NOTIFICATIONS || it.runtimePermissions(sdk).isNotEmpty()
        }

        private fun appDetailsIntent(packageName: String): Intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    }
}
