package com.webtoapp.core.webview

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.port.PortConflictException
import com.webtoapp.core.port.PortManager
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class LocalHttpServerConnectionTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val server by lazy { LocalHttpServer(RuntimeEnvironment.getApplication()) }

    @After
    fun stop() {
        server.stop()
    }

    @Test
    fun repeatedMemorySiteStartRetainsTheOriginalAllocation() {
        val site = LocalHttpServer.MemorySite({ null }, { false })
        val root = temporaryFolder.newFolder()
        val url = server.start(root, memorySite = site)
        val allocation = checkNotNull(PortManager.getAllocation(server.actualPort))
        assertThat(server.start(root, memorySite = site)).isEqualTo(url)
        assertThat(PortManager.getAllocation(server.actualPort)).isSameInstanceAs(allocation)
        PortManager.release(allocation.port)
        assertThat(server.actualPort).isEqualTo(0)
    }

    @Test
    fun failedStartLeavesNoSiteAndCanBeRetried() {
        val root = temporaryFolder.newFolder()
        val site = LocalHttpServer.MemorySite({ null }, { false })
        val other = LocalHttpServer(RuntimeEnvironment.getApplication())
        try {
            other.start(root)
            val port = other.actualPort
            val result = runCatching {
                server.start(root, preferredPort = port, memorySite = site, conflictPolicy = PortManager.ConflictPolicy.ALERT)
            }
            assertThat(result.exceptionOrNull()).isInstanceOf(PortConflictException::class.java)
            assertThat(server.actualPort).isEqualTo(0)
            assertThat(other.actualPort).isEqualTo(port)
            other.stop()
            server.start(root, preferredPort = port, memorySite = site)
            assertThat(server.actualPort).isEqualTo(port)
        } finally {
            other.stop()
        }
    }

    @Test
    fun staleServerStopDoesNotReleaseReplacementAllocation() {
        server.start(temporaryFolder.newFolder())
        val port = server.actualPort
        try {
            val previous = checkNotNull(PortManager.getAllocation(port))
            PortManager.trackExternal(port, "replacement", PortManager.PortRange.LOCAL_HTTP)
            assertThat(PortManager.registerStopHandlerIfCurrent(previous) { error("stale") }).isFalse()
            val replacement = checkNotNull(PortManager.getAllocation(port))
            server.stop()
            assertThat(PortManager.getAllocation(port)).isSameInstanceAs(replacement)
        } finally {
            PortManager.release(port)
        }
    }

    @Test
    fun servesMultiplePackagedResourcesOverOneConnection() {
        val root = temporaryFolder.newFolder()
        File(root, "index.html").writeText("entry")
        File(root, "module.js").writeText("export default 42")
        server.start(root, enableCrossOriginIsolation = true)

        Socket("127.0.0.1", server.actualPort).use { socket ->
            socket.soTimeout = 5_000
            val input = socket.getInputStream().bufferedReader()
            val output = socket.getOutputStream()
            output.write("GET /missing.css HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
            assertThat(readResponse(input).first).startsWith("HTTP/1.1 404")

            output.write("GET /dashboard HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
            val (entryHeaders, entryBody) = readResponse(input)
            assertThat(entryHeaders).contains("Cross-Origin-Opener-Policy: same-origin")
            assertThat(entryBody).isEqualTo("entry")

            output.write("GET /module.js HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n".toByteArray())
            val (assetHeaders, assetBody) = readResponse(input)
            assertThat(assetHeaders).contains("Connection: close")
            assertThat(assetBody).isEqualTo("export default 42")
            assertThat(input.read()).isEqualTo(-1)
        }
    }

    @Test
    fun unknownLengthStreamClosesConnectionAfterItsBody() {
        val site = LocalHttpServer.MemorySite(
            openFile = {
                LocalHttpServer.MemorySite.MemoryEntry(-1) { ByteArrayInputStream("unframed".toByteArray()) }
            },
            containsDirectory = { false }
        )
        server.start(temporaryFolder.newFolder(), memorySite = site)

        Socket("127.0.0.1", server.actualPort).use { socket ->
            socket.soTimeout = 5_000
            socket.getOutputStream().write("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
            val (headers, body) = readResponse(socket.getInputStream().bufferedReader())
            assertThat(headers).contains("Connection: close")
            assertThat(headers).doesNotContain("Content-Length:")
            assertThat(body).isEqualTo("unframed")
        }
    }

    @Test
    fun verifiesPackagedStreamEndBeforeSendingItsLastBytes() {
        val reachedEnd = AtomicBoolean()
        val stream = object : ByteArrayInputStream("unverified".toByteArray()) {
            override fun read(): Int {
                check(available() == 0)
                reachedEnd.set(true)
                throw IOException("Invalid stream authentication")
            }
        }
        val site = LocalHttpServer.MemorySite(
            openFile = { LocalHttpServer.MemorySite.MemoryEntry(10) { stream } },
            containsDirectory = { false }
        )
        server.start(temporaryFolder.newFolder(), memorySite = site)

        Socket("127.0.0.1", server.actualPort).use { socket ->
            socket.soTimeout = 5_000
            socket.getOutputStream().write("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
            assertThat(socket.getInputStream().bufferedReader().readText()).doesNotContain("unverified")
            assertThat(reachedEnd.get()).isTrue()
        }
    }

    @Test
    fun directResourcesRespectTheDocumentOriginAndHttpRange() {
        val content = "export default 21"
        val site = LocalHttpServer.MemorySite(
            openFile = { path ->
                if (path == "entry.mjs") LocalHttpServer.MemorySite.MemoryEntry(content.length.toLong()) {
                    ByteArrayInputStream(content.toByteArray())
                } else null
            },
            containsDirectory = { false },
            cacheControl = "no-cache"
        )
        val origin = server.start(temporaryFolder.newFolder(), memorySite = site)
        fun request(path: String, headers: Map<String, String> = emptyMap(), main: Boolean = false) =
            object : android.webkit.WebResourceRequest {
                override fun getUrl() = android.net.Uri.parse("$origin/$path")
                override fun isForMainFrame() = main
                override fun isRedirect() = false
                override fun hasGesture() = false
                override fun getMethod() = "GET"
                override fun getRequestHeaders() = headers
            }

        val response = checkNotNull(server.openDirectResource(request("entry.mjs"), "$origin/index.html"))
        assertThat(response.mimeType).isEqualTo("application/javascript")
        assertThat(response.data.use { it.readBytes().decodeToString() }).isEqualTo(content)
        assertThat(server.openDirectResource(request("entry.mjs"), "https://other.example/")).isNull()
        assertThat(server.openDirectResource(request("entry.mjs", mapOf("Range" to "bytes=0-1")), "$origin/")).isNull()
        assertThat(server.openDirectResource(request("entry.mjs", mapOf("If-None-Match" to "*")), "$origin/")).isNull()
        assertThat(server.openDirectResource(request("entry.mjs", main = true), "$origin/")).isNull()
    }

    @Test
    fun indexedResourcesSupportConditionalRequestsAndSeekWithoutOpeningWholeAsset() {
        val payload = "0123456789".toByteArray()
        var fullOpens = 0
        val seeks = mutableListOf<Long>()
        val site = LocalHttpServer.MemorySite(
            openFile = {
                LocalHttpServer.MemorySite.MemoryEntry(payload.size.toLong(), etag = "\"sha256-test\"", openAt = { offset ->
                    seeks.add(offset)
                    ByteArrayInputStream(payload.copyOfRange(offset.toInt(), payload.size))
                }) {
                    fullOpens++
                    ByteArrayInputStream(payload)
                }
            },
            containsDirectory = { false },
            cacheControl = "no-cache"
        )
        server.start(temporaryFolder.newFolder(), memorySite = site)

        Socket("127.0.0.1", server.actualPort).use { socket ->
            socket.soTimeout = 5_000
            val input = socket.getInputStream().bufferedReader()
            fun request(method: String, headers: String) {
                socket.getOutputStream().write("$method /index.wasm HTTP/1.1\r\nHost: localhost\r\n$headers\r\n".toByteArray())
            }

            request("HEAD", "Range: bytes=2-4\r\n")
            val head = readHeaders(input)
            assertThat(head).startsWith("HTTP/1.1 200")
            assertThat(head).contains("Content-Length: 10")
            assertThat(head).contains("Accept-Ranges: bytes")

            request("GET", "If-None-Match: W/\"sha256-test\"\r\n")
            assertThat(readHeaders(input)).startsWith("HTTP/1.1 304")

            request("GET", "Range: bytes=2-4\r\nIf-Range: \"sha256-test\"\r\n")
            val (rangeHeaders, rangeBody) = readResponse(input)
            assertThat(rangeHeaders).contains("Content-Range: bytes 2-4/10")
            assertThat(rangeHeaders).contains("Content-Type: application/wasm")
            assertThat(rangeBody).isEqualTo("234")

            request("GET", "Range: bytes=20-\r\n")
            assertThat(readResponse(input).first).contains("Content-Range: bytes */10")

            request("GET", "Range: bytes=2-4\r\nIf-Range: \"different\"\r\nConnection: close\r\n")
            assertThat(readResponse(input).second).isEqualTo("0123456789")
        }
        assertThat(fullOpens).isEqualTo(1)
        assertThat(seeks).containsExactly(2L)
    }

    private fun readHeaders(input: BufferedReader): String =
        generateSequence { input.readLine()?.takeUnless(String::isEmpty) }.joinToString("\n")

    private fun readResponse(input: BufferedReader): Pair<String, String> {
        val headers = generateSequence { input.readLine()?.takeUnless(String::isEmpty) }.toList()
        val length = headers.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt()
        val body = if (length != null) {
            CharArray(length) { input.read().also { check(it >= 0) }.toChar() }.concatToString()
        } else {
            input.readText()
        }
        return headers.joinToString("\n") to body
    }
}
