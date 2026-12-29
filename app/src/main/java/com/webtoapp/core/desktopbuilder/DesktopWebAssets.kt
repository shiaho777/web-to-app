package com.webtoapp.core.desktopbuilder

import android.content.Context
import android.util.Base64
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.core.webview.StaticAssetPack
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.util.NetworkTrustStorage
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

internal class DesktopWebAssets(
    private val context: Context,
    private val project: DesktopProject,
    private val runtime: File,
    private val protection: DesktopProtection?
) {
    companion object {
        private val policyHeaders = listOf(
            "content-security-policy", "content-security-policy-report-only", "cross-origin-resource-policy",
            "cross-origin-embedder-policy", "cross-origin-opener-policy", "referrer-policy", "permissions-policy"
        )

    }

    private val web = project.web
    private val trust = project.app.apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig()
    private val anchors by lazy {
        val folders = setOf(File(context.filesDir, "custom_ca").canonicalFile, File(context.cacheDir, "desktop_ca").canonicalFile)
        trust.customCaCertificates.distinctBy { it.sha256 }.map { record ->
            val path = File(record.filePath).canonicalFile
            require(path.parentFile in folders && path.isFile && path.length() in 1L..262144L) { Strings.preflightCustomCaUnavailable }
            val cert = NetworkTrustStorage.parseCertificates(path.readBytes()).singleOrNull()
            require(cert != null && cert.basicConstraints >= 0 &&
                cert.encoded.toByteString().sha256().hex().equals(record.sha256, true)) { Strings.invalidCertificate }
            cert
        }.also { require(it.size <= 128) { Strings.invalidCertificate } }
    }

    private fun manager(store: KeyStore?): X509TrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
            .trustManagers.filterIsInstance<X509TrustManager>().single()

    private fun client(): OkHttpClient {
        val builder = NetworkModule.downloadClient.newBuilder()
            .callTimeout(20, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (!allowed(request.url)) throw IOException(Strings.desktopUrlError)
                val agent = project.userAgent
                chain.proceed(if (agent == null) request else request.newBuilder().header("User-Agent", agent).build())
            }
        if (anchors.isNotEmpty()) {
            val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
                anchors.forEachIndexed { i, cert -> setCertificateEntry("desktop-$i", cert) }
            }
            val custom = manager(store)
            val system = if (trust.trustSystemCa) manager(null) else null
            val verifier = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                    custom.checkClientTrusted(chain, authType)
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                    try {
                        custom.checkServerTrusted(chain, authType)
                    } catch (error: CertificateException) {
                        if (system == null) throw error
                        system.checkServerTrusted(chain, authType)
                    }
                }
                override fun getAcceptedIssuers(): Array<X509Certificate> =
                    custom.acceptedIssuers + (system?.acceptedIssuers ?: emptyArray<X509Certificate>())
            }
            val socket = SSLContext.getInstance("TLS").apply { init(null, arrayOf(verifier), null) }
            builder.sslSocketFactory(socket.socketFactory, verifier)
        }
        return builder.build()
    }

    private fun sameOrigin(a: HttpUrl, b: HttpUrl) = a.scheme == b.scheme && a.host == b.host && a.port == b.port

    private fun allowed(url: HttpUrl): Boolean {
        val entry = project.url ?: return false
        return url.username.isEmpty() && url.password.isEmpty() && project.cleartext.permits(url.toString()) &&
            (sameOrigin(entry, url) || web.staticAssetPackIncludeCdn && url.isHttps)
    }

    suspend fun install(page: JSONObject, target: DesktopTarget, progress: (String) -> Unit) {
        val mac = target == DesktopTarget.MACOS_ARM64
        if (!project.gecko || project.proxyTls) {
            page.getJSONObject("network")
                .put("systemTrust", trust.trustSystemCa)
                .put("anchors", JSONArray(anchors.map { Base64.encodeToString(it.encoded, Base64.NO_WRAP) }))
        }
        val entry = project.url ?: return
        if (!project.offline.mode.bundled) return
        progress(Strings.staticAssetPackTitle)
        val http = client()
        val budget = project.offline.megabytes * 1048576L
        val extensions = StaticAssetPack.DEFAULT_STATIC_EXTENSIONS +
            if (web.staticAssetPackIncludeImages) StaticAssetPack.IMAGE_EXTENSIONS else emptySet()
        val entries = JSONArray()
        val folder = File(runtime, "static")
        val queue = linkedSetOf<HttpUrl>()
        val modules = hashSetOf<HttpUrl>()
        var scripts: DesktopScriptAssets? = null
        val jobContext = currentCoroutineContext()
        val sensitive = Regex("""(?i)(?:^|[_.-])(?:auth|token|key|signature|sig|jwt|secret|password|session|credential|apikey|accessToken)(?:$|[_.-])""")
        fun discover(base: HttpUrl, path: String, module: Boolean = false) {
            if (queue.size >= 300 || path.isBlank() || path.startsWith('#')) return
            val url = base.resolve(path.trim())?.newBuilder()?.fragment(null)?.build() ?: return
            if (url.toString().length > 8192 || url.queryParameterNames.any { sensitive.containsMatchIn(it) }) return
            val ext = url.pathSegments.last().substringAfterLast('.', "").lowercase()
            if (!project.javaScript && ext in setOf("js", "mjs")) return
            if (allowed(url) && (ext in extensions || module && project.javaScript)) {
                queue.add(url)
                if (module) modules.add(url)
            }
        }
        val css = Regex("""(?i)(?:url\(\s*|@import\s+)["']?([^"'\s)]+)""")
        fun styles(base: HttpUrl, source: String) {
            css.findAll(source).forEach { discover(base, it.groupValues[1]) }
        }
        fun request(url: HttpUrl) = http.newCall(Request.Builder().url(url).build())
        request(entry).execute().use { response ->
            require(response.isSuccessful && sameOrigin(entry, response.request.url)) { Strings.scrapeFailed }
            val body = requireNotNull(response.body) { Strings.scrapeFailed }
            val bytes = body.source().readByteArrayBounded(4 * 1048576L) ?: error(Strings.scrapeFailed)
            val doc = Jsoup.parse(bytes.inputStream(), body.contentType()?.charset()?.name(), response.request.url.toString())
            val base = doc.selectFirst("base[href]")?.let { response.request.url.resolve(it.attr("href")) } ?: response.request.url
            if (mac && project.javaScript) {
                scripts = DesktopScriptAssets(base, ::discover)
                for (map in doc.select("script[type=importmap]")) scripts?.importMap(map.data())
            }
            for (element in doc.select("script,link[href],img[src],img[srcset],source[srcset],video[poster],[style],style")) {
                val module = element.tagName() == "script" && element.attr("type").equals("module", true) ||
                    element.tagName() == "link" && element.attr("rel").equals("modulepreload", true)
                if (module && !project.javaScript) continue
                for (attr in listOf("src", "href", "poster")) discover(base, element.attr(attr), module)
                if (element.tagName() == "script" && !element.hasAttr("src") && element.attr("type").lowercase() in
                    setOf("", "module", "application/javascript", "text/javascript")) {
                    scripts?.scan(base, element.data())
                }
                element.attr("srcset").split(',').forEach { discover(base, it.trim().substringBefore(' ')) }
                styles(base, element.attr("style"))
                if (element.tagName() == "style") styles(base, element.data())
            }
        }
        var used = 0L
        var index = 0
        val deadline = android.os.SystemClock.elapsedRealtime() + 90000
        while (index < queue.size && used < budget && android.os.SystemClock.elapsedRealtime() < deadline) {
            jobContext.ensureActive()
            val url = queue.elementAt(index++)
            progress("${Strings.staticAssetPackTitle} · $index/${queue.size}")
            val ext = url.pathSegments.last().substringAfterLast('.').lowercase()
            val response = try {
                request(url).execute()
            } catch (error: IOException) {
                com.webtoapp.core.logging.AppLogger.w("DesktopAssets", "Asset $index: ${error.javaClass.simpleName}")
                continue
            }
            response.use {
                if (it.code != 200 || it.request.url != url || it.cacheControl.noStore || it.cacheControl.noCache || it.cacheControl.maxAgeSeconds == 0 || it.cacheControl.isPrivate ||
                    it.header("Set-Cookie") != null || it.headers.values("Vary").any { value ->
                        value.split(',').any { name -> !name.trim().equals("Accept-Encoding", true) }
                    }) return@use
                if (it.header("Content-Disposition") != null) return@use
                val policies = JSONArray()
                if (mac) {
                    var size = 0
                    for (name in policyHeaders) {
                        for (value in it.headers.values(name)) {
                            size += name.length + value.length
                            if (size > 32768 || policies.length() >= 64 || value.any { c -> c.code !in 32..126 }) return@use
                            policies.put(JSONArray(listOf(name, value)))
                        }
                    }
                }
                val foreign = !sameOrigin(entry, url)
                if (foreign && it.header("Access-Control-Allow-Origin") != "*") return@use
                val body = it.body ?: return@use
                val type = body.contentType()?.let { media -> "${media.type}/${media.subtype}" } ?: return@use
                val eligible = when (if (url in modules) "mjs" else ext) {
                    "js", "mjs" -> type in setOf("text/javascript", "application/javascript", "application/x-javascript")
                    "css" -> type == "text/css"
                    "woff", "woff2", "eot", "otf", "ttf" -> type.startsWith("font/") || type.startsWith("application/font-")
                    else -> type.startsWith("image/")
                }
                if (!eligible) return@use
                val limit = minOf(budget - used, 10485760L)
                if (body.contentLength() > limit) return@use
                val data = try {
                    body.source().readByteArrayBounded(limit)?.takeIf { bytes -> bytes.isNotEmpty() } ?: return@use
                } catch (error: IOException) {
                    com.webtoapp.core.logging.AppLogger.w("DesktopAssets", "Asset $index: ${error.javaClass.simpleName}")
                    return@use
                }
                if (type == "text/css") styles(url, data.toString(Charsets.UTF_8))
                if (type.endsWith("javascript")) scripts?.scan(url, data.toString(Charsets.UTF_8))
                val digest = data.toByteString().sha256().hex()
                check(folder.isDirectory || folder.mkdirs()) { Strings.desktopCacheError }
                val file = File(folder, digest)
                if (!file.exists()) {
                    if (protection == null) file.writeBytes(data)
                    else protection.copy(data.inputStream(), file, digest, "static")
                    used += data.size
                }
                val item = JSONObject().put("url", url.toString()).put("type", type).put("hash", digest).put("size", data.size)
                if (policies.length() > 0) item.put("policies", policies)
                entries.put(item)
            }
        }
        require(entries.length() > 0) { "${Strings.staticAssetPackTitle} · ${Strings.scrapeFailed}" }
        val days = project.offline.maxDays
        page.put("staticPack", JSONObject().put("entries", entries)
            .put("expires", if (days == 0) 0L else System.currentTimeMillis() / 1000 + days * 86400L))
    }

    private fun okio.BufferedSource.readByteArrayBounded(limit: Long): ByteArray? =
        if (request(limit + 1)) null else readByteArray()
}
