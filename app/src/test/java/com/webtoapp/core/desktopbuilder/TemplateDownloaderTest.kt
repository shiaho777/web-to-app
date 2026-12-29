package com.webtoapp.core.desktopbuilder

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.toByteString
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TemplateDownloaderTest {
    private val routes = templateRoutes("v3.0.0", DesktopTarget.LINUX_X64, true)
    private val data = "template".toByteArray()
    private val digest = data.toByteString().sha256().hex()
    private val calls = CopyOnWriteArrayList<Call>()

    private fun download(reply: (Int) -> ByteArray): TemplateDownloader {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls.add(chain.call())
            val bytes = reply(calls.size)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .message("response").code(if (bytes.isEmpty()) 503 else 200)
                .body(bytes.toResponseBody()).build()
        }.build()
        return TemplateDownloader(client, firstByteMs = 300)
    }

    @Test
    fun mirrorPreferenceChangesPriorityWithoutLosingDirectOrVersionPins() {
        val global = templateRoutes("v3.0.0", DesktopTarget.LINUX_X64, false)
        assertThat(global.first().host).isEqualTo("github.com")
        assertThat(routes.first().host).isEqualTo("v6.gh-proxy.org")
        assertThat(routes).containsExactlyElementsIn(global)
        assertThat(routes.map { it.host }.distinct()).hasSize(4)
        assertThat(routes.all { it.isHttps && it.encodedPath.endsWith("LINUX_X64.gz") && "v3.0.0" in it.encodedPath }).isTrue()
    }

    @Test
    fun badStatusTruncationAndSameLengthCorruptionSwitchRoutes() = runBlocking<Unit> {
        val progress = mutableListOf<TemplateProgress>()
        val result = download {
            when (it) {
                1 -> byteArrayOf()
                2 -> data.copyOf(2)
                3 -> ByteArray(data.size)
                else -> data
            }
        }.fetch(routes, data.size, digest) { progress.add(it) }
        assertThat(result).isEqualTo(data)
        assertThat(calls.map { it.request().url }).containsExactlyElementsIn(routes).inOrder()
        assertThat(progress.filter { it.percent == 100 }.map { it.attempt }).containsExactly(4)
    }

    @Test
    fun noFirstByteCancelsStalledCallBeforeNextRoute() = runBlocking<Unit> {
        val latch = CountDownLatch(1)
        try {
            val result = download {
                if (it == 1) latch.await(4, TimeUnit.SECONDS)
                data
            }.fetch(routes, data.size, digest) {}
            assertThat(calls).hasSize(2)
            assertThat(calls.first().isCanceled()).isTrue()
            assertThat(result).isEqualTo(data)
        } finally {
            latch.countDown()
        }
    }

    @Test
    fun cancellationDoesNotTryAnotherHost() = runBlocking<Unit> {
        val started = CompletableDeferred<Unit>()
        val latch = CountDownLatch(1)
        val client = download {
            started.complete(Unit)
            latch.await(4, TimeUnit.SECONDS)
            data
        }
        try {
            val job = launch { client.fetch(routes, data.size, digest) {} }
            started.await()
            job.cancelAndJoin()
            assertThat(calls).hasSize(1)
            assertThat(calls.single().isCanceled()).isTrue()
        } finally {
            latch.countDown()
        }
    }

    @Test
    fun noVerifiedResponseProducesNoUsableBytes() = runBlocking<Unit> {
        val failure = runCatching {
            download { data + 1.toByte() }.fetch(routes, data.size, digest) {}
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(TemplateDownloadFailure::class.java)
        assertThat(calls).hasSize(routes.size)
    }
}
