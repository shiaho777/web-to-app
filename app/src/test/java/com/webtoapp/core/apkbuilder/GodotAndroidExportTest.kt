package com.webtoapp.core.apkbuilder

import android.app.Application
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.GsonProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class)
class GodotAndroidExportTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun `Godot runtime and minimum SDK reach the export configuration`() {
        val project = WebApp(name = "Game", url = "", appType = AppType.FRONTEND)
        val native = project.copy(apkExportConfig = ApkExportConfig(engineType = GodotAndroidRuntime.engineType))
            .toApkConfig("com.example.game")
        assertEquals(24, native.minSdkOverride)
        val shell = GsonProvider.gson.fromJson(ApkConfigJsonFactory.toShellConfigJson(native), ShellConfig::class.java)
        assertEquals(GodotAndroidRuntime.engineType, shell.engineType)
        assertEquals("SYSTEM_WEBVIEW", project.toApkConfig("com.example.web").engineType)
    }

    @Test
    fun `rejects truncated and newer Godot package headers`() {
        val pack = temporaryFolder.newFile(GodotAndroidRuntime.packName)
        fun header(patch: Int) = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x43504447).putInt(4).putInt(4).putInt(7).putInt(patch).array()

        pack.writeBytes(header(1).copyOf(16))
        assertFalse(GodotAndroidExport.packMatchesRuntime(pack))
        pack.writeBytes(header(2))
        assertFalse(GodotAndroidExport.packMatchesRuntime(pack))
        pack.writeBytes(header(1))
        assertTrue(GodotAndroidExport.packMatchesRuntime(pack))
    }

    @Test
    fun `Web and Godot APK verification use the assets of their selected runtime`() {
        val projectDir = temporaryFolder.newFolder()
        projectDir.resolve("index.html").writeText("web")
        projectDir.resolve(GodotAndroidRuntime.packName).writeText("android pack")
        val config = WebApp(name = "Game", url = "", appType = AppType.FRONTEND).toApkConfig("com.example.game")
        val webApk = apkWith("assets/frontend_app/index.html")
        assertTrue(ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(webApk, config, false, frontendProjectDir = projectDir)
        ).passed)

        val native = config.copy(meta = config.meta.copy(engineType = GodotAndroidRuntime.engineType))
        assertFalse(ApkArtifactVerifier.verify(ApkArtifactVerificationRequest(webApk, native, false)).passed)
        val godotApk = apkWith(
            GodotAndroidExport.packEntry,
            GodotAndroidExport.noticeEntry,
            *GodotAndroidExport.runtimeEntries.toTypedArray()
        )
        assertTrue(ApkArtifactVerifier.verify(ApkArtifactVerificationRequest(godotApk, native, false)).passed)
    }

    private fun apkWith(vararg paths: String) = temporaryFolder.newFile().apply {
        ZipOutputStream(outputStream()).use { zip ->
            for (path in listOf(ApkTemplate.CONFIG_PATH) + paths) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(byteArrayOf(1))
                zip.closeEntry()
            }
        }
    }
}
