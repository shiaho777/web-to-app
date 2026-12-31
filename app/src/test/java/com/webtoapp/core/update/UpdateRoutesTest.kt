package com.webtoapp.core.update

import com.google.common.truth.Truth.assertThat
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UpdateRoutesTest {
    @get:Rule val folder = TemporaryFolder()

    private val mirror = "https://v6.gh-proxy.org/"
    private val api = "https://api.github.com/repos/shiaho777/web-to-app/releases"
    private val apk = "https://github.com/shiaho777/web-to-app/releases/download/v3.0.0/web-to-app-3.0.0.apk"
    private val release = """{"tag_name":"v3.0.0","assets":[{"name":"app.apk","browser_download_url":"$apk"}]}"""
    private val current = UpdateChecker.Version(2, 0, 0)
    private val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun `latest release uses only GitHub on success and keeps the official asset URL`() = runBlocking<Unit> {
        val calls = mutableListOf<String>()
        val result = UpdateChecker.fetchLatestRelease(current) {
            calls += it
            release.replace(apk, "$mirror$apk")
        }
        assertThat(calls).containsExactly("$api/latest")
        assertThat((result as UpdateChecker.Result.UpdateAvailable).info.downloadUrl).isEqualTo(apk)
    }

    @Test
    fun `invalid responses and untrusted asset URLs retry only through the mirror`() = runBlocking<Unit> {
        for (bad in listOf("<html>blocked</html>", """{"message":"rate limited"}""", release.replace(apk, "https://other.example/$apk"))) {
            val calls = mutableListOf<String>()
            val result = UpdateChecker.fetchLatestRelease(current) {
                calls += it
                if (calls.size == 1) bad else release
            }
            assertThat(calls).containsExactly("$api/latest", "$mirror$api/latest").inOrder()
            assertThat(result).isInstanceOf(UpdateChecker.Result.UpdateAvailable::class.java)
        }
    }

    @Test
    fun `release history preserves query and notes-only releases on fallback`() = runBlocking<Unit> {
        val calls = mutableListOf<String>()
        val history = UpdateChecker.fetchReleaseHistory {
            calls += it
            if (calls.size == 1) throw IOException("timeout")
            """[{"tag_name":"v2.0.0","body":"notes"},$release]"""
        }
        assertThat(calls).containsExactly("$api?per_page=100", "$mirror$api?per_page=100").inOrder()
        assertThat(history.first().downloadUrl).isEqualTo(apk)
        assertThat(history.last().downloadUrl).isNull()
    }

    @Test
    fun `cancellation never starts a second request`() = runBlocking<Unit> {
        val calls = mutableListOf<String>()
        val failure = runCatching {
            UpdateChecker.fetchReleaseHistory {
                calls += it
                throw CancellationException()
            }
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(CancellationException::class.java)
        assertThat(calls).containsExactly("$api?per_page=100")
    }

    @Test
    fun `valid GitHub download never contacts the mirror`() = runBlocking<Unit> {
        val target = folder.newFile()
        val calls = mutableListOf<String>()
        val client = client {
            calls += it.url.toString()
            200 to "abc"
        }
        ApkUpdateInstaller.downloadToFile(apk, target, digest, client) {}
        assertThat(calls).containsExactly(apk)
        assertThat(target.readText()).isEqualTo("abc")
    }

    @Test
    fun `bad checksum discards GitHub bytes before mirror download`() = runBlocking<Unit> {
        val target = folder.newFile()
        val calls = mutableListOf<String>()
        val client = client {
            calls += it.url.toString()
            assertThat(it.header("Range")).isNull()
            200 to if (calls.size == 1) "bad" else "abc"
        }
        ApkUpdateInstaller.downloadToFile(apk, target, digest, client) {}
        assertThat(calls).containsExactly(apk, "$mirror$apk").inOrder()
        assertThat(target.readText()).isEqualTo("abc")
    }

    @Test
    fun `missing release checksum still requires an APK container`() = runBlocking<Unit> {
        val target = folder.newFile().apply { writeText("previous") }
        val failure = runCatching {
            ApkUpdateInstaller.downloadToFile(apk, target, null, client { 200 to "<html>rate limit</html>" }) {}
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(java.io.IOException::class.java)
        assertThat(target.readText()).isEqualTo("previous")
    }

    @Test
    fun `mirror resumes the partial APK when GitHub fails`() = runBlocking<Unit> {
        val target = folder.newFile()
        java.io.File(target.path + ".part").writeText("a")
        val calls = mutableListOf<String>()
        val client = client {
            calls += it.url.toString()
            assertThat(it.header("Range")).isEqualTo("bytes=1-")
            if (calls.size == 1) 503 to "unavailable" else 206 to "bc"
        }
        ApkUpdateInstaller.downloadToFile(apk, target, digest, client) {}
        assertThat(calls).containsExactly(apk, "$mirror$apk").inOrder()
        assertThat(target.readText()).isEqualTo("abc")
    }

    @Test
    fun `both routes failing ends the download without a third request`() = runBlocking<Unit> {
        val calls = mutableListOf<String>()
        val client = client {
            calls += it.url.toString()
            503 to "unavailable"
        }
        val failure = runCatching {
            ApkUpdateInstaller.downloadToFile(apk, folder.newFile(), digest, client) {}
        }.exceptionOrNull()
        assertThat(failure).hasMessageThat().contains("503")
        assertThat(calls).containsExactly(apk, "$mirror$apk").inOrder()
    }

    @Test
    fun `slow direct transfer resumes on the mirror and allows a slow finish`() = runBlocking<Unit> {
        val target = folder.newFile()
        val calls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            calls += request.url.toString()
            val direct = calls.size == 1
            if (!direct) assertThat(request.header("Range")).isEqualTo("bytes=2-")
            val data = if (direct) "abcdef" else "cdef"
            val source = object : ForwardingSource(Buffer().writeUtf8(data)) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    ShadowSystemClock.advanceBy(Duration.ofSeconds(11))
                    return super.read(sink, minOf(1L, byteCount))
                }
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(if (direct) 200 else 206)
                .apply { if (!direct) header("Content-Range", "bytes 2-5/6") }
                .message("test")
                .body(source.buffer().asResponseBody(contentLength = data.length.toLong()))
                .build()
        }.build()
        ApkUpdateInstaller.downloadToFile(apk, target, "bef57ec7f53a6d40beb640a780a639c83bc29ac8a9816f1fc6c5c6dcd93c4721", client) {}
        assertThat(calls).containsExactly(apk, "$mirror$apk").inOrder()
        assertThat(target.readText()).isEqualTo("abcdef")
    }

    private fun client(reply: (Request) -> Pair<Int, String>) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val (code, body) = reply(chain.request())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .apply { if (code == 206) header("Content-Range", "bytes 1-2/3") }
                .message("test")
                .body(body.toResponseBody())
                .build()
        }.build()
}
