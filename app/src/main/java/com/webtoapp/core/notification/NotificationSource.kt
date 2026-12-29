package com.webtoapp.core.notification

import android.content.Context
import android.util.Xml
import com.webtoapp.core.shell.ShellConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.security.MessageDigest

internal object NotificationSource {
    private const val STORE = "smart-source-v1"
    private const val DEFAULT_PATH = "/.well-known/webtoapp-notifications.json"
    private const val EVENTS_PATH = "/.well-known/webtoapp-push/events"

    private fun digest(value: String) = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun site(config: ShellConfig) = config.targetUrl.toHttpUrlOrNull()?.takeIf {
        config.appType == "WEB" && !config.webViewConfig.clearBrowsingDataOnLaunch && it.isHttps && it.username.isEmpty() && it.password.isEmpty()
    }

    private fun live(config: ShellConfig, raw: String): String? {
        val value = when {
            raw.startsWith("wss://") -> "https://" + raw.removePrefix("wss://")
            raw.startsWith("sse:https://") -> raw.removePrefix("sse:")
            else -> return null
        }
        return raw.removePrefix("sse:").takeIf { valid(config, value) }
    }

    fun stream(context: Context, config: ShellConfig): String? {
        val item = config.notificationConfig ?: return null
        if (!config.notificationEnabled || !item.background) return null
        if (item.wsUrl.isNotBlank()) return item.wsUrl.trim()
        if (item.pollUrl.isNotBlank()) return null
        return live(config, NoticeState.update(context) { it.optString("stream") })
    }

    fun automatic(context: Context, config: ShellConfig): String? {
        val origin = site(config) ?: return null
        val saved = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString("source", null)
        return saved?.takeIf { valid(config, it) } ?: origin.resolve(DEFAULT_PATH)?.toString()
    }

    private fun valid(config: ShellConfig, candidate: String): Boolean {
        val origin = site(config) ?: return false
        val url = candidate.removePrefix("page:").toHttpUrlOrNull() ?: return false
        if (candidate.startsWith("page:") && (origin.query != null || origin.encodedPath != url.encodedPath)) return false
        return candidate.length <= 2048 && url.isHttps && url.host == origin.host && url.port == origin.port &&
            url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null
    }

    fun ready(context: Context, source: String): Boolean {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        return prefs.getString("unavailable", null) != digest(source) ||
            System.currentTimeMillis() - prefs.getLong("checked", 0L) !in 0L..86_400_000L
    }

    fun unavailable(context: Context, source: String) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
            .putString("unavailable", digest(source)).putLong("checked", System.currentTimeMillis()).apply()
    }

    fun discover(context: Context, config: ShellConfig, candidate: String) {
        if (candidate.startsWith("push:")) {
            SmartPushReceiver.discover(context, config, candidate.removePrefix("push:"))
            return
        }
        val item = config.notificationConfig ?: return
        if (!config.notificationEnabled || !item.background || item.pollUrl.isNotBlank() ||
            item.wsUrl.isNotBlank() || NoticeState.paused(context)) return
        val url = live(config, candidate)
        if (url != null) {
            val builtIn = candidate == "sse:" + site(config)?.resolve(EVENTS_PATH)
            val removeDistributor = NoticeState.update(context) {
                it.put("stream", candidate)
                builtIn && it.remove("pushTarget") != null
            }
            if (removeDistributor) SmartPushReceiver.unregister(context)
            SmartNotifications.resumeStream(context, config)
            return
        }
        if (!valid(config, candidate)) return
        if (NoticeState.update(context) { it.has("stream") }) {
            if (candidate.endsWith(DEFAULT_PATH) || candidate.startsWith("page:")) return
            NoticeState.update(context) { it.remove("stream") }
            NotificationWebSocketService.stop(context)
        }
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val previous = prefs.getString("source", null)
        if (previous == candidate || candidate.endsWith(DEFAULT_PATH) ||
            candidate.startsWith("page:") && previous != null && !previous.startsWith("page:") && ready(context,previous)) return
        prefs.edit().putString("source", candidate).apply()
        NotificationJobService.schedule(context, config)
    }

    private fun parseXml(raw: String): JSONArray {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(raw.reader())
        val rows = JSONArray()
        var entry: JSONObject? = null
        var depth = 0
        var field = ""
        val text = StringBuilder()
        while (rows.length() < 64) {
            when (parser.next()) {
                XmlPullParser.END_DOCUMENT -> break
                XmlPullParser.START_TAG -> {
                    require(parser.depth < 64)
                    val name = parser.name.substringAfter(':').lowercase()
                    if (entry == null && name in setOf("item", "entry")) {
                        entry = JSONObject()
                        depth = parser.depth
                    } else if (entry != null && parser.depth == depth + 1) {
                        field = when (name) {
                            "guid", "id" -> "id"
                            "title" -> "title"
                            "link" -> "url"
                            else -> ""
                        }
                        text.clear()
                        if (field == "url" && parser.getAttributeValue(null, "rel") in listOf(null,"alternate")) {
                            parser.getAttributeValue(null, "href")?.let { text.append(it) }
                        }
                    }
                }
                XmlPullParser.TEXT -> if (field.isNotEmpty() && text.length < 4096) text.append(parser.text.take(4096))
                XmlPullParser.END_TAG -> if (entry != null) {
                    if (parser.depth == depth + 1) {
                        if (field.isNotEmpty() && text.isNotBlank()) entry.put(field, text.toString().trim())
                        field = ""
                    } else if (parser.depth == depth) {
                        rows.put(entry)
                        entry = null
                    }
                }
            }
        }
        require(entry == null)
        return rows
    }

    private fun articles(source: String, raw: String): JSONArray {
        val rows = JSONArray()
        val base = source.removePrefix("page:").toHttpUrlOrNull() ?: return rows
        val document = org.jsoup.Jsoup.parse(raw, base.toString())
        val seen = mutableSetOf<String>()
        val links = "h1 a[href], h2 a[href], h3 a[href], .entry-title a[href], a.u-url[href], a[rel=bookmark][href]"
        for (article in document.select("article, .h-entry, .hentry").take(128)) {
            val link = article.selectFirst(links) ?: continue
            val title = link.text().trim().take(200)
            val address = link.absUrl("href").toHttpUrlOrNull()?.newBuilder()?.fragment(null)?.build() ?: continue
            if (title.isBlank() || !address.isHttps || address.host != base.host || address.port != base.port ||
                address.username.isNotEmpty() || address.password.isNotEmpty() || address.query != null ||
                address == base || address.toString().length > 2048 || !seen.add(address.toString())) continue
            rows.put(JSONObject().put("title", title).put("url", address.toString()).put("id", address.toString()))
            if (rows.length() == 64) break
        }
        return rows
    }

    fun conditional(context: Context, source: String, builder: okhttp3.Request.Builder) {
        val cache = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        if (cache.getString("validatorSource", null) != digest(source)) return
        cache.getString("etag", null)?.let { builder.header("If-None-Match", it) }
        cache.getString("modified", null)?.let { builder.header("If-Modified-Since", it) }
    }

    fun receive(context: Context, source: String, raw: String, config: ShellConfig, headers: okhttp3.Headers) {
        val text = raw.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        val page = source.startsWith("page:")
        if (!page && text.startsWith("<") && !Regex("""<(rss|feed|rdf:RDF)(?:[\s>])""", RegexOption.IGNORE_CASE).containsMatchIn(text.take(4096))) {
            unavailable(context, source)
            return
        }
        val feed = if (!page && text.startsWith("{")) JSONObject(text) else null
        val rows = if (page) articles(source, text)
            else if (text.startsWith("<")) parseXml(text)
            else feed?.optJSONArray("notifications") ?: feed?.optJSONArray("items") ?: return unavailable(context, source)
        val origin = site(config)
        if (origin != null && source == origin.resolve(DEFAULT_PATH)?.toString() &&
            feed?.optString("protocol") == "webtoapp-push/1" && stream(context, config) == null) {
            val events = origin.resolve(EVENTS_PATH)?.toString() ?: return
            val cursor = feed.optString("cursor")
            val key = NoticeState.hash(events)
            if (cursor.matches(Regex("[A-Za-z0-9_.-]{1,128}"))) {
                NoticeState.update(context) {
                    if (it.optString("eventSource") != key && !it.optBoolean("paused")) {
                        it.put("eventSource", key).put("eventId", cursor)
                    }
                }
            }
            discover(context, config, "sse:$events")
        }
        val base = source.removePrefix("page:").toHttpUrlOrNull() ?: return
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val key = digest(source)
        val previous = prefs.getString("snapshot", null)?.takeIf { it.startsWith("$key:") }
        if (page && rows.length() < 2) return unavailable(context, source)
        var complete = true
        val seen = previous?.substringAfter(':')?.split(',')?.filter(String::isNotEmpty).orEmpty().toMutableSet()
        for (index in minOf(rows.length(), 64) - 1 downTo 0) {
            val row = rows.optJSONObject(index) ?: continue
            val title = row.optString("title").trim().take(200)
            val body = row.optString("body", row.optString("summary")).trim().take(2048)
            if (title.isBlank() && body.isBlank()) continue
            val url = NotificationClick.fromJson(row)?.let { base.resolve(it) }?.takeIf {
                it.isHttps && it.host == base.host && it.port == base.port && it.username.isEmpty() && it.password.isEmpty()
            }?.toString().orEmpty()
            val id = row.optString("id").ifBlank { url }.ifBlank { digest("$title\n$body") }
            val hash = digest(id)
            if (hash in seen) continue
            if (previous != null && index < 5) {
                if (!SmartNotifications.post(context, title.ifBlank { config.appName }, body, url, id, polling = true)) {
                    complete = false
                    continue
                }
            }
            seen.add(hash)
        }
        if (rows.length() == 0 && text.startsWith("<")) return
        fun validator(name: String) = headers[name]?.takeIf { complete && it.length in 1..512 && it.all { c -> c.code in 32..126 } }
        prefs.edit().remove("unavailable").remove("checked")
            .putString("validatorSource", key).putString("etag", validator("ETag")).putString("modified", validator("Last-Modified"))
            .putString("snapshot", "$key:" + seen.toList().takeLast(256).joinToString(",")).apply()
    }
}
