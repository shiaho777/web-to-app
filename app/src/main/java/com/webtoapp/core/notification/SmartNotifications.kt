package com.webtoapp.core.notification

import android.content.Context
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.NotificationShellConfig
import com.webtoapp.core.shell.ShellConfig
import org.json.JSONArray
import org.json.JSONObject

internal object SmartNotifications {

    fun settings(): NotificationShellConfig? {
        val mode = WebToAppApplication.shellMode
        return if (mode.isShellMode()) mode.getConfig()?.takeIf { it.notificationEnabled }?.notificationConfig else null
    }

    fun pause(context: Context) {
        NoticeState.update(context) { it.put("paused", true) }
        SmartPushReceiver.unregister(context)
        NotificationJobService.cancel(context)
    }

    fun start(context: Context, config: ShellConfig) {
        if (NoticeState.paused(context)) {
            if (context !is android.app.Activity) return
            NoticeState.update(context) { it.remove("paused") }
        }
        try {
            SmartPushReceiver.resume(context, config)
            NotificationJobService.schedule(context, config)
        } catch (error: RuntimeException) {
            AppLogger.w("SmartNotifications", "Notification scheduling failed", error)
        }
        val item = config.notificationConfig?.takeIf { config.notificationEnabled && it.background }
        val realtime = NotificationSource.stream(context, config) != null
        val polling = !realtime && item != null && item.pollUrl.isNotBlank() && item.type in setOf("smart","polling")
        if (!realtime) NotificationWebSocketService.stop(context)
        if (!polling) NotificationPollingService.stop(context)
        if (item == null) return
        if (realtime) resumeStream(context, config)
        if (polling) NotificationPollingService.start(context,config.appName,item.pollUrl,
            item.pollIntervalMinutes,item.pollMethod,item.pollHeaders,item.clickUrl)
    }

    fun resumeStream(context: Context, config: ShellConfig) {
        val item = config.notificationConfig ?: return
        if (context is android.app.Activity && item.background) NotificationNetworkReceiver.register(context, config)
        val url = NotificationSource.stream(context, config) ?: return
        if (NoticeState.paused(context) || !PushNotificationHelper.canPostNotifications(context)) return
        if (NoticeState.listening(context) && NoticeState.update(context) { it.optString("listening") == NoticeState.hash(url) }) return
        val explicit = item.wsUrl.isNotBlank()
        NotificationWebSocketService.start(context, config.appName, url,
            if (explicit) item.wsHeaders else "", if (explicit) item.registerUrl else "",
            if (explicit) item.registerHeaders else "", if (explicit) item.authToken else "", item.clickUrl)
    }

    fun headers(raw: String): Map<String,String> {
        if (raw.isBlank()) return emptyMap()
        if (raw.trimStart().startsWith("{")) {
            val data = JSONObject(raw)
            return data.keys().asSequence().associateWith { data.getString(it) }
        }
        return raw.lineSequence().filter(String::isNotBlank).associate {
            require(':' in it)
            it.substringBefore(':').trim() to it.substringAfter(':').trim()
        }
    }

    fun resumeHello(context: Context, url: String, hello: JSONObject) {
        val source = NoticeState.hash(url.trim())
        val id = NoticeState.update(context) {
            if (it.optString("socketSource") == source) it.optString("socketCursor") else ""
        }
        if (id.isNotBlank()) hello.put("lastMessageId", id)
    }

    fun receive(context: Context, raw: String, app: String, click: String, polling: Boolean, stream: String? = null): Boolean {
        val text = raw.trim()
        if (text.isEmpty() || text == "null" || text.length > 1048576) return true
        try {
            val rows = when (text.first()) {
                '[' -> JSONArray(text)
                '{' -> JSONObject(text).let { it.optJSONArray("notifications") ?: JSONArray().put(it) }
                else -> if (polling || text.lowercase() in setOf("ping","pong","ack","hello")) return true
                    else JSONArray().put(JSONObject().put("body",text))
            }
            for (i in 0 until minOf(rows.length(),32)) {
                val row = rows.optJSONObject(i) ?: continue
                if (row.optString("type").lowercase() in setOf("ping","pong","hello","ack")) continue
                val notice = row.optJSONObject("notification") ?: row
                val data = row.optJSONObject("data")
                fun field(vararg names: String) = names.firstNotNullOfOrNull { key ->
                    listOfNotNull(notice,row,data).firstNotNullOfOrNull { source ->
                        source.opt(key)?.takeIf { it is String || it is Number }?.toString()?.trim()?.takeIf(String::isNotEmpty)
                    }
                }.orEmpty()
                val title = field("title","subject")
                val body = field("body","message","content")
                if (title.isEmpty() && body.isEmpty()) continue
                val id = field("messageId","message_id","id")
                if (!post(context,title.ifBlank { app },body,NotificationClick.fromJson(notice) ?: NotificationClick.fromJson(row) ?: click,
                    id = id, tag = field("tag"), polling = polling)) return false
                if (stream != null && id.length in 1..256) {
                    NoticeState.update(context) {
                        it.put("socketSource", NoticeState.hash(stream.trim())).put("socketCursor", id)
                    }
                }
            }
        } catch (error: org.json.JSONException) {
            AppLogger.w("SmartNotifications","Invalid message")
        }
        return true
    }

    @Synchronized
    fun post(context: Context, title: String, body: String, click: String = "", id: String = "", tag: String = "",
             polling: Boolean = false, unread: Boolean = false): Boolean {
        if (!PushNotificationHelper.canPostNotifications(context)) return false
        return NoticeState.update(context) { state ->
            publish(context, title, body, click, id, tag, polling, unread, state)
        }
    }

    private fun publish(context: Context, title: String, body: String, click: String, id: String, tag: String,
                        polling: Boolean, unread: Boolean, state: JSONObject): Boolean {
        val options = settings() ?: NotificationShellConfig()
        val now = System.currentTimeMillis()
        if (unread && (!options.detectUnread || now - state.optLong("detail") in 0L..5000L)) return true
        val subject = title.trim().take(200).ifBlank { context.applicationInfo.loadLabel(context.packageManager).toString() }
        val message = body.trim().take(2048)
        val destination = if (options.openLinks) click.ifBlank { options.clickUrl }.trim().take(4096) else ""
        val fingerprint = "$subject\u0000$message"
        val stable = if (id.isBlank()) fingerprint + "\u0000" + destination else "id:" + id.take(256)
        val digest = NoticeState.hash(stable)
        val text = NoticeState.hash(fingerprint)
        val durable = polling || id.isNotBlank()
        val seen = state.optString("seen").split(',').filter(String::isNotEmpty)
        val recent = state.optJSONObject("recent") ?: JSONObject()
        if (digest in seen || now - recent.optLong(digest) in 0L..30000L ||
            id.isBlank() && now - recent.optLong(text) in 0L..4000L) return true
        val channel = "smart_" + listOf(options.sound,options.vibration,options.badge).joinToString("") { if (it) "1" else "0" }
        com.webtoapp.util.SafeNotificationChannels.ensure(context = context, id = channel,
            name = Strings.notificationConfigTitle, importance = android.app.NotificationManager.IMPORTANCE_DEFAULT,
            description = Strings.smartListening) {
            enableVibration(options.vibration)
            setShowBadge(options.badge)
            if (!options.sound) setSound(null,null)
        }
        val posted = PushNotificationHelper.show(context,channel,subject,message,destination,
            notificationId = ("smart/" + tag.ifBlank { digest }).hashCode(), preferences = options)
        if (!posted) return false
        if (!unread) state.put("detail", now)
        recent.put(digest, now).put(text, now)
        val keys = recent.keys().asSequence().toList()
        keys.filter { now - recent.optLong(it) !in 0L..30000L }.forEach { recent.remove(it) }
        while (recent.length() > 128) recent.remove(recent.keys().next())
        state.put("recent", recent)
        if (durable) state.put("seen", (seen.takeLast(255) + digest).joinToString(","))
        return true
    }
}
