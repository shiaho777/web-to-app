package com.webtoapp.core.notification

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellConfig
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.Response
import org.json.JSONObject
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class NotificationJobService : JobService() {
    companion object {
        private const val ID = 0x574e01
        private const val INITIAL = 0x574e02
        private const val RECOVERY = 0x574e03
        private const val TAG = "NotificationJob"
        private val client by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .callTimeout(25, TimeUnit.SECONDS).build()
        }

        private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)

        fun cancel(context: Context) {
            scheduler(context)?.cancel(ID)
            scheduler(context)?.cancel(INITIAL)
            scheduler(context)?.cancel(RECOVERY)
            NotificationNetworkReceiver.remove(context)
        }

        fun streamStarted(context: Context) {
            val manager = scheduler(context) ?: return
            manager.cancel(RECOVERY)
            manager.cancel(INITIAL)
        }

        fun recover(context: Context, live: Boolean) {
            val manager = scheduler(context) ?: return
            if (manager.allPendingJobs.any { it.id == RECOVERY }) return
            val builder = JobInfo.Builder(RECOVERY, ComponentName(context, NotificationJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            if (live && android.os.Build.VERSION.SDK_INT >= 31) {
                if (manager.schedule(builder.setExpedited(true).build()) == JobScheduler.RESULT_SUCCESS) return
                builder.setExpedited(false)
            }
            if (manager.schedule(builder.build()) != JobScheduler.RESULT_SUCCESS) {
                AppLogger.w(TAG, "System deferred notification recovery")
            }
        }

        fun schedule(context: Context, config: ShellConfig) {
            val manager = scheduler(context) ?: return
            val item = config.notificationConfig
            if (!config.notificationEnabled || item == null || !item.background ||
                (item.pollUrl.isBlank() && item.wsUrl.isBlank() && NotificationSource.automatic(context, config) == null)) {
                cancel(context)
                return
            }
            NotificationNetworkReceiver.register(context, config)
            val interval = TimeUnit.MINUTES.toMillis(item.pollIntervalMinutes.coerceIn(15,1440).toLong())
            val component = ComponentName(context, NotificationJobService::class.java)
            val jobs = manager.allPendingJobs
            val pending = jobs.firstOrNull { it.id == ID }
            if (item.pollUrl.isBlank() && item.wsUrl.isBlank() && jobs.none { it.id == INITIAL }) {
                val first = JobInfo.Builder(INITIAL, component).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(20000L).build()
                if (manager.schedule(first) != JobScheduler.RESULT_SUCCESS) AppLogger.w(TAG, "Initial feed check deferred")
            }
            if (pending?.service == component && pending.intervalMillis == interval && pending.isPersisted) return
            val job = JobInfo.Builder(ID, component).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(interval).setPersisted(true).build()
            if (manager.schedule(job) != JobScheduler.RESULT_SUCCESS) AppLogger.w(TAG, "System declined notification job")
        }
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var active: JobParameters? = null
    private var call: Call? = null

    private var socket: WebSocket? = null
    private val deadline = Runnable { finishSocket(false) }

    private fun finishSocket(retry: Boolean) {
        val task = active ?: return
        main.removeCallbacks(deadline)
        active = null
        socket?.cancel()
        socket = null
        jobFinished(task, retry)
    }

    private fun listen(params: JobParameters, config: ShellConfig, url: String): Boolean {
        val item = config.notificationConfig ?: return false
        val id = NotificationWebSocketService.getOrCreateDeviceId(this)
        return try {
            val request = Request.Builder().url(url)
            val explicit = item.wsUrl.isNotBlank()
            val headers = if (explicit) SmartNotifications.headers(item.wsHeaders) else emptyMap()
            headers.forEach { (key, value) -> request.header(key, value) }
            if (explicit && item.authToken.isNotBlank() && headers.keys.none { it.equals("Authorization", true) }) {
                request.header("Authorization", "Bearer " + item.authToken)
            }
            if (explicit) request.header("X-Device-Id", id)
            if (url.startsWith("https://", true)) {
                val reader = NotificationEvents(this, url)
                val stream = client.newCall(reader.prepare(request))
                active = params
                call = stream
                Thread({
                    try {
                        stream.execute().use { response ->
                            reader.read(response, {}, { active === params && !NoticeState.listening(this) }) { text ->
                                active === params && SmartNotifications.receive(this, text, config.appName, item.clickUrl, false)
                            }
                        }
                    } catch (error: Exception) {
                        if (!stream.isCanceled()) AppLogger.w(TAG, "Event catch-up ended")
                    } finally {
                        main.post {
                            if (active === params) {
                                call = null
                                finishSocket(false)
                            }
                        }
                    }
                }, "notification-event-job").start()
                return true
            }
            val hello = JSONObject().put("type", "hello").put("deviceId", id).put("platform", "android")
                .put("appName", config.appName).put("ts", System.currentTimeMillis())
            if (item.authToken.isNotBlank()) hello.put("token", item.authToken)
            if (explicit) SmartNotifications.resumeHello(this, url, hello)
            active = params
            socket = client.newWebSocket(request.build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (explicit) webSocket.send(hello.toString())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (active !== params || NoticeState.listening(this@NotificationJobService) ||
                        !SmartNotifications.receive(this@NotificationJobService, text, config.appName,
                            item.clickUrl, false, url.takeIf { explicit })) webSocket.cancel()
                }

                override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                    if (bytes.size <= 1048576) onMessage(webSocket, bytes.utf8())
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    main.post { if (active === params) finishSocket(response == null) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    main.post { if (active === params) finishSocket(false) }
                }
            })
            main.postDelayed(deadline, 25000)
            true
        } catch (error: Exception) {
            active = null
            AppLogger.w(TAG, "Invalid notification stream")
            false
        }
    }

    override fun onStartJob(params: JobParameters): Boolean {
        if (active != null) return false
        val config = WebToAppApplication.shellMode.getConfig() ?: return false
        val item = config.notificationConfig ?: return false
        if (!config.notificationEnabled || !item.background || !PushNotificationHelper.canPostNotifications(this)) return false
        if (NoticeState.paused(this) || NotificationPollingService.isServiceRunning() || NoticeState.listening(this)) return false
        val stream = NotificationSource.stream(this, config)
        if (stream != null && (item.pollUrl.isBlank() || params.jobId == RECOVERY)) return listen(params, config, stream)
        val automatic = item.pollUrl.isBlank()
        val source = if (automatic) NotificationSource.automatic(this, config) ?: return false else item.pollUrl.trim()
        if (automatic && !NotificationSource.ready(this, source)) return false
        val pending = try {
            val page = automatic && source.startsWith("page:")
            val request = Request.Builder().url(if (page) source.removePrefix("page:") else source)
                .header("Accept", if (page) "text/html" else "application/json, application/feed+json, application/atom+xml, application/rss+xml")
            if (automatic) NotificationSource.conditional(this, source, request)
            else {
                SmartNotifications.headers(item.pollHeaders).forEach { (name, value) -> request.header(name, value) }
                if (item.pollMethod.equals("POST", true)) request.post("".toRequestBody())
            }
            client.newCall(request.build())
        } catch (error: Exception) {
            AppLogger.w(TAG, "Invalid notification source")
            return false
        }
        active = params
        call = pending
        Thread({
            var retry = false
            try {
                pending.execute().use { response ->
                    retry = response.code >= 500
                    if (automatic && response.code in setOf(401,403,404,410)) NotificationSource.unavailable(this,source)
                    if (response.isSuccessful && !pending.isCanceled()) {
                        val bytes = response.peekBody(1048577L).bytes()
                        if (bytes.size <= 1048576 && !pending.isCanceled()) {
                            val raw = String(bytes, Charsets.UTF_8)
                            if (automatic) NotificationSource.receive(this, source, raw, config, response.headers)
                            else SmartNotifications.receive(this, raw, config.appName, item.clickUrl, true)
                        }
                    }
                }
            } catch (error: Exception) {
                retry = error is java.io.IOException
                if (!pending.isCanceled()) AppLogger.w(TAG, "Notification source unavailable")
            } finally {
                main.post {
                    if (active === params) {
                        call = null
                        active = null
                        jobFinished(params, retry)
                    }
                }
            }
        }, "smart-notification-job").start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        if (params.jobId != active?.jobId) return false
        active = null
        main.removeCallbacks(deadline)
        socket?.cancel()
        socket = null
        call?.cancel()
        call = null
        return params.jobId == RECOVERY && !NoticeState.paused(this) && !NoticeState.listening(this)
    }
}
