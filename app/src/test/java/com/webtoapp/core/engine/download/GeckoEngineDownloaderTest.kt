package com.webtoapp.core.engine.download

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.EngineType
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GeckoEngineDownloaderTest {

    @Rule @JvmField
    val koinRule = com.webtoapp.util.KoinCleanupRule()

    private lateinit var context: Context
    private lateinit var fileManager: EngineFileManager
    private lateinit var downloader: GeckoEngineDownloader

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        fileManager = EngineFileManager(context)
        downloader = GeckoEngineDownloader(context, fileManager)
        fileManager.deleteEngineFiles(EngineType.GECKOVIEW)
        context.getSharedPreferences("engine_manager", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        fileManager.deleteEngineFiles(EngineType.GECKOVIEW)
    }

    @Test
    fun `supported abi list includes expected architectures`() {
        assertThat(GeckoEngineDownloader.SUPPORTED_ABIS)
            .containsExactly("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    }

    @Test
    fun `getDownloadUrl builds maven path with artifact and version`() {
        val url = downloader.getDownloadUrl("arm64-v8a", "128.0.20240704121409")

        assertThat(url).contains("geckoview-arm64-v8a")
        assertThat(url).contains("128.0.20240704121409")
        assertThat(url).endsWith(".aar")
    }

    @Test
    fun `download returns success immediately when abi already cached with same version`() = runBlocking {
        val abi = fileManager.getDevicePrimaryAbi()
        val abiDir = fileManager.getAbiDir(EngineType.GECKOVIEW, abi)
        abiDir.mkdirs()
        File(abiDir, "libmozglue.so").writeBytes(byteArrayOf(1))
        File(abiDir, "libxul.so").writeBytes(byteArrayOf(1, 2, 3))

        fileManager.getOmniJaFile(EngineType.GECKOVIEW).writeBytes(byteArrayOf(4, 5, 6))
        fileManager.setDownloadedVersion(EngineType.GECKOVIEW, "cached-version")

        val success = downloader.download(abi = abi, version = "cached-version")

        assertThat(success).isTrue()
        assertThat(downloader.downloadState.value).isEqualTo(DownloadState.Completed)
    }

    @Test
    fun `download fails fast for unsupported abi`() = runBlocking {
        val success = downloader.download(abi = "mips", version = "1")

        assertThat(success).isFalse()
        val state = downloader.downloadState.value
        assertThat(state).isInstanceOf(DownloadState.Error::class.java)
        assertThat((state as DownloadState.Error).message).contains("Unsupported ABI")
    }

    @Test
    fun `resetState puts downloader back to idle`() {
        downloader.cancelDownload()
        downloader.resetState()

        assertThat(downloader.downloadState.value).isEqualTo(DownloadState.Idle)
    }

    @Test
    fun `adding an architecture preserves the first architecture and shared resources`() = runBlocking {
        val type = EngineType.GECKOVIEW
        downloader.installArchive(archive("arm64-v8a", 1), "arm64-v8a", "1")
        downloader.installArchive(archive("x86", 2), "x86", "1")

        assertThat(fileManager.listEngineNativeLibs(type).keys).containsExactly("arm64-v8a", "x86")
        assertThat(fileManager.getOmniJaFile(type).readBytes()).isEqualTo(byteArrayOf(1))
        assertThat(fileManager.getDownloadTime(type)).isNotNull()
    }

    @Test
    fun `incomplete upgrade preserves the previous installation`() = runBlocking {
        val type = EngineType.GECKOVIEW
        val abi = "arm64-v8a"
        downloader.installArchive(archive(abi, 1), abi, "1")
        val error = runCatching {
            downloader.installArchive(archive(abi, 2, complete = false), abi, "2")
        }.exceptionOrNull()

        assertThat(error).isInstanceOf(IOException::class.java)
        assertThat(fileManager.isEngineDownloaded(type, "1")).isTrue()
        assertThat(File(fileManager.getAbiDir(type, abi), "libxul.so").readBytes()).isEqualTo(byteArrayOf(1))
        assertThat(fileManager.getOmniJaFile(type).readBytes()).isEqualTo(byteArrayOf(1))
    }

    private fun archive(abi: String, marker: Int, complete: Boolean = true): File {
        val file = File.createTempFile("engine", ".aar", context.cacheDir)
        ZipOutputStream(file.outputStream()).use { output ->
            val entries = listOf("assets/omni.ja", "jni/$abi/libxul.so", "jni/$abi/libmozglue.so")
            for (entry in if (complete) entries else entries.dropLast(1)) {
                output.putNextEntry(ZipEntry(entry))
                output.write(marker)
                output.closeEntry()
            }
        }
        return file
    }
}
