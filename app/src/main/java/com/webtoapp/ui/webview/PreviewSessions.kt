package com.webtoapp.ui.webview

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Parcel
import android.os.Looper
import android.os.Process
import android.os.ResultReceiver
import androidx.lifecycle.lifecycleScope
import com.webtoapp.core.agent.tool.builtin.PreviewScript
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object PreviewSessions {
    const val EXTRA_SESSION_KEY = "wta_preview_session"
    private const val EXTRA_REQUEST = "wta_preview_request"
    private const val READY = 1
    private const val COMPLETE = 2
    private const val ERROR = 3

    fun sessionKey(intent: Intent): String? = intent.getStringExtra(EXTRA_SESSION_KEY) ?: intent.dataString

    fun documentUriForApp(appId: Long): Uri = Uri.parse("webtoapp://preview/app/$appId")

    fun documentUriForUrl(url: String): Uri =
        Uri.parse("webtoapp://preview/url").buildUpon().appendQueryParameter("u", url).build()

    @Suppress("DEPRECATION")
    private fun Bundle.receiver(key: String): ResultReceiver? = getParcelable(key)

    private fun ResultReceiver.parcelableReceiver(): ResultReceiver {
        val parcel = Parcel.obtain()
        return try {
            writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            ResultReceiver.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    suspend fun inspect(context: Context, intent: Intent, script: String, waitMs: Int): Bundle {
        val tasks = context.getSystemService(ActivityManager::class.java)
        val visible = tasks.runningAppProcesses.orEmpty().any {
            it.uid == Process.myUid() && it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        }
        check(visible || tasks.appTasks.any { it.taskInfo.baseIntent.data == intent.data }) {
            "WebToApp is in the background. Bring it to the front, then call preview again."
        }
        val result = CompletableDeferred<Bundle>()
        val callback = object : ResultReceiver(Handler(Looper.getMainLooper())) {
            private var sent = false

            override fun onReceiveResult(code: Int, data: Bundle?) {
                if (!result.isActive || data == null) return
                when (code) {
                    READY -> if (!sent) {
                        sent = true
                        data.receiver(EXTRA_REQUEST)?.send(READY, Bundle().apply {
                            putString("script", script)
                            putInt("waitMs", waitMs)
                        })
                    }
                    COMPLETE -> result.complete(data)
                    ERROR -> result.completeExceptionally(IllegalStateException(data.getString("message")))
                }
            }
        }
        try {
            withContext(Dispatchers.Main) {
                context.startActivity(Intent(intent).putExtra(EXTRA_REQUEST, callback.parcelableReceiver()))
            }
            return withTimeoutOrNull(30_000) { result.await() }
                ?: error("The preview did not respond within 30 seconds.")
        } finally {
            result.cancel()
        }
    }

    fun onActivityReady(activity: WebViewDocumentActivity) {
        val intent = activity.intent
        val caller = intent.extras?.receiver(EXTRA_REQUEST) ?: return
        intent.removeExtra(EXTRA_REQUEST)
        activity.lifecycleScope.launch {
            val surface = withTimeoutOrNull(8_000) {
                while (activity.browserSurface == null) delay(50)
                activity.browserSurface
            }
            if (surface == null || activity.intent !== intent) {
                caller.send(ERROR, Bundle().apply { putString("message", "The preview page did not attach.") })
                return@launch
            }
            val request = CompletableDeferred<Bundle>()
            val channel = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(code: Int, data: Bundle?) {
                    if (code == READY && data != null) request.complete(data)
                }
            }
            caller.send(READY, Bundle().apply { putParcelable(EXTRA_REQUEST, channel.parcelableReceiver()) })
            val args = withTimeoutOrNull(5_000) { request.await() } ?: return@launch
            if (activity.intent !== intent || activity.isFinishing) return@launch
            val script = args.getString("script").orEmpty()
            val result = Bundle()
            if (script.isNotBlank()) {
                val raw = activity.evalForAgent(PreviewScript.wrap(script))
                result.putString("script", PreviewScript.truncate(PreviewScript.unwrap(raw).ifBlank { "(no result)" }))
            }
            delay(args.getInt("waitMs").coerceIn(0, PreviewScript.MAX_WAIT_MS).toLong())
            if (activity.intent !== intent || activity.isFinishing) return@launch
            val snapshot = PreviewScript.unwrap(activity.evalForAgent(PreviewScript.snapshot()))
            result.putString("snapshot", PreviewScript.truncate(snapshot.ifBlank { "(snapshot unavailable)" }))
            result.putString("url", surface.getCurrentUrl())
            result.putString("title", surface.getTitle())
            caller.send(COMPLETE, result)
        }
    }
}
