package com.webtoapp.core.apkbuilder

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.NotificationExportConfig
import com.webtoapp.data.model.smart
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

internal class SmartNotificationExport(options: ApkExportConfig?) {
    companion object {
        const val TYPE = "smart"
    }

    val config: NotificationExportConfig? = options?.takeIf { it.notificationEnabled }?.notificationConfig?.smart()?.let {
        val socket = it.background && it.wsUrl.isNotBlank()
        val poll = it.background && it.pollUrl.isNotBlank()
        val register = socket && it.registerUrl.isNotBlank()
        it.copy(
            wsUrl = if (socket) it.wsUrl.trim() else "",
            wsHeaders = if (socket) it.wsHeaders else "",
            authToken = if (socket) it.authToken.trim() else "",
            registerUrl = if (register) it.registerUrl.trim() else "",
            registerHeaders = if (register) it.registerHeaders else "",
            pollUrl = if (poll) it.pollUrl.trim() else "",
            pollHeaders = if (poll) it.pollHeaders else "",
            pollIntervalMinutes = it.pollIntervalMinutes.coerceIn(5, 1440),
            pollMethod = if (it.pollMethod.equals("POST", true)) "POST" else "GET",
            clickUrl = if (it.openLinks) it.clickUrl.trim() else ""
        )
    }
    val webApi = config != null
    private val socket = !config?.wsUrl.isNullOrBlank()
    private val poll = !config?.pollUrl.isNullOrBlank()
    val native = socket || poll

    fun endpoints(): List<String> = buildList {
        val item = config ?: return@buildList
        if (socket) {
            add(item.wsUrl.trim().replaceFirst(Regex("^ws(?=s?://)", RegexOption.IGNORE_CASE), "http"))
            if (item.registerUrl.isNotBlank()) add(item.registerUrl.trim())
        }
        if (poll) add(item.pollUrl.trim())
    }

    fun behavior(): JSONObject? = config?.let {
        JSONObject().put("detectUnread",it.detectUnread).put("background",it.background)
            .put("badge",it.badge).put("sound",it.sound).put("openLinks",it.openLinks)
            .put("click", it.clickUrl)
            .put("unreadLabel",Strings.smartUnreadLabel)
    }

    private fun address(raw: String, ws: Boolean = false): String {
        val events = ws && raw.trim().startsWith("https://", true)
        if (ws) require(events || Regex("^wss?://", RegexOption.IGNORE_CASE).containsMatchIn(raw.trim()))
        else require(Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(raw.trim()))
        val normalized = if (ws) raw.trim().replaceFirst(Regex("^ws(?=s?://)", RegexOption.IGNORE_CASE), "http") else raw.trim()
        val url = requireNotNull(normalized.toHttpUrlOrNull())
        require(url.username.isEmpty() && url.password.isEmpty() && url.fragment == null)
        return if (ws && !events) url.toString().replaceFirst("http", "ws") else url.toString()
    }

    private fun headers(input: String): JSONObject {
        val result = JSONObject()
        fun add(key: String, value: String) {
            val name = key.trim().lowercase()
            require(name.matches(Regex("[a-z0-9_-]+")) && !name.startsWith("sec-websocket-") &&
                name !in setOf("host", "connection", "upgrade", "content-length", "transfer-encoding", "proxy-authorization"))
            require(value.all { it.code in 32..126 })
            result.put(name, value.trim())
        }
        if (input.trimStart().startsWith('{')) {
            val map = JSONObject(input)
            for (key in map.keys()) add(key, map.getString(key))
        } else for (line in input.lineSequence().filter { it.isNotBlank() }) {
            require(':' in line)
            add(line.substringBefore(':'), line.substringAfter(':').trim())
        }
        return result
    }

    fun problem(): String? {
        if (config == null) return null
        if (!native) return null
        var field = Strings.notificationPollUrl
        return try {
            if (poll) {
                address(config.pollUrl)
                headers(config.pollHeaders)
            }
            if (socket) {
                field = Strings.notificationWsUrl
                address(config.wsUrl, true)
                headers(config.wsHeaders)
                require(config.authToken.trim().all { it.code in 32..126 })
                if (config.registerUrl.isNotBlank()) {
                    field = Strings.notificationRegisterUrl
                    address(config.registerUrl)
                    headers(config.registerHeaders)
                }
            }
            null
        } catch (e: IllegalArgumentException) {
            field
        } catch (e: org.json.JSONException) {
            field
        }
    }

    fun payload(): JSONObject? {
        val item = config?.takeIf { native } ?: return null
        val result = JSONObject()
            .put("socket", socket)
            .put("url", address(if (socket) item.wsUrl else item.pollUrl, socket))
            .put("headers", headers(if (socket) item.wsHeaders else item.pollHeaders))
            .put("click", item.clickUrl)
            .put("minutes", item.pollIntervalMinutes)
            .put("post", item.pollMethod.equals("POST", true))
        if (socket && poll) {
            result.put("fallback",address(item.pollUrl)).put("fallbackHeaders",headers(item.pollHeaders))
        }
        if (socket) {
            val token = item.authToken.trim()
            require(token.all { it.code in 32..126 })
            result.put("token", token)
            if (item.registerUrl.isNotBlank()) {
                result.put("register", address(item.registerUrl))
                result.put("registration", headers(item.registerHeaders))
            }
        }
        return result
    }
}
