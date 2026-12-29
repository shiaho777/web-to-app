package com.webtoapp.core.notification

import android.content.Context
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

internal class NotificationEvents(private val context: Context, private val url: String) {
    private val key = NoticeState.hash(url)

    fun prepare(request: Request.Builder): Request {
        request.header("Accept", "text/event-stream").header("Cache-Control", "no-cache")
        val lastId = NoticeState.update(context) {
            if (it.optString("eventSource") == key) it.optString("eventId") else ""
        }
        if (lastId.isNotBlank() && lastId.all { it.code in 32..126 }) request.header("Last-Event-ID", lastId)
        return request.build()
    }

    fun read(response: Response, opened: () -> Unit, current: () -> Boolean, deliver: (String) -> Boolean) {
        require(response.isSuccessful && response.header("Content-Type").orEmpty()
            .substringBefore(';').trim().equals("text/event-stream", true))
        opened()
        val stream = requireNotNull(response.body).source()
        val data = StringBuilder()
        var id: String? = null
        var event = ""
        var first = true
        while (!stream.exhausted()) {
            val raw = stream.readUtf8LineStrict(65536L)
            val line = if (first) raw.removePrefix("\uFEFF") else raw
            first = false
            if (line.isEmpty()) {
                if (!current()) return
                if (data.isNotEmpty() && event !in setOf("ping","heartbeat","keepalive")) {
                    val body = data.toString().removeSuffix("\n")
                    val message = if (!id.isNullOrEmpty() && !body.trimStart().startsWith("[")) {
                        val item = if (body.trimStart().startsWith("{")) JSONObject(body) else JSONObject().put("body", body)
                        if (!item.has("id")) item.put("id", id)
                        item.toString()
                    } else body
                    if (!deliver(message)) return
                }
                if (!current()) return
                id?.let { cursor ->
                    NoticeState.update(context) { it.put("eventSource", key).put("eventId", cursor) }
                }
                data.clear()
                id = null
                event = ""
                continue
            }
            if (line.startsWith(':')) continue
            val value = line.substringAfter(':', "").removePrefix(" ")
            when (line.substringBefore(':')) {
                "id" -> if (value.length <= 512 && value.all { it.code in 32..126 }) id = value
                "event" -> event = value.lowercase()
                "data" -> {
                    require(data.length + value.length < 1048576)
                    data.append(value).append('\n')
                }
            }
        }
    }
}
