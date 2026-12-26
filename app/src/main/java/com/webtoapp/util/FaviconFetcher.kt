package com.webtoapp.util

import android.content.Context
import android.graphics.Bitmap
import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException
import com.webtoapp.core.host.icons.IconImage
import com.webtoapp.core.host.icons.IconSource
import org.jsoup.Jsoup
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.core.webview.LocalNetworkPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

object FaviconFetcher {
    private const val HTML_LIMIT = 512L * 1024
    private const val MANIFEST_LIMIT = 256L * 1024

    private val client by lazy {
        NetworkModule.customClient {
            callTimeout(5, TimeUnit.SECONDS)
            followRedirects(false)
            retryOnConnectionFailure(false)
        }
    }

    internal data class Choice(val bitmap: Bitmap, val score: Int, val name: String)

    internal fun website(url: String): IconSource.Website? {
        val value = url.trim()
        if (value.isBlank() || value.any { it.isWhitespace() }) return null
        val page = WebsiteIcons.pageUrl(if ("://" in value) value else "https://$value") ?: return null
        if (!page.isLocal() && ':' !in page.host && ('.' !in page.host || page.host.endsWith('.'))) return null
        return IconSource.Website(page.secure())
    }

    internal suspend fun fetch(url: String, directory: File, allowGoogleFallback: Boolean = false): File? {
        val source = website(url) ?: return null
        return withContext(Dispatchers.IO) {
            val best = discover(source, allowGoogleFallback, firstOnly = true).firstOrNull() ?: return@withContext null
            try {
                save(best.bitmap, directory)
            } finally {
                best.bitmap.recycle()
            }
        }
    }

    internal suspend fun discover(
        source: IconSource,
        allowGoogleFallback: Boolean = false,
        firstOnly: Boolean = false
    ): List<Choice> = withContext(Dispatchers.IO) {
        val project = source as? IconSource.Project
        val page = project?.page ?: (source as IconSource.Website).address
        val local = project != null || page.isLocal()
        suspend fun load(url: HttpUrl, limit: Long): Resource? {
            currentCoroutineContext().ensureActive()
            return if (project != null) {
                project.read(url, limit, prefix = limit == HTML_LIMIT)?.let { Resource(url, it) }
            } else read(url, limit, local)
        }
        val results = mutableListOf<Choice>()
        fun add(bytes: ByteArray, candidate: WebsiteIcon) {
            val bitmap = IconImage.decode(bytes) ?: return
            val score = candidate.score(bitmap.width, bitmap.height)
            if (score == 0 || results.any { it.bitmap.sameAs(bitmap) }) {
                bitmap.recycle()
                return
            }
            val name = if (candidate.inline != null) candidate.inline.take(32).substringBefore(';').substringBefore(',')
                else candidate.url.pathSegments.last().take(60)
            results += Choice(bitmap, score, name)
        }
        withTimeoutOrNull(12000L) {
            val document = load(page, HTML_LIMIT)
            val icons = WebsiteIcons.parse(document?.url ?: page, document?.bytes?.decodeToString().orEmpty())
            val manifest = icons.manifest?.let { load(it, MANIFEST_LIMIT) }
                ?: if (project != null) listOf("manifest.webmanifest", "site.webmanifest", "manifest.json")
                    .firstNotNullOfOrNull { load(page.resolve("/$it")!!, MANIFEST_LIMIT) } else null
            val candidates = icons.candidates(
                manifest?.let { WebsiteIcons.manifestIcons(it.url, it.bytes.decodeToString()) }.orEmpty()
            )
            val fallbacks = if (project == null) emptyList() else {
                listOf("favicon.svg", "favicon.png", "favicon.ico", "apple-touch-icon.png", "icon-512.png", "icon.png")
                    .flatMap { listOf(it, "/$it") }
                    .map { WebsiteIcon(page.resolve(it)!!, 0, WebsiteIcon.Kind.ROOT) }
            }
            val ordered = candidates.takeWhile { it.kind < WebsiteIcon.Kind.ROOT } + fallbacks +
                candidates.dropWhile { it.kind < WebsiteIcon.Kind.ROOT }
            for (candidate in ordered.distinctBy { it.key }) {
                ensureActive()
                if (candidate.kind == WebsiteIcon.Kind.SOCIAL && results.isNotEmpty()) break
                if (project == null && candidate.kind == WebsiteIcon.Kind.ROOT && results.any { it.score >= 5000 }) break
                val bytes = if (candidate.inline != null) IconImage.inline(candidate.inline)
                    else load(candidate.url, IconImage.LIMIT)?.bytes
                if (bytes != null) add(bytes, candidate)
                if (results.size >= 6 || firstOnly && results.any { it.score >= 5000 }) break
            }
        }
        if (results.isEmpty() && allowGoogleFallback && project == null && !local) {
            val origin = page.newBuilder().encodedPath("/").query(null).fragment(null).build()
            val google = WebsiteIcons.pageUrl("https://www.google.com/s2/favicons?sz=128&domain_url=$origin")
            if (google != null) load(google, IconImage.LIMIT)?.let {
                add(it.bytes, WebsiteIcon(google, 0, WebsiteIcon.Kind.ROOT))
            }
        }
        results.sortedByDescending { it.score }.let { ranked ->
            if (firstOnly) ranked.drop(1).forEach { it.bitmap.recycle() }
            if (firstOnly) ranked.take(1) else ranked
        }
    }

    private fun cache(context: Context) = File(context.cacheDir, "project_icons")

    internal fun isStaged(context: Context, path: String?) = path != null && File(path).parentFile == cache(context)

    internal suspend fun stage(context: Context, choice: Choice): String? = withContext(Dispatchers.IO) {
        val directory = cache(context)
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
        directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        save(choice.bitmap, directory)?.absolutePath
    }

    private fun save(bitmap: Bitmap, directory: File): File? {
        var output: File? = null
        try {
            directory.mkdirs()
            val file = File.createTempFile("favicon_", ".png", directory)
            output = file
            if (file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }) return file
            file.delete()
            return null
        } catch (_: IOException) {
            output?.delete()
            return null
        }
    }

    private fun HttpUrl.isLocal() = host == "localhost" || host.startsWith("127.") || host == "::1" ||
        host == "0.0.0.0" || LocalNetworkPermission.isPrivateNetworkHost(host)

    private fun HttpUrl.secure() = if (isHttps || isLocal()) this else
        newBuilder().scheme("https").port(if (port == 80) 443 else port).build()

    private data class Resource(val url: HttpUrl, val bytes: ByteArray, val redirect: HttpUrl? = null)

    private suspend fun read(start: HttpUrl, limit: Long, local: Boolean): Resource? = withTimeoutOrNull(5500L) {
        var url = start.secure()
        repeat(5) {
            if (!local && url.isLocal()) return@withTimeoutOrNull null
            val result = download(url, limit) ?: return@withTimeoutOrNull null
            url = result.redirect?.secure() ?: return@withTimeoutOrNull result
        }
        null
    }

    private suspend fun download(url: HttpUrl, limit: Long): Resource? = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resume(null)

            override fun onResponse(call: Call, response: Response) {
                val resource = try {
                    response.use { result ->
                        if (result.isRedirect) {
                            val location = result.header("Location") ?: return@use null
                            val next = url.resolve(location)?.takeIf { it.username.isEmpty() && it.password.isEmpty() }
                                ?: return@use null
                            return@use Resource(url, byteArrayOf(), next)
                        }
                        if (!result.isSuccessful) return@use null
                        val body = result.body ?: return@use null
                        if (limit != HTML_LIMIT && body.contentLength() > limit) return@use null
                        val source = body.source()
                        val exceeds = source.request(limit + 1)
                        if (exceeds && limit != HTML_LIMIT) return@use null
                        val bytes = if (exceeds) source.readByteArray(limit) else source.readByteArray()
                        Resource(url, bytes)
                    }
                } catch (_: IOException) {
                    null
                }
                continuation.resume(resource)
            }
        })
    }
}

internal data class WebsiteIcon(val url: HttpUrl, val size: Int, val kind: Kind, val inline: String? = null) {
    val key get() = inline ?: url.toString()

    enum class Kind { MANIFEST, TOUCH, ICON, ROOT, SOCIAL }

    fun score(width: Int, height: Int): Int {
        val side = minOf(width, height)
        val longest = maxOf(width, height)
        if (side < 16 || longest > 2 * side) return 0
        if (kind == Kind.SOCIAL && (side < 96 || longest * 4 > side * 5)) return 0
        val quality = when {
            kind == Kind.SOCIAL -> 0
            side >= 192 -> 5
            side >= 128 -> 4
            side >= 64 -> 3
            side >= 32 -> 2
            else -> 1
        }
        return quality * 1000 + (5 - kind.ordinal) * 100 + side * 90 / longest
    }
}

internal data class WebsiteIcons(val manifest: HttpUrl?, val icons: List<WebsiteIcon>) {
    fun candidates(manifestIcons: List<WebsiteIcon>): List<WebsiteIcon> {
        val ranked = (manifestIcons + icons).sortedWith(
            compareByDescending<WebsiteIcon> { it.size.coerceAtMost(512) }.thenBy { it.kind }
        )
        val primary = ranked.filter { it.kind <= WebsiteIcon.Kind.ICON }.distinctBy { it.key }
        val picks = WebsiteIcon.Kind.entries.mapNotNull { kind -> primary.firstOrNull { it.kind == kind } }
        return (picks + primary.take(6) + icons.filter { it.kind >= WebsiteIcon.Kind.ROOT })
            .distinctBy { it.key }
    }

    companion object {
        private val sizes = Regex("""(\d{1,6})[xX](\d{1,6})""")
        private val whitespace = Regex("""\s+""")

        fun pageUrl(raw: String): HttpUrl? = raw.trim().toHttpUrlOrNull()?.safe()

        private fun HttpUrl.safe() = takeIf { username.isEmpty() && password.isEmpty() }

        private fun HttpUrl.resolveLink(value: String?): HttpUrl? =
            value?.trim()?.takeIf { it.isNotBlank() && !it.startsWith('#') }?.let { resolve(it)?.safe() }

        private fun size(value: String?, fallback: Int) = sizes.findAll(value.orEmpty()).mapNotNull {
            val w = it.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val h = it.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            minOf(w, h)
        }.maxOrNull() ?: fallback

        private fun HttpUrl.icon(value: String?, sizes: String?, kind: WebsiteIcon.Kind, default: Int): WebsiteIcon? {
            val href = value?.trim() ?: return null
            val inline = href.takeIf { it.startsWith("data:image/", true) }
            val url = if (inline == null) resolveLink(href) ?: return null else this
            val vector = href.startsWith("data:image/svg+xml", true) || url.encodedPath.endsWith(".svg", true)
            return WebsiteIcon(url, size(sizes, if (vector) 512 else default), kind, inline)
        }

        fun parse(page: HttpUrl, html: String): WebsiteIcons {
            val document = Jsoup.parse(html)
            val base = page.resolveLink(document.selectFirst("base[href]")?.attr("href")) ?: page
            val icons = mutableListOf<WebsiteIcon>()
            var manifest: HttpUrl? = null
            for (link in document.select("link[rel][href]").take(256)) {
                val rel = link.attr("rel").lowercase().split(whitespace)
                val href = link.attr("href")
                val sizes = link.attr("sizes")
                when {
                    "manifest" in rel -> if (manifest == null) manifest = base.resolveLink(href)
                    "apple-touch-icon" in rel || "apple-touch-icon-precomposed" in rel ->
                        base.icon(href, sizes, WebsiteIcon.Kind.TOUCH, 180)?.let(icons::add)
                    "icon" in rel -> base.icon(href, sizes, WebsiteIcon.Kind.ICON, 32)?.let(icons::add)
                }
            }
            icons += WebsiteIcon(requireNotNull(page.resolve("/favicon.ico")), 0, WebsiteIcon.Kind.ROOT)
            val social = document.selectFirst("meta[property=og:image]")?.attr("content")
            base.icon(social, null, WebsiteIcon.Kind.SOCIAL, 0)?.let(icons::add)
            return WebsiteIcons(manifest, icons)
        }

        fun manifestIcons(url: HttpUrl, json: String): List<WebsiteIcon> {
            val root = try {
                JsonParser.parseString(json)
            } catch (_: JsonSyntaxException) {
                return emptyList()
            }
            if (!root.isJsonObject) return emptyList()
            val entries = root.asJsonObject["icons"]?.takeIf { it.isJsonArray } ?: return emptyList()
            return entries.asJsonArray.take(64).mapNotNull { entry ->
                if (!entry.isJsonObject) return@mapNotNull null
                fun field(key: String) = entry.asJsonObject[key]?.takeIf { it.isJsonPrimitive }?.asString
                if (field("purpose")?.trim().equals("monochrome", true)) return@mapNotNull null
                url.icon(field("src"), field("sizes"), WebsiteIcon.Kind.MANIFEST, 192)
            }
        }
    }
}
