package com.webtoapp.core.download

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.encodeUtf8
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtifactDownloadTest {
    @get:Rule val folder = TemporaryFolder()
    private val urls = listOf("https://origin.test/a", "https://mirror.test/a")
    private val digest = "abcdef".encodeUtf8().sha256().hex()
    private val target get() = File(folder.root, "runtime")
    private val partial get() = File(folder.root, "runtime.part")
    private val calls = CopyOnWriteArrayList<Request>()

    private fun client(reply: (Request) -> Response) = OkHttpClient.Builder().addInterceptor {
        val request = it.request()
        calls.add(request)
        assertThat(request.header("Accept-Encoding")).isEqualTo("identity")
        reply(request)
    }.build()

    private fun Request.reply(code: Int, data: String, range: String? = null, tag: String? = null) =
        Response.Builder().request(this).protocol(Protocol.HTTP_1_1).code(code).message("test")
            .apply {
                if (range != null) header("Content-Range", range)
                if (tag != null) header("ETag", tag)
            }.body(data.toResponseBody()).build()

    @Test
    fun interruptedReadResumesAcrossConnections() = runBlocking<Unit> {
        val requests = CopyOnWriteArrayList<String>()
        ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5000
            val sender = thread(isDaemon = true) {
                repeat(2) { index ->
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().bufferedReader()
                        requests.add(generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.joinToString())
                        val response = if (index == 0) "200 OK\r\nContent-Length: 6\r\nConnection: close\r\n\r\nabc"
                            else "206 Partial Content\r\nContent-Length: 3\r\nContent-Range: bytes 3-5/6\r\nConnection: close\r\n\r\ndef"
                        socket.getOutputStream().write("HTTP/1.1 $response".toByteArray())
                    }
                }
            }
            val url = "http://127.0.0.1:${server.localPort}/artifact"
            ArtifactDownload.fetch(OkHttpClient(), listOf(url), target, digest, 6, backoffMs = 0)
            sender.join(5000)
            assertThat(requests.last()).contains("Range: bytes=3-")
            assertThat(target.readText()).isEqualTo("abcdef")
        }
    }

    @Test
    fun pinnedMirrorContinuesSeveralSegmentsAndPublishesOnlyAfterVerification() = runBlocking<Unit> {
        target.writeText("installed")
        partial.writeText("ab")
        val transport = client {
            assertThat(target.readText()).isEqualTo("installed")
            when (calls.size) {
                1 -> it.reply(503, "busy")
                2 -> it.reply(206, "cd", "bytes 2-3/6")
                else -> it.reply(206, "ef", "bytes 4-5/6")
            }
        }
        ArtifactDownload.fetch(transport, urls, target, digest, 6)
        assertThat(calls.map { it.url.host }).containsExactly("origin.test", "mirror.test", "mirror.test").inOrder()
        assertThat(calls.map { it.header("Range") }).containsExactly("bytes=2-", "bytes=2-", "bytes=4-").inOrder()
        assertThat(target.readText()).isEqualTo("abcdef")
        assertThat(partial.exists()).isFalse()
    }

    @Test
    fun wrongRangesAndStaleOffsetsRestartWithoutAppending() = runBlocking<Unit> {
        for (range in listOf(null, "bytes 1-4/6", "bytes 2-5/7", "bytes 2-4/6", "bytes 2-6/6", "bytes 2-5/*", "416")) {
            calls.clear()
            partial.writeText("ab")
            val transport = client {
                if (calls.size == 1) it.reply(if (range == "416") 416 else 206, "cdef", range)
                else it.reply(200, "abcdef")
            }
            ArtifactDownload.fetch(transport, urls, target, digest, 6)
            assertThat(calls.map { it.header("Range") }).containsExactly("bytes=2-", null).inOrder()
            assertThat(target.readText()).isEqualTo("abcdef")
        }
    }

    @Test
    fun rangeIgnoredReplacesPrefixAndWrongHashCannotReplaceInstalledFile() = runBlocking<Unit> {
        partial.writeText("zz")
        ArtifactDownload.fetch(client { it.reply(200, "abcdef") }, urls, target, digest)
        assertThat(target.readText()).isEqualTo("abcdef")
        val failure = runCatching {
            ArtifactDownload.fetch(client { it.reply(200, "xxxxxx") }, urls, target, digest, attempts = 1)
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(ArtifactDownload.Corrupt::class.java)
        assertThat(target.readText()).isEqualTo("abcdef")
        assertThat(partial.exists()).isFalse()
    }

    @Test
    fun unpinnedResumeRequiresSameSourceAndStrongValidatorAcrossInvocations() = runBlocking<Unit> {
        for (tag in listOf("\"stable\"", "W/\"weak\"", null)) {
            calls.clear()
            val first = client { it.reply(200, "abc", tag = tag) }
            val failure = runCatching {
                ArtifactDownload.fetch(first, urls.take(1), target, attempts = 1) {
                    if (it.received > 0) throw IOException("interrupted")
                }
            }.exceptionOrNull()
            assertThat(failure).isInstanceOf(IOException::class.java)
            val next = client {
                if (calls.size == 2) {
                    assertThat(it.header("If-Range")).isEqualTo(tag?.takeIf { value -> value.startsWith('"') })
                    it.reply(503, "busy")
                } else {
                    assertThat(it.header("Range")).isNull()
                    it.reply(200, "new")
                }
            }
            ArtifactDownload.fetch(next, urls, target)
            assertThat(target.readText()).isEqualTo("new")
        }
    }

    @Test
    fun validatorsPreventCombiningRevisionsEvenOnTheSameHost() = runBlocking<Unit> {
        val transport = client {
            when (calls.size) {
                1 -> it.reply(206, "abc", "bytes 0-2/6", "\"v1\"")
                2 -> {
                    assertThat(it.header("If-Range")).isEqualTo("\"v1\"")
                    it.reply(206, "xyz", "bytes 3-5/6", "\"v2\"")
                }
                else -> it.reply(200, "newxyz", tag = "\"v2\"")
            }
        }
        ArtifactDownload.fetch(transport, urls, target)
        assertThat(calls.map { it.header("Range") }).containsExactly(null, "bytes=3-", null).inOrder()
        assertThat(target.readText()).isEqualTo("newxyz")
    }

    @Test
    fun completedPartialIsVerifiedOfflineAndOversizeResponseCannotReplaceIt() = runBlocking<Unit> {
        partial.writeText("abcdef")
        val transport = client { it.reply(200, "more than six bytes") }
        ArtifactDownload.fetch(transport, urls, target, digest, size = 6)
        assertThat(calls).isEmpty()
        val error = runCatching {
            ArtifactDownload.fetch(transport, urls, target, limit = 6, attempts = 1)
        }.exceptionOrNull()
        assertThat(error).isInstanceOf(ArtifactDownload.Corrupt::class.java)
        assertThat(target.readText()).isEqualTo("abcdef")
    }

    @Test
    fun exhaustedRetriesPreserveOnlyRecoverableBytes() = runBlocking<Unit> {
        val transport = client {
            if (it.url.host == "origin.test") it.reply(404, "missing") else it.reply(503, "busy")
        }
        partial.writeText("abc")
        val error = runCatching {
            ArtifactDownload.fetch(transport, urls, target, digest, attempts = 3, backoffMs = 0)
        }.exceptionOrNull()
        assertThat(error).hasMessageThat().contains("503")
        assertThat(calls.map { it.url.host }).containsExactly("origin.test", "mirror.test", "mirror.test", "mirror.test")
        assertThat(partial.readText()).isEqualTo("abc")
        assertThat(target.exists()).isFalse()
    }

    @Test
    fun cancellationAbortsBlockedReadWithoutMirrorAndKeepsCheckpoint() = runBlocking<Unit> {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val ready = CompletableDeferred<Unit>()
            val sender = thread(isDaemon = true) {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val input = socket.getInputStream().bufferedReader()
                    while (!input.readLine().isNullOrEmpty()) Unit
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 6\r\n\r\nabc".toByteArray())
                    runCatching { input.read() }
                }
            }
            val url = "http://127.0.0.1:${server.localPort}/cancel"
            val task = launch {
                ArtifactDownload.fetch(OkHttpClient(), listOf(url, urls.last()), target, digest, 6,
                    onCall = { calls.add(it.request()) }) {
                    if (it.received == 3L) ready.complete(Unit)
                }
            }
            withTimeout(5000) { ready.await() }
            withTimeout(2000) { task.cancelAndJoin() }
            sender.join(1000)
            assertThat(calls).hasSize(1)
            assertThat(partial.readText()).isEqualTo("abc")
            assertThat(target.exists()).isFalse()
        }
    }
}
