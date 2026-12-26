package com.webtoapp.util

import android.content.Context
import android.graphics.Bitmap
import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException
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
    private const val IMAGE_LIMIT = 4L * 1024 * 1024

    private val client by lazy {
        NetworkModule.customClient {
            callTimeout(5, TimeUnit.SECONDS)
            followRedirects(false)
            retryOnConnectionFailure(false)
        }
    }

    suspend fun fetchFavicon(context: Context, url: String): String? =
        fetch(url, File(context.filesDir, "website_icons"), allowGoogleFallback = true)?.absolutePath

    internal suspend fun fetch(url: String, directory: File, allowGoogleFallback: Boolean = false): File? =
        withContext(Dispatchers.IO) {
            val raw = if ("://" in url) url else "https://${url.trim()}"
            val page = WebsiteIcons.pageUrl(raw)?.secure() ?: return@withContext null
            val local = page.isLocal()
            val document = read(page, HTML_LIMIT, local)
            val icons = WebsiteIcons.parse(document?.url ?: page, document?.bytes?.decodeToString().orEmpty())
            val manifest = icons.manifest?.let { read(it, MANIFEST_LIMIT, local) }
            val candidates = icons.candidates(
                manifest?.let { WebsiteIcons.manifestIcons(it.url, it.bytes.decodeToString()) }.orEmpty()
            )
            var best: Bitmap? = null
            var bestScore = 0
            try {
                withTimeoutOrNull(12000L) {
                    for (candidate in candidates) {
                        if (candidate.kind == WebsiteIcon.Kind.SOCIAL && best != null) break
                        val bytes = read(candidate.url, IMAGE_LIMIT, local)?.bytes ?: continue
                        val bitmap = decode(bytes) ?: continue
                        val score = candidate.score(bitmap.width, bitmap.height)
                        if (score > bestScore) {
                            best?.recycle()
                            best = bitmap
                            bestScore = score
                        } else {
                            bitmap.recycle()
                        }
                        if (bestScore >= 5000) break
                    }
                }
                if (best == null && allowGoogleFallback && !local) {
                    val origin = page.newBuilder().encodedPath("/").query(null).fragment(null).build()
                    val google = WebsiteIcons.pageUrl("https://www.google.com/s2/favicons?sz=128&domain_url=$origin")
                    best = google?.let { read(it, IMAGE_LIMIT, false) }?.bytes?.let(::decode)
                }
                currentCoroutineContext().ensureActive()
                best?.let { save(it, directory) }
            } finally {
                best?.recycle()
            }
        }

    private fun decode(bytes: ByteArray) =
        BoundedBitmaps.decodeBoundedBitmapBytes(bytes, BoundedBitmaps.ICON_MAX_DIMENSION)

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

internal data class WebsiteIcon(val url: HttpUrl, val size: Int, val kind: Kind) {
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
        val primary = ranked.filter { it.kind <= WebsiteIcon.Kind.ICON }.distinctBy { it.url }
        val picks = WebsiteIcon.Kind.entries.mapNotNull { kind -> primary.firstOrNull { it.kind == kind } }
        return (picks + primary.take(4) + icons.filter { it.kind >= WebsiteIcon.Kind.ROOT })
            .distinctBy { it.url }
    }

    companion object {
        private val tag = Regex("""<(link|meta|base)\b([^>]{0,8192})>""", RegexOption.IGNORE_CASE)
        private val attribute = Regex("""\s([^\s=/>]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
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

        fun parse(page: HttpUrl, html: String): WebsiteIcons {
            val tags = tag.findAll(html).take(256).map { match ->
                val attrs = attribute.findAll(match.groupValues[2]).associate {
                    it.groupValues[1].lowercase() to it.groupValues.drop(2).firstOrNull(String::isNotEmpty)
                        .orEmpty().replace("&amp;", "&")
                }
                match.groupValues[1].lowercase() to attrs
            }.toList()
            val base = page.resolveLink(tags.firstOrNull { it.first == "base" }?.second?.get("href")) ?: page
            val icons = mutableListOf<WebsiteIcon>()
            var manifest: HttpUrl? = null
            var social: HttpUrl? = null
            for ((name, attrs) in tags) {
                if (name == "meta" && attrs["property"].equals("og:image", true)) {
                    if (social == null) social = base.resolveLink(attrs["content"])
                }
                if (name != "link") continue
                val url = base.resolveLink(attrs["href"]) ?: continue
                val rel = attrs["rel"].orEmpty().lowercase().split(whitespace)
                when {
                    "manifest" in rel -> if (manifest == null) manifest = url
                    "apple-touch-icon" in rel || "apple-touch-icon-precomposed" in rel ->
                        icons += WebsiteIcon(url, size(attrs["sizes"], 180), WebsiteIcon.Kind.TOUCH)
                    "icon" in rel -> icons += WebsiteIcon(url, size(attrs["sizes"], 32), WebsiteIcon.Kind.ICON)
                }
            }
            icons += WebsiteIcon(requireNotNull(page.resolve("/favicon.ico")), 0, WebsiteIcon.Kind.ROOT)
            social?.let { icons += WebsiteIcon(it, 0, WebsiteIcon.Kind.SOCIAL) }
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
                val icon = url.resolveLink(field("src")) ?: return@mapNotNull null
                WebsiteIcon(icon, size(field("sizes"), 192), WebsiteIcon.Kind.MANIFEST)
            }
        }
    }
}
