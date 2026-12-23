package com.webtoapp.core.webview

import android.annotation.SuppressLint
import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.port.PortConflictException
import com.webtoapp.core.port.PortManager
import java.io.*
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

@SuppressLint("StaticFieldLeak")
class LocalHttpServer(
    private val context: Context,
    private val port: Int = 0
) {
    companion object {
        private const val TAG = "LocalHttpServer"
        private const val LOOPBACK_HOST = "127.0.0.1"

        private const val STREAM_BUFFER_SIZE = 16 * 1024
        private const val KEEP_ALIVE_IDLE_MS = 1_500
        private const val MAX_REQUESTS_PER_CONNECTION = 128
        private val directResourceExtensions = setOf("js", "mjs", "css", "woff", "woff2")

        @Volatile
        private var instance: LocalHttpServer? = null

        fun getInstance(context: Context): LocalHttpServer {
            return instance ?: synchronized(this) {
                instance ?: LocalHttpServer(context.applicationContext).also { instance = it }
            }
        }

        fun shouldEnableCrossOriginIsolation(rootDir: File): Boolean {
            if (!rootDir.exists()) return false

            return rootDir.walkTopDown()
                .maxDepth(6)
                .filter { it.isFile }
                .take(2000)
                .any { file ->
                    val name = file.name.lowercase()
                    val extension = file.extension.lowercase()
                    extension == "wasm" ||
                        extension == "onnx" ||
                        name.contains("ort-wasm") ||
                        name.contains("worker")
                }
        }

        fun stablePortForPackageName(
            packageName: String,
            range: PortManager.PortRange = PortManager.PortRange.LOCAL_HTTP
        ): Int {
            val normalized = packageName.trim().lowercase()
            if (normalized.isBlank()) return range.start
            val offset = normalized.hashCode().toUInt().toInt() % range.size
            return range.start + offset
        }

        fun buildLoopbackBaseUrl(port: Int): String = "http://$LOOPBACK_HOST:$port"
    }

    class MemorySite(
        private val openFile: (String) -> MemoryEntry?,
        private val containsDirectory: (String) -> Boolean,
        val cacheControl: String = "no-store",
        internal val authorization: String? = null,
    ) {
        class MemoryEntry(
            val length: Long,
            val etag: String? = null,
            val immutable: Boolean = false,
            val openAt: ((Long) -> InputStream)? = null,
            val contentType: String? = null,
            val status: Int = 200,
            val openStream: () -> InputStream,
        )

        fun open(path: String): MemoryEntry? = openFile(path)
        fun isDirectory(path: String): Boolean = path.isEmpty() || containsDirectory(path)
    }

    private data class ClientRequest(
        val headOnly: Boolean,
        val ifNoneMatch: String?,
        val range: String?,
        val ifRange: String?
    )

    private var serverSocket: ServerSocket? = null
    private var clientSockets: Set<Socket> = emptySet()

    private var executor = createExecutor()
    private val acceptThreadName = "LocalHttpServer-Accept"

    private class ServingSite(
        val allocation: PortManager.PortAllocation,
        val preferredPort: Int,
        val root: File,
        val canonicalPath: String?,
        val memory: MemorySite?,
        val isolated: Boolean
    )

    @Volatile
    private var activeSite: ServingSite? = null

    private fun createExecutor(): ThreadPoolExecutor {
        return ThreadPoolExecutor(
            8, 32, 10L, TimeUnit.SECONDS, SynchronousQueue(),
            { r -> Thread(r, "LocalHttpServer-Worker").apply { isDaemon = true } }
        ).also { it.allowCoreThreadTimeOut(true) }
    }

    private fun ensureExecutor(): ThreadPoolExecutor {
        if (executor.isShutdown || executor.isTerminated) {
            executor = createExecutor()
        }
        return executor
    }

    val actualPort: Int get() = activeSite?.allocation?.port ?: 0

    @Synchronized
    fun start(
        rootDir: File,
        enableCrossOriginIsolation: Boolean = false,
        owner: String = "",
        conflictPolicy: PortManager.ConflictPolicy = PortManager.ConflictPolicy.REASSIGN,
        preferredPort: Int = -1,
        memorySite: MemorySite? = null,
    ): String {
        val current = activeSite
        if (current != null && current.root == rootDir && current.memory === memorySite &&
            current.isolated == enableCrossOriginIsolation &&
            current.preferredPort == preferredPort &&
            PortManager.getAllocation(current.allocation.port) === current.allocation
        ) {
            return buildLoopbackBaseUrl(current.allocation.port)
        }

        stop()

        var claimed: PortManager.PortAllocation? = null
        try {
            val canonicalPath = if (memorySite == null) rootDir.canonicalPath else null
            val effectiveOwner = owner.ifBlank { rootDir.name }
            val preferred = when {
                preferredPort > 0 -> preferredPort
                preferredPort == 0 -> 0
                port > 0 -> port
                else -> 0
            }
            claimed = PortManager.claimLocalHttp(effectiveOwner, preferred, conflictPolicy)
            val bindPort = claimed?.port ?: 0
            val bindAddress = java.net.Inet4Address.getByName(LOOPBACK_HOST)
            val listener = ServerSocket(bindPort, 50, bindAddress)
            serverSocket = listener
            val clients = Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())
            val workers = ensureExecutor()
            val responseHeaders = commonResponseHeaders(buildLoopbackBaseUrl(listener.localPort), enableCrossOriginIsolation)
            clientSockets = clients
            if (claimed == null) claimed = PortManager.trackBoundLocalHttp(listener.localPort, effectiveOwner)
            val site = ServingSite(claimed, preferredPort, rootDir, canonicalPath, memorySite, enableCrossOriginIsolation)
            check(PortManager.registerStopHandlerIfCurrent(claimed) {
                synchronized(this@LocalHttpServer) {
                    if (serverSocket === listener) stopResourcesOnly()
                }
            })
            activeSite = site

            AppLogger.i(
                TAG,
                if (memorySite != null) "服务器启动在端口 $actualPort, 内存解密站点"
                else "服务器启动在端口 $actualPort, 根目录: ${rootDir.absolutePath}"
            )

            Thread({
                while (!listener.isClosed) {
                    try {
                        val clientSocket = listener.accept()
                        clients.add(clientSocket)
                        try {
                            workers.execute {
                                try {
                                    if (!listener.isClosed) handleClient(clientSocket, responseHeaders, site)
                                } finally {
                                    clients.remove(clientSocket)
                                    runCatching { clientSocket.close() }
                                }
                            }
                        } catch (e: Exception) {
                            clients.remove(clientSocket)
                            runCatching { clientSocket.close() }
                            if (!listener.isClosed) {
                                AppLogger.w(TAG, "派发请求失败，已关闭连接: ${e.message}")
                            }
                        }
                    } catch (e: Exception) {
                        if (!listener.isClosed) {
                            AppLogger.e(TAG, "接受连接失败", e)
                        }
                    }
                }
            }, acceptThreadName).apply { isDaemon = true }.start()

            return buildLoopbackBaseUrl(actualPort)
        } catch (e: Exception) {
            stopResourcesOnly()
            claimed?.let(PortManager::releaseIfCurrent)
            if (e is PortConflictException) {
                AppLogger.w(TAG, "本地服务器端口冲突: ${e.port}")
            } else {
                AppLogger.e(TAG, "启动本地服务器失败(可能缺少 INTERNET 权限或 socket 受限): ${e.message}", e)
            }
            throw e
        }
    }

    @Synchronized
    fun stop() {
        val site = activeSite ?: return
        stopResourcesOnly()
        PortManager.releaseIfCurrent(site.allocation)
        AppLogger.i(TAG, "服务器已停止")
    }

    private fun stopResourcesOnly() {
        activeSite = null
        runCatching { serverSocket?.close() }
            .onFailure { AppLogger.w(TAG, "Local HTTP listener close failed", it) }
        serverSocket = null
        clientSockets.forEach { socket -> runCatching { socket.close() } }
        clientSockets = emptySet()
        runCatching { executor.shutdownNow() }
            .onFailure { AppLogger.w(TAG, "Local HTTP worker shutdown failed", it) }
    }

    private fun handleClient(socket: Socket, commonHeaders: String, site: ServingSite) {
        try {
            socket.soTimeout = 30_000
            socket.tcpNoDelay = true
            val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val output = BufferedOutputStream(socket.getOutputStream(), STREAM_BUFFER_SIZE)
            val buffer = ByteArray(STREAM_BUFFER_SIZE)

            for (index in 1..MAX_REQUESTS_PER_CONNECTION) {
                val requestLine = input.readLine() ?: return
                if (requestLine.length > 8192) return
                val parts = requestLine.split(' ', limit = 3)
                if (parts.size < 2) return

                var keepAlive = parts.getOrNull(2) == "HTTP/1.1" && index < MAX_REQUESTS_PER_CONNECTION
                var authorization: String? = null
                var headerLength = 0
                var ifNoneMatch: String? = null
                var range: String? = null
                var ifRange: String? = null
                while (true) {
                    val line = input.readLine() ?: return
                    if (line.isEmpty()) break
                    headerLength += line.length
                    if (headerLength > 65_536) return
                    val colon = line.indexOf(':')
                    if (colon <= 0) return
                    val name = line.substring(0, colon)
                    if (name.any(Char::isWhitespace)) return
                    val value = line.substring(colon + 1).trim()
                    when (name.lowercase()) {
                        "connection" -> if (value.split(',').any { it.trim().equals("close", ignoreCase = true) }) {
                            keepAlive = false
                        }
                        "authorization" -> authorization = if (authorization == null) value else ""
                        "transfer-encoding" -> keepAlive = false
                        "content-length" -> if (value != "0") keepAlive = false
                        "if-none-match" -> ifNoneMatch = ifNoneMatch?.let { "$it,$value" } ?: value
                        "range" -> range = range?.let { "$it,$value" } ?: value
                        "if-range" -> ifRange = ifRange?.let { "$it,$value" } ?: value
                    }
                }

                if (parts[0] != "GET" && parts[0] != "HEAD") {
                    sendError(output, 405, "Method Not Allowed", keepAlive = false)
                    return
                }
                val privateSite = site.memory?.takeIf { it.authorization != null }
                if (privateSite != null && privateSite.authorization != authorization) {
                    sendError(output, 403, "Forbidden", keepAlive = false, headOnly = parts[0] == "HEAD")
                    return
                }
                val request = ClientRequest(parts[0] == "HEAD", ifNoneMatch, range, ifRange)
                val response = ClientResponse(output, commonHeaders, buffer, keepAlive, request)
                if (privateSite == null) {
                    val path = URLDecoder.decode(parts[1].substringBefore('?'), "UTF-8").ifEmpty { "/" }
                    serve(path, response, site)
                } else {
                    val entry = privateSite.open(parts[1])
                    if (entry == null) response.error(404, "Not Found")
                    else response.sendEntry(parts[1], entry, "no-store")
                }
                if (!response.keepAlive) return
                socket.soTimeout = KEEP_ALIVE_IDLE_MS
            }
        } catch (_: SocketTimeoutException) {
        } catch (e: Exception) {
            if (!socket.isClosed) AppLogger.d(TAG, "Local HTTP connection ended: ${e.message}")
        }
    }

    private fun serve(path: String, response: ClientResponse, source: ServingSite) {
        val site = source.memory
        if (site != null) {
            serveMemory(site, path, response)
            return
        }

        val root = source.root
        val rootCanonical = source.canonicalPath ?: return
        val relative = path.removePrefix("/")
        val file = File(root, relative.ifEmpty { "index.html" })
        val fileCanonical = file.canonicalPath
        if (!fileCanonical.startsWith(rootCanonical + File.separator) && fileCanonical != rootCanonical) {
            response.error(403, "Forbidden")
            return
        }

        val target = when {
            file.isDirectory -> File(file, "index.html")
            !file.exists() && !relative.substringAfterLast('/').contains('.') -> File(root, "index.html")
            else -> file
        }
        if (!target.isFile) {
            if (file.isDirectory) response.error(403, "Forbidden") else response.error(404, "Not Found")
            return
        }
        if (target !== file && !target.canonicalPath.startsWith(rootCanonical + File.separator)) {
            response.error(403, "Forbidden")
            return
        }
        target.inputStream().use { input ->
            response.send(getMimeType(target.name), input.channel.size(), "no-cache", input, declareNoRanges = false)
        }
    }

    private fun serveMemory(site: MemorySite, path: String, response: ClientResponse) {
        val relative = safeSiteRelativePath(path)
        if (relative == null) {
            response.error(403, "Forbidden")
            return
        }
        val direct = relative.ifEmpty { "index.html" }
        val directEntry = site.open(direct)
        if (directEntry != null) {
            response.sendEntry(direct, directEntry, site.cacheControl)
            return
        }
        if (site.isDirectory(relative)) {
            val index = if (relative.isEmpty()) "index.html" else "$relative/index.html"
            val entry = site.open(index)
            if (entry != null) {
                response.sendEntry(index, entry, site.cacheControl)
            } else {
                response.error(403, "Forbidden")
            }
            return
        }
        if (!direct.substringAfterLast('/').contains('.')) {
            site.open("index.html")?.let { entry ->
                response.sendEntry("index.html", entry, site.cacheControl)
                return
            }
        }
        response.error(404, "Not Found")
    }

    private fun commonResponseHeaders(origin: String, crossOriginIsolation: Boolean): String = buildString {
        append("Access-Control-Allow-Origin: $origin\r\n")
        append("Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n")
        append("Access-Control-Allow-Headers: *\r\n")
        append("Vary: Origin\r\n")
        append("X-Content-Type-Options: nosniff\r\n")
        if (crossOriginIsolation) {
            append("Cross-Origin-Opener-Policy: same-origin\r\n")
            append("Cross-Origin-Embedder-Policy: credentialless\r\n")
            append("Cross-Origin-Resource-Policy: same-origin\r\n")
            append("Origin-Agent-Cluster: ?1\r\n")
            append("Service-Worker-Allowed: /\r\n")
        }
    }

    private inner class ClientResponse(
        private val output: BufferedOutputStream,
        private val commonHeaders: String,
        private val buffer: ByteArray,
        var keepAlive: Boolean,
        private val request: ClientRequest
    ) {
        fun sendEntry(path: String, entry: MemorySite.MemoryEntry, cacheControl: String) {
            val cache = if (entry.immutable) "public, max-age=31536000, immutable" else cacheControl
            val mimeType = entry.contentType ?: getMimeType(path)
            val headers = buildString {
                entry.etag?.let { append("ETag: $it\r\n") }
                append(if (entry.openAt == null) "Accept-Ranges: none\r\n" else "Accept-Ranges: bytes\r\n")
            }
            val validator = entry.etag
            if (validator != null && request.ifNoneMatch?.split(',')?.any {
                    val candidate = it.trim()
                    candidate == "*" || candidate.removePrefix("W/") == validator
                } == true
            ) {
                writeHead(304, "Not Modified", null, -1, cache, headers)
                output.flush()
                return
            }

            if (entry.status != 200) {
                val reason = when (entry.status) {
                    403 -> "Forbidden"
                    404 -> "Not Found"
                    503 -> "Service Unavailable"
                    else -> "Bad Request"
                }
                entry.openStream().use { input ->
                    writeHead(entry.status, reason, mimeType, entry.length, cache, headers)
                    sendBody(input, entry.length, verifyEnd = true)
                }
                return
            }
            fun open(source: () -> InputStream): InputStream? = try {
                source()
            } catch (e: Exception) {
                if (entry.contentType == null) throw e
                when (e) {
                    is SecurityException -> error(403, "Forbidden")
                    is FileNotFoundException -> error(404, "Not Found")
                    else -> error(503, "Service Unavailable")
                }
                null
            }
            val openAt = entry.openAt
            val rangeHeader = request.range
            if (!request.headOnly && openAt != null && rangeHeader != null &&
                rangeHeader.startsWith("bytes=", ignoreCase = true) && ',' !in rangeHeader &&
                (request.ifRange == null || request.ifRange == validator)
            ) {
                val range = DirectoryFileResponse.parseRange(rangeHeader, entry.length)
                if (range == null) {
                    writeHead(416, "Range Not Satisfiable", null, 0, cache, headers + "Content-Range: bytes */${entry.length}\r\n")
                    output.flush()
                    return
                }
                val rangeHeaders = headers + "Content-Range: bytes ${range.start}-${range.end}/${entry.length}\r\n"
                val stream = open { openAt(range.start) } ?: return
                stream.use { input ->
                    writeHead(206, "Partial Content", mimeType, range.length, cache, rangeHeaders)
                    sendBody(input, range.length, verifyEnd = false)
                }
                return
            }

            if (entry.length < 0 && !request.headOnly) keepAlive = false
            if (request.headOnly && (entry.etag != null || entry.contentType != null)) {
                writeHead(200, "OK", mimeType, entry.length, cache, headers)
                output.flush()
                return
            }
            val stream = open(entry.openStream) ?: return
            stream.use { input ->
                writeHead(200, "OK", mimeType, entry.length, cache, headers)
                sendBody(input, entry.length, verifyEnd = true)
            }
        }

        fun send(mimeType: String, length: Long, cacheControl: String, input: InputStream, declareNoRanges: Boolean) {
            if (length < 0 && !request.headOnly) keepAlive = false
            writeHead(200, "OK", mimeType, length, cacheControl, if (declareNoRanges) "Accept-Ranges: none\r\n" else "")
            sendBody(input, length, verifyEnd = declareNoRanges)
        }

        private fun writeHead(code: Int, reason: String, mimeType: String?, length: Long, cache: String, extra: String) {
            val headers = buildString {
                append("HTTP/1.1 $code $reason\r\n")
                if (mimeType != null) append("Content-Type: $mimeType\r\n")
                if (length >= 0) append("Content-Length: $length\r\n")
                append(commonHeaders)
                append("Cache-Control: $cache\r\n")
                append(extra)
                if (!keepAlive) append("Connection: close\r\n")
                append("\r\n")
            }
            output.write(headers.toByteArray())
        }

        private fun sendBody(input: InputStream, length: Long, verifyEnd: Boolean) {
            if (request.headOnly) {
                output.flush()
                return
            }
            if (verifyEnd && length == 0L) requireStreamEnd(input)
            var remaining = if (length < 0) Long.MAX_VALUE else length
            while (remaining > 0) {
                val read = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                if (read < 0) {
                    if (length >= 0) keepAlive = false
                    break
                }
                remaining -= read
                if (verifyEnd && remaining == 0L) requireStreamEnd(input)
                output.write(buffer, 0, read)
            }
            output.flush()
        }

        fun error(code: Int, message: String) = sendError(output, code, message, keepAlive, request.headOnly)

        private fun requireStreamEnd(input: InputStream) {
            if (input.read() >= 0) throw IOException("Packaged asset exceeded its declared length")
        }
    }

    private fun sendError(output: OutputStream, code: Int, message: String, keepAlive: Boolean, headOnly: Boolean = false) {
        val body = "<html><body><h1>$code $message</h1></body></html>".toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $message\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            if (!keepAlive) append("Connection: close\r\n")
            append("\r\n")
        }

        output.write(headers.toByteArray())
        if (!headOnly) output.write(body)
        output.flush()
    }

    internal fun openDirectResource(request: android.webkit.WebResourceRequest, pageUrl: String?): android.webkit.WebResourceResponse? {
        val source = activeSite ?: return null
        val port = source.allocation.port
        val url = request.url
        if (request.isForMainFrame || request.method != "GET" || url.scheme != "http" ||
            url.host != LOOPBACK_HOST || url.port != port || url.encodedQuery != null ||
            source.isolated
        ) return null
        val site = source.memory?.takeIf { it.authorization == null && it.cacheControl == "no-cache" } ?: return null
        val origin = buildLoopbackBaseUrl(port)
        if (pageUrl?.startsWith("$origin/") != true) return null
        val headers = request.requestHeaders.orEmpty()
        if (headers.keys.any { it.equals("Range", true) || it.equals("If-Range", true) || it.equals("If-None-Match", true) } ||
            headers.entries.any { it.key.equals("Origin", true) && it.value != origin }
        ) return null
        val path = url.encodedPath?.let { URLDecoder.decode(it, "UTF-8") } ?: return null
        val relative = safeSiteRelativePath(path) ?: return null
        if (relative.substringAfterLast('.').lowercase() !in directResourceExtensions) return null
        val asset = site.open(relative) ?: return null
        if (asset.immutable) return null
        val mime = getMimeType(relative)
        return android.webkit.WebResourceResponse(
            mime.substringBefore(';'),
            if (mime.contains("charset=utf-8")) "UTF-8" else null,
            200,
            "OK",
            buildMap {
                asset.etag?.let { put("ETag", it) }
                put("Cache-Control", site.cacheControl)
                put("Content-Length", asset.length.toString())
                put("Accept-Ranges", "none")
                put("Access-Control-Allow-Origin", origin)
                put("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS")
                put("Access-Control-Allow-Headers", "*")
                put("Vary", "Origin")
                put("X-Content-Type-Options", "nosniff")
            },
            asset.openStream()
        )
    }

    private fun getMimeType(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return when (extension) {
            "html", "htm" -> "text/html; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "js", "mjs" -> "application/javascript; charset=utf-8"
            "json" -> "application/json; charset=utf-8"
            "wasm" -> "application/wasm"
            "onnx" -> "application/onnx"
            "xml" -> "application/xml; charset=utf-8"
            "txt" -> "text/plain; charset=utf-8"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "eot" -> "application/vnd.ms-fontobject"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
    }
}

internal fun safeSiteRelativePath(path: String): String? {
    val trimmed = path.removePrefix("/")
    if (trimmed.isEmpty()) return ""
    val parts = trimmed.split('/')
    if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
    return parts.joinToString("/")
}
