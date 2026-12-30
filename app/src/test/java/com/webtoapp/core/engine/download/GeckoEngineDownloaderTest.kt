package com.webtoapp.core.engine.download

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.EngineType
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile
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
    fun `download returns success immediately when abi already cached with same version`() = runBlocking<Unit> {
        val abi = fileManager.getDevicePrimaryAbi()
        downloader.installArchive(archive(abi, 1), abi, "cached-version")

        val success = downloader.download(abi = abi, version = "cached-version")

        assertThat(success).isTrue()
        assertThat(downloader.downloadState.value).isEqualTo(DownloadState.Completed)
    }

    @Test
    fun `download fails fast for unsupported abi`() = runBlocking<Unit> {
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
    fun `adding an architecture preserves the first architecture and shared resources`() = runBlocking<Unit> {
        val type = EngineType.GECKOVIEW
        downloader.installArchive(archive("arm64-v8a", 1), "arm64-v8a", "1")
        downloader.installArchive(archive("x86", 2), "x86", "1")

        assertThat(fileManager.listEngineNativeLibs(type).keys).containsExactly("arm64-v8a", "x86")
        val omni = fileManager.getOmniJaFile(type)
        assertThat(GeckoOmni.installed(omni)).containsExactly("arm64-v8a", "x86")
        ZipFile(omni).use { zip ->
            for ((abi, marker) in listOf("arm64-v8a" to 1, "x86" to 2)) {
                for (name in GeckoOmni.preferences(abi)) {
                    assertThat(zip.getInputStream(zip.getEntry(name)).use { it.read() }).isEqualTo(marker)
                }
            }
            assertThat(zip.entries().asSequence().count { it.name == "shared.js" }).isEqualTo(1)
        }
        assertThat(fileManager.getDownloadTime(type)).isNotNull()
    }

    @Test
    fun `incomplete upgrade preserves the previous installation`() = runBlocking<Unit> {
        val type = EngineType.GECKOVIEW
        val abi = "arm64-v8a"
        downloader.installArchive(archive(abi, 1), abi, "1")
        val error = runCatching {
            downloader.installArchive(archive(abi, 2, complete = false), abi, "2")
        }.exceptionOrNull()

        assertThat(error).isInstanceOf(IOException::class.java)
        assertThat(fileManager.getDownloadedVersion(type)).isEqualTo("1")
        assertThat(fileManager.isAbiDownloaded(type, abi)).isTrue()
        assertThat(File(fileManager.getAbiDir(type, abi), "libxul.so").readBytes()).isEqualTo(byteArrayOf(1))
        assertThat(GeckoOmni.installed(fileManager.getOmniJaFile(type))).containsExactly("arm64-v8a")
    }

    @Test
    fun `wrong architecture resources never replace working cache`() = runBlocking<Unit> {
        val type = EngineType.GECKOVIEW
        downloader.installArchive(archive("arm64-v8a", 1), "arm64-v8a", "1")
        val before = fileManager.getOmniJaFile(type).readBytes()
        val failure = runCatching {
            val invalid = geckoArchive(context.cacheDir, "x86", 2, resourceAbi = "arm64-v8a")
            downloader.installArchive(invalid, "x86", "1")
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(IOException::class.java)
        assertThat(fileManager.getOmniJaFile(type).readBytes()).isEqualTo(before)
        assertThat(fileManager.isAbiDownloaded(type, "x86")).isFalse()
    }

    @Test
    fun `legacy Mozilla directory precedes local entries and merges without dropping another abi`() = runBlocking<Unit> {
        val type = EngineType.GECKOVIEW
        val abi = "armeabi-v7a"
        val raw = geckoPrefs(abi, 1)
        val original = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val directory = original.getInt(raw.size - 6)
        val start = 4 + raw.size - directory
        val optimized = ByteBuffer.allocate(raw.size + 26).order(ByteOrder.LITTLE_ENDIAN)
        optimized.putInt(start).put(raw, directory, raw.size - directory).put(raw, 0, directory)
        var offset = 4
        while (optimized.getInt(offset) == 0x02014b50) {
            optimized.putInt(offset + 42, start + optimized.getInt(offset + 42))
            offset += 46 + optimized.getShort(offset + 28) + optimized.getShort(offset + 30) + optimized.getShort(offset + 32)
        }
        optimized.putInt(offset + 16, 4)
        optimized.put(optimized.array(), offset, 22)
        val legacy = fileManager.getOmniJaFile(type)
        legacy.writeBytes(optimized.array())
        fileManager.setDownloadedVersion(type, GeckoEngineDownloader.DEFAULT_VERSION)
        assertThat(GeckoOmni.installed(legacy)).containsExactly(abi)
        downloader.migrateLegacyOmni()
        assertThat(GeckoOmni.optimized(legacy)).isFalse()
        assertThat(GeckoOmni.installed(legacy)).containsExactly(abi)
        downloader.installArchive(archive("arm64-v8a", 2), "arm64-v8a", GeckoEngineDownloader.DEFAULT_VERSION)
        assertThat(GeckoOmni.packaged(legacy.inputStream())).containsExactly(abi, "arm64-v8a")
    }

    @Test
    fun `a new release never inherits other architecture preferences or libraries`() = runBlocking<Unit> {
        val type = EngineType.GECKOVIEW
        downloader.installArchive(archive("arm64-v8a", 1), "arm64-v8a", "1")
        downloader.installArchive(archive("x86", 2), "x86", "2")
        assertThat(GeckoOmni.installed(fileManager.getOmniJaFile(type))).containsExactly("x86")
        assertThat(fileManager.listEngineNativeLibs(type).keys).containsExactly("x86")
    }

    private fun archive(abi: String, marker: Int, complete: Boolean = true) =
        geckoArchive(context.cacheDir, abi, marker, complete)
}
