package com.webtoapp.core.download

import com.webtoapp.ui.design.WtaNativeDialog
import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.webtoapp.BuildConfig
import com.webtoapp.core.i18n.Strings
import java.io.IOException
import java.lang.ref.WeakReference
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object RuntimeDownloadConsent : Application.ActivityLifecycleCallbacks {
    private val queue = Mutex()
    private var foreground = WeakReference<Activity>(null)
    private var active: AlertDialog? = null

    override fun onActivityResumed(activity: Activity) {
        foreground = WeakReference(activity)
    }

    override fun onActivityPaused(activity: Activity) {
        if (foreground.get() === activity) foreground.clear()
    }

    override fun onActivityStopped(activity: Activity) {
        if (active?.ownerActivity === activity) active?.dismiss()
    }

    override fun onActivityDestroyed(activity: Activity) = onActivityStopped(activity)
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    private class Request(val progress: (Boolean) -> Unit) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Request>
        var declined = false
    }

    suspend fun runDownload(
        onDeclined: () -> Unit,
        onProgress: (Boolean) -> Unit = {},
        download: suspend () -> Boolean
    ): Boolean {
        try {
            if (!BuildConfig.FDROID) {
                onProgress(true)
                return download()
            }
            val request = Request(onProgress)
            val result = withContext(request) { download() }
            if (request.declined) onDeclined()
            return result && !request.declined
        } finally {
            onProgress(false)
        }
    }

    suspend fun requireDownload(component: String) {
        if (!allowed(component)) throw IOException(Strings.downloadCanceled)
    }

    suspend fun allowed(component: String, required: Boolean = BuildConfig.FDROID): Boolean {
        if (!required) return true
        val request = coroutineContext[Request]
        if (request?.declined == true) return false
        return withContext(Dispatchers.Main.immediate) {
            request?.progress?.invoke(false)
            val granted = queue.withLock {
                val activity = foreground.get() ?: return@withLock false
                if (activity.isFinishing || activity.isDestroyed) return@withLock false
                suspendCancellableCoroutine { pending ->
                    var accepted = false
                    val dialog = WtaNativeDialog(activity)
                        .setTitle(Strings.download)
                        .setMessage(Strings.fdroidDownloadPrompt.format(component))
                        .setPositiveButton(Strings.download) { _, _ -> accepted = true }
                        .setNegativeButton(Strings.cancel, null)
                        .create()
                    dialog.setOwnerActivity(activity)
                    dialog.setOnDismissListener {
                        if (active === dialog) active = null
                        if (pending.isActive) pending.resume(accepted)
                    }
                    active = dialog
                    pending.invokeOnCancellation { Handler(Looper.getMainLooper()).post { dialog.dismiss() } }
                    try {
                        dialog.show()
                    } catch (error: android.view.WindowManager.BadTokenException) {
                        active = null
                        if (pending.isActive) pending.resume(false)
                    }
                }
            }
            if (granted) request?.progress?.invoke(true)
            else request?.declined = true
            granted
        }
    }
}
