package com.webtoapp.core.apkbuilder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.engine.EngineViewFactory
import com.webtoapp.core.engine.GeckoRuntimeProvisioner
import com.webtoapp.core.engine.download.EngineFileManager
import com.webtoapp.core.engine.download.GeckoEngineDownloader
import com.webtoapp.core.engine.download.GeckoOmni
import com.webtoapp.core.engine.download.geckoArchive
import com.webtoapp.core.engine.download.geckoPrefs
import com.webtoapp.core.playstore.aab.AabExporter
import com.webtoapp.data.model.ApkArchitecture
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class GeckoExportTest {
    private val type = EngineType.GECKOVIEW
    private val abis = GeckoEngineDownloader.SUPPORTED_ABIS
    private val version = GeckoEngineDownloader.DEFAULT_VERSION

    @Test
    fun `partial cache cannot satisfy a universal or a different target`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = EngineFileManager(context)
        val downloader = GeckoEngineDownloader(context, files)
        val abi = "armeabi-v7a"
        downloader.installArchive(geckoArchive(context.cacheDir, abi, 1), abi, version)
        assertThat(GeckoExport.resolve(context, listOf(abi)).nativeLibs.keys).containsExactly(abi)
        for (filters in listOf(emptyList(), abis, listOf("arm64-v8a"))) {
            val error = runCatching { GeckoExport.resolve(context, filters) }.exceptionOrNull()
            assertThat(error).isInstanceOf(IOException::class.java)
            assertThat(error).hasMessageThat().contains("arm64-v8a")
        }
    }

    @Test
    fun `export installs only missing targets and resumes after a failed download`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = EngineFileManager(context)
        val downloader = GeckoEngineDownloader(context, files)
        val requested = mutableListOf<String>()
        suspend fun install(abi: String) {
            requested.add(abi)
            downloader.installArchive(geckoArchive(context.cacheDir, abi, 1), abi, version)
        }
        val targets = ApkArchitecture.ARM64.abiFilters
        val failure = runCatching {
            GeckoExport.installMissing(files, targets) { abi ->
                if (abi == targets.last()) throw IOException(abi)
                install(abi)
            }
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(IOException::class.java)
        GeckoExport.installMissing(files, targets, ::install)
        assertThat(requested).containsExactlyElementsIn(targets)
        GeckoExport.installMissing(files, emptyList(), ::install)
        assertThat(requested).containsExactlyElementsIn(abis)
        for (mode in ApkArchitecture.entries) {
            assertThat(GeckoExport.resolve(context, mode.abiFilters).nativeLibs.keys).containsExactlyElementsIn(mode.abiFilters)
        }
    }

    @Test
    fun `verification checks shell architectures and the nested preferences even on cache hits`() {
        val apk = File.createTempFile("gecko", ".apk")
        val arm = "armeabi-v7a"
        val arm64 = "arm64-v8a"
        val config = ApkConfig(meta = MetaBlock(
            appName = "TV", packageName = "org.example.tv", targetUrl = "https://example.org",
            appType = "WEB", engineType = type.name
        ))
        fun verify(abi: String, extra: Boolean = false): ApkArtifactVerificationResult {
            ZipOutputStream(apk.outputStream()).use { out ->
                fun add(name: String, bytes: ByteArray = byteArrayOf(1)) {
                    out.putNextEntry(ZipEntry(name))
                    out.write(bytes)
                    out.closeEntry()
                }
                add(ApkTemplate.CONFIG_PATH)
                add("assets/omni.ja", geckoPrefs(abi, 1))
                for (name in EngineFileManager.requiredGeckoLibraries) add("lib/$arm/$name")
                if (extra) add("lib/$arm64/libshell.so")
            }
            return ApkArtifactVerifier.verify(ApkArtifactVerificationRequest(apk, config, false, abiFilters = listOf(arm)))
        }
        assertThat(verify(arm).passed).isTrue()
        assertThat(verify(arm64).issues.single().message).contains(arm)
        assertThat(verify(arm, true).issues.map { it.path }).contains("lib/$arm64/libmozglue.so")
        apk.delete()
    }

    @Test
    fun `real Mozilla archives migrate from stale TV preferences and survive APK and AAB export`() = runBlocking {
        val path = System.getenv("WTA_GECKO_FIXTURES")
        assumeTrue(!path.isNullOrBlank())
        val dir = File(requireNotNull(path))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = EngineFileManager(context)
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val abi = request.url.pathSegments.last().removePrefix("geckoview-").removeSuffix("-$version.aar")
            val file = File(dir, "$abi.aar")
            val direct = request.url.host == "maven.mozilla.org"
            val offset = if (direct) 0L else 65536L
            requests.add(abi)
            assertThat(request.header("Range")).isEqualTo(if (direct) null else "bytes=$offset-")
            val source = if (direct) {
                okio.Buffer().write(file.inputStream().use { it.readNBytes(65536) })
            } else {
                file.source().buffer().apply { skip(offset) }
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("fixture")
                .code(if (direct) 200 else 206)
                .apply { if (!direct) header("Content-Range", "bytes $offset-${file.length() - 1}/${file.length()}") }
                .body(source.asResponseBody(contentLength = file.length() - offset)).build()
        }.build()
        val downloader = GeckoEngineDownloader(context, files, client)
        for (abi in abis) assertThat(downloader.download(abi)).isTrue()
        assertThat(requests).containsExactlyElementsIn(abis.flatMap { listOf(it, it) }).inOrder()
        val omni = files.getOmniJaFile(type)
        ZipFile(File(dir, "armeabi-v7a.aar")).use { archive ->
            archive.getInputStream(archive.getEntry("assets/omni.ja")).use { input ->
                omni.outputStream().use { input.copyTo(it) }
            }
        }
        assertThat(GeckoOmni.installed(omni)).containsExactly("armeabi-v7a")
        GeckoExport.ensure(context, abis) { _, message -> error(message) }
        assertThat(GeckoOmni.installed(omni)).containsExactlyElementsIn(abis)
        val app = WebApp(
            name = "Gecko TV", url = "https://example.org",
            apkExportConfig = ApkExportConfig(customPackageName = "org.example.geckotv", engineType = type.name, androidTvMode = true, loggingEnabled = true)
        )
        assertThat(EngineViewFactory.resolveEngineType(type.name, app.webViewConfig, context)).isEqualTo(type)
        val builder = ApkBuilder(context)
        fun checkArchive(file: File, prefix: String, native: Boolean = true) {
            ZipFile(file).use { zip ->
                val entry = checkNotNull(zip.getEntry("${prefix}assets/omni.ja"))
                assertThat(GeckoOmni.packaged(zip.getInputStream(entry))).containsExactlyElementsIn(abis)
                if (native) for (abi in abis) for (name in EngineFileManager.requiredGeckoLibraries) {
                    assertThat(zip.getEntry("${prefix}lib/$abi/$name").size).isGreaterThan(0L)
                }
            }
        }
        val apk = File(dir, "gecko.apk")
        for (mode in listOf("FULL", "REUSE_UNSIGNED", "CONTENT_OVERLAY")) {
            val project = if (mode == "CONTENT_OVERLAY") app.copy(url = "https://example.org/?check=overlay") else app
            val result = builder.buildApk(project) { _, _ -> }
            check(result is BuildResult.Success) { result.toString() }
            result.apkFile.copyTo(apk, overwrite = true)
            checkArchive(apk, "")
            assertThat(result.buildMode).isEqualTo(mode)
        }
        checkArchive(checkNotNull(GeckoRuntimeProvisioner.ensureOmniContainer(omni, apk)), "", false)
        val aab = AabExporter(context).export(apk, File(dir, "gecko.aab"), targetSdkOverride = 36)
        checkArchive(aab.signedAab, "base/")
    }
}
