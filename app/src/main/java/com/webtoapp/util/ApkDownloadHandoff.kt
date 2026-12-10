package com.webtoapp.util

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.webtoapp.core.logging.AppLogger
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal class ApkDownloadHandoff private constructor(activity: Activity?) {
    private val owner = WeakReference(activity)

    internal fun openIfVisible(intent: Intent) {
        val activity = owner.get() ?: return
        if (activity.isFinishing || activity.isDestroyed || !activity.hasWindowFocus()) return
        if ((activity as? LifecycleOwner)?.lifecycle?.currentState != Lifecycle.State.RESUMED) return
        if (activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return
        try {
            activity.startActivity(Intent(intent).setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: ActivityNotFoundException) {
            AppLogger.w("ApkDownloadHandoff", "No APK installer available", e)
        } catch (e: SecurityException) {
            AppLogger.w("ApkDownloadHandoff", "Installer launch denied", e)
        }
    }

    companion object {
        private val lastInteraction = WeakHashMap<Activity, Long>()
        private const val USER_INTERACTION_WINDOW_MS = 10_000L

        @Synchronized
        internal fun onUserInteraction(activity: Activity) {
            lastInteraction[activity] = SystemClock.elapsedRealtime()
        }

        @Synchronized
        internal fun capture(context: Context, enabled: Boolean): ApkDownloadHandoff? {
            if (!enabled) return null
            var current = context
            while (current is ContextWrapper && current !is Activity) current = current.baseContext ?: break
            val activity = current as? Activity
            val tapped = activity?.let { lastInteraction.remove(it) }?.let {
                SystemClock.elapsedRealtime() - it <= USER_INTERACTION_WINDOW_MS
            } == true
            return ApkDownloadHandoff(activity.takeIf { tapped })
        }
    }
}
