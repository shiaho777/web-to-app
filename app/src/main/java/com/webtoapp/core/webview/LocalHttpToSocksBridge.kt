package com.webtoapp.core.webview

import com.webtoapp.core.logging.AppLogger
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

object LocalHttpToSocksBridge {

    private const val TAG = "LocalHttpToSocksBridge"
    private const val IO_BUFFER = 8 * 1024
    private const val MAX_HEADER_BYTES = 64 * 1024
    private const val SOCKS_CONNECT_TIMEOUT_MS = 15_000
    private const val CLIENT_READ_TIMEOUT_MS = 60_000

    data class Upstream(
        val host: String,
        val port: Int,
        val username: String = "",
        val password: String = "",
        val type: String = "SOCKS5"
    ) {
        override fun toString() = "Upstream(type=$type)"
    }

    internal val requestedHosts = LocalProxyHosts()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var executor: ThreadPoolExecutor? = null
    @Volatile private var acceptThread: Thread? = null
    @Volatile private var running: Boolean = false
    @Volatile private var upstream: Upstream? = null
    @Volatile private var listenPort: Int = 0

    @Synchronized
    fun start(upstream: Upstream): Int {
        val current = this.upstream
        if (running && current == upstream && listenPort > 0) {
            return listenPort
        }
        stopInternal()

        try {
            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            listenPort = socket.localPort
            this.upstream = upstream
            running = true
            executor = ThreadPoolExecutor(
                0, 64, 30L, TimeUnit.SECONDS,
                SynchronousQueue()
            ) { r ->
                Thread(r, "LocalHttpToSocksBridge-Worker").apply { isDaemon = true }
            }.also { it.allowCoreThreadTimeOut(true) }

            val accept = Thread({ acceptLoop(socket) }, "LocalHttpToSocksBridge-Accept").apply {
                isDaemon = true
            }
            acceptThread = accept
            accept.start()

            AppLogger.i(
                TAG,
                "Local HTTP proxy bridge listening 127.0.0.1:$listenPort upstream=${upstream.host}:${upstream.port} auth=${upstream.username.isNotEmpty()}"
            )
            return listenPort
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to start local HTTP proxy bridge", e)
            stopInternal()
            return -1
        }
    }

    @Synchronized
    fun stop() {
        if (!running && serverSocket == null) return
        AppLogger.d(TAG, "Stopping local HTTP proxy bridge on port $listenPort")
        stopInternal()
    }

    fun getListenPort(): Int = listenPort

    fun isRunning(): Boolean = running

    private fun stopInternal() {
        running = false
        requestedHosts.clear()
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try { executor?.shutdownNow() } catch (_: Exception) {}
        executor = null
        acceptThread = null
        listenPort = 0
        upstream = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client: Socket = try {
                socket.accept()
            } catch (e: Exception) {
                if (running) {
                    AppLogger.w(TAG, "accept() error: ${e.message}")
                }
                break
            }
            val ex = executor
            if (ex == null) {
                try { client.close() } catch (_: Exception) {}
                break
            }
            try {
                ex.execute { handleClient(client) }
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed to dispatch client: ${e.message}")
                try { client.close() } catch (_: Exception) {}
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.tcpNoDelay = true
            client.soTimeout = CLIENT_READ_TIMEOUT_MS
        } catch (_: Exception) {}

        try {
            val remote = upstream
            if (remote == null || remote.host.isBlank() || remote.port !in 1..65535) {
                sendStatus(client.getOutputStream(), 502, "Bad Gateway")
                safeClose(client)
                return
            }
            val input = client.getInputStream()
            val output = client.getOutputStream()

            val firstLine = readHttpLine(input) ?: run {
                safeClose(client); return
            }
            val headerLines = mutableListOf<String>()
            var headerBytes = firstLine.length
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                headerLines.add(line)
                headerBytes += line.length
                if (headerBytes > MAX_HEADER_BYTES) {
                    sendStatus(output, 431, "Request Header Fields Too Large")
                    safeClose(client); return
                }
            }

            val parts = firstLine.split(' ', limit = 3)
            if (parts.size < 3) {
                sendStatus(output, 400, "Bad Request")
                safeClose(client); return
            }
            val method = parts[0]
            val target = parts[1]

            if (method.equals("CONNECT", ignoreCase = true)) {
                handleConnect(client, output, target)
            } else {
                handleHttpForward(client, output, method, target, headerLines)
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Proxy connection failed: ${e.javaClass.simpleName}")
            safeClose(client)
        }
    }

    private fun connectProxy(up: Upstream): Socket {
        val host = up.host.removeSurrounding("[", "]")
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, up.port), SOCKS_CONNECT_TIMEOUT_MS)
            socket.soTimeout = SOCKS_CONNECT_TIMEOUT_MS
            socket.tcpNoDelay = true
            if (up.type == "HTTP") return socket
            require(up.type == "HTTPS")
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val tls = factory.createSocket(socket, host, up.port, true) as SSLSocket
            tls.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, tls.session)) {
                throw SSLPeerUnverifiedException("Invalid proxy hostname")
            }
            return tls
        } catch (error: Exception) {
            safeClose(socket)
            throw error
        }
    }

    private fun forwardProxy(client: Socket, up: Upstream, method: String, target: String, headers: List<String>) {
        val tunnel = method.equals("CONNECT", true)
        val upstreamSocket = connectProxy(up)
        try {
            val request = buildString {
                append(method).append(' ').append(target).append(" HTTP/1.1\r\n")
                if (tunnel) {
                    append("Host: ").append(target).append("\r\n")
                } else {
                    val upgrade = headers.any { it.startsWith("Upgrade:", true) }
                    for (header in headers) {
                        when (header.substringBefore(':').trim().lowercase()) {
                            "proxy-authorization", "proxy-connection", "keep-alive", "connection" -> continue
                        }
                        append(header).append("\r\n")
                    }
                    append(if (upgrade) "Connection: Upgrade\r\n" else "Connection: close\r\n")
                }
                if (up.username.isNotBlank()) {
                    append("Proxy-Authorization: ")
                    append(okhttp3.Credentials.basic(up.username, up.password, StandardCharsets.UTF_8))
                    append("\r\n")
                }
                append("\r\n")
            }
            upstreamSocket.getOutputStream().apply {
                write(request.toByteArray(StandardCharsets.ISO_8859_1))
                flush()
            }
            upstreamSocket.soTimeout = CLIENT_READ_TIMEOUT_MS
            bridge(client, upstreamSocket)
        } finally {
            safeClose(upstreamSocket)
        }
    }

    private fun handleConnect(
        client: Socket,
        clientOut: OutputStream,
        hostPort: String
    ) {
        val sep = hostPort.lastIndexOf(':')
        if (sep <= 0) {
            sendStatus(clientOut, 400, "Bad Request")
            safeClose(client); return
        }
        val host = hostPort.substring(0, sep).trim().trim('[', ']')
        val port = hostPort.substring(sep + 1).toIntOrNull() ?: 443

        if (!requestedHosts.allowsConnection(host, client)) {
            AppLogger.w(TAG, "CONNECT rejected (host not requested by the WebView): $host")
            sendStatus(clientOut, 403, "Forbidden")
            safeClose(client); return
        }

        val up = upstream
        if (up == null) {
            sendStatus(clientOut, 502, "Bad Gateway")
            safeClose(client); return
        }

        if (up.type != "SOCKS5") {
            forwardProxy(client, up, "CONNECT", hostPort, emptyList())
            return
        }
        val target: Socket = try {
            Socks5Connector.connect(up.host, up.port, host, port, up.username, up.password)
        } catch (e: Exception) {
            AppLogger.w(TAG, "SOCKS5 CONNECT failed for $host:$port via ${up.host}:${up.port}: ${e.message}")
            sendStatus(clientOut, 502, "Bad Gateway")
            safeClose(client); return
        }

        try {
            clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            clientOut.flush()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to send CONNECT 200: ${e.message}")
            safeClose(client); safeClose(target); return
        }

        bridge(client, target)
    }

    private fun handleHttpForward(
        client: Socket,
        clientOut: OutputStream,
        method: String,
        target: String,
        headers: List<String>
    ) {
        val uri = try { URI(target) } catch (_: Exception) { null }
        if (uri == null || uri.host.isNullOrBlank()) {
            sendStatus(clientOut, 400, "Bad Request")
            safeClose(client); return
        }
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 80
        val rawPath = uri.rawPath ?: "/"
        val path = if (rawPath.isEmpty()) "/" else rawPath
        val pathAndQuery = uri.rawQuery?.let { "$path?$it" } ?: path

        if (!requestedHosts.allowsConnection(host, client)) {
            AppLogger.w(TAG, "HTTP forward rejected (host not requested by the WebView): $host")
            sendStatus(clientOut, 403, "Forbidden")
            safeClose(client); return
        }

        val up = upstream
        if (up == null) {
            sendStatus(clientOut, 502, "Bad Gateway")
            safeClose(client); return
        }

        if (up.type != "SOCKS5") {
            forwardProxy(client, up, method, target, headers)
            return
        }
        val targetSocket: Socket = try {
            Socks5Connector.connect(up.host, up.port, host, port, up.username, up.password)
        } catch (e: Exception) {
            AppLogger.w(TAG, "SOCKS5 connect (HTTP) failed for $host:$port: ${e.message}")
            sendStatus(clientOut, 502, "Bad Gateway")
            safeClose(client); return
        }

        try {
            val tOut = targetSocket.getOutputStream()
            val builder = StringBuilder()
            builder.append(method).append(' ').append(pathAndQuery).append(" HTTP/1.1\r\n")
            for (h in headers) {
                val lc = h.lowercase()
                if (lc.startsWith("proxy-connection:")) continue
                if (lc.startsWith("proxy-authorization:")) continue
                builder.append(h).append("\r\n")
            }
            builder.append("\r\n")
            tOut.write(builder.toString().toByteArray(StandardCharsets.ISO_8859_1))
            tOut.flush()
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to forward HTTP request line: ${e.message}")
            safeClose(client); safeClose(targetSocket); return
        }

        bridge(client, targetSocket)
    }

    private fun bridge(a: Socket, b: Socket) {
        val ex = executor ?: run { safeClose(a); safeClose(b); return }
        val pump = ex.submit {
            copyStream(a, b)
            try { b.shutdownOutput() } catch (_: Exception) {}
        }
        copyStream(b, a)
        try { a.shutdownOutput() } catch (_: Exception) {}
        try { pump.get(2, TimeUnit.SECONDS) } catch (_: Exception) {}
        safeClose(a)
        safeClose(b)
    }

    private fun copyStream(from: Socket, to: Socket) {
        try {
            val inp = from.getInputStream()
            val out = to.getOutputStream()
            val buf = ByteArray(IO_BUFFER)
            while (true) {
                val n = inp.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                out.flush()
            }
        } catch (_: Exception) {

        }
    }

    private fun readHttpLine(inp: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = try { inp.read() } catch (_: Exception) { return null }
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == 0x0A) {
                if (sb.isNotEmpty() && sb.last() == '\r') sb.setLength(sb.length - 1)
                return sb.toString()
            }
            sb.append(b.toChar())
            if (sb.length > MAX_HEADER_BYTES) return sb.toString()
        }
    }

    private fun sendStatus(out: OutputStream, code: Int, reason: String) {
        try {
            val msg = "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(msg.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        } catch (_: Exception) {}
    }

    private fun safeClose(s: Socket) {
        try { s.close() } catch (_: Exception) {}
    }

    object Socks5Connector {

        fun connect(
            socksHost: String,
            socksPort: Int,
            targetHost: String,
            targetPort: Int,
            username: String = "",
            password: String = "",
            timeoutMs: Int = SOCKS_CONNECT_TIMEOUT_MS
        ): Socket {
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(socksHost, socksPort), timeoutMs)
                socket.soTimeout = timeoutMs

                val out = socket.getOutputStream()
                val inp = socket.getInputStream()

                val supportsAuth = username.isNotEmpty()
                val methods = if (supportsAuth) byteArrayOf(0x00, 0x02) else byteArrayOf(0x00)
                out.write(byteArrayOf(0x05.toByte(), methods.size.toByte()) + methods)
                out.flush()

                val methodResp = ByteArray(2)
                readFully(inp, methodResp)
                if (methodResp[0].toInt() and 0xff != 0x05) {
                    throw IOException("SOCKS5 version mismatch in method reply: ${methodResp[0].toInt() and 0xff}")
                }
                when (val chosen = methodResp[1].toInt() and 0xff) {
                    0x00 -> {  }
                    0x02 -> {
                        if (!supportsAuth) {
                            throw IOException("SOCKS5 server requires auth but no credentials provided")
                        }
                        performUserPassAuth(inp, out, username, password)
                    }
                    0xff -> throw IOException("SOCKS5 no acceptable auth method (server rejected)")
                    else -> throw IOException("SOCKS5 unsupported auth method: $chosen")
                }

                val hostBytes = targetHost.toByteArray(StandardCharsets.US_ASCII)
                if (hostBytes.size > 255) {
                    throw IOException("SOCKS5 destination host too long")
                }
                val req = ByteArrayOutputStream(7 + hostBytes.size)
                req.write(0x05)
                req.write(0x01)
                req.write(0x00)
                req.write(0x03)
                req.write(hostBytes.size)
                req.write(hostBytes)
                req.write((targetPort shr 8) and 0xff)
                req.write(targetPort and 0xff)
                out.write(req.toByteArray())
                out.flush()

                val head = ByteArray(4)
                readFully(inp, head)
                if (head[0].toInt() and 0xff != 0x05) {
                    throw IOException("SOCKS5 version mismatch in CONNECT reply")
                }
                val rep = head[1].toInt() and 0xff
                if (rep != 0x00) {
                    throw IOException("SOCKS5 CONNECT failed: rep=$rep ${connectErrorMessage(rep)}")
                }
                val atyp = head[3].toInt() and 0xff
                val skipLen = when (atyp) {
                    0x01 -> 4
                    0x04 -> 16
                    0x03 -> {
                        val lenByte = ByteArray(1)
                        readFully(inp, lenByte)
                        lenByte[0].toInt() and 0xff
                    }
                    else -> throw IOException("SOCKS5 unknown ATYP in reply: $atyp")
                }
                val skipBuf = ByteArray(skipLen + 2)
                readFully(inp, skipBuf)

                socket.soTimeout = 0
                return socket
            } catch (e: Exception) {
                try { socket.close() } catch (_: Exception) {}
                throw e
            }
        }

        private fun performUserPassAuth(
            inp: InputStream,
            out: OutputStream,
            username: String,
            password: String
        ) {
            val u = username.toByteArray(StandardCharsets.UTF_8)
            val p = password.toByteArray(StandardCharsets.UTF_8)
            if (u.size > 255 || p.size > 255) {
                throw IOException("SOCKS5 user/pass too long")
            }
            val req = ByteArrayOutputStream(3 + u.size + p.size)
            req.write(0x01)
            req.write(u.size)
            req.write(u)
            req.write(p.size)
            req.write(p)
            out.write(req.toByteArray())
            out.flush()

            val resp = ByteArray(2)
            readFully(inp, resp)
            if (resp[0].toInt() and 0xff != 0x01) {
                throw IOException("SOCKS5 auth subnegotiation version mismatch")
            }
            val status = resp[1].toInt() and 0xff
            if (status != 0x00) {
                throw IOException("SOCKS5 user/pass auth rejected (status=$status)")
            }
        }

        private fun connectErrorMessage(rep: Int): String = when (rep) {
            0x01 -> "general SOCKS server failure"
            0x02 -> "connection not allowed by ruleset"
            0x03 -> "network unreachable"
            0x04 -> "host unreachable"
            0x05 -> "connection refused"
            0x06 -> "TTL expired"
            0x07 -> "command not supported"
            0x08 -> "address type not supported"
            else -> "unknown ($rep)"
        }

        private fun readFully(inp: InputStream, buf: ByteArray) {
            var read = 0
            while (read < buf.size) {
                val n = inp.read(buf, read, buf.size - read)
                if (n < 0) throw IOException("Unexpected EOF after $read bytes")
                read += n
            }
        }
    }
}
