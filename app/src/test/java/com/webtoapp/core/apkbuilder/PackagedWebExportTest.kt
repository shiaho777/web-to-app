package com.webtoapp.core.apkbuilder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.StartupAssetIndex
import com.webtoapp.core.shell.extractAssetsRecursive
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.PortConflictMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.shell.InstalledWebAssets
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class PackagedWebExportTest {
    @Test
    fun plaintextExportsMatchTheirIndexAndEncryptedEntriesHaveNoPublicValidator() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue(context.assets.list("template").orEmpty().contains("webview_shell.apk"))
        val page = File(context.cacheDir, "测试-修复.html").apply {
            writeText("<!doctype html><meta name=viewport content='width=device-width'><h1>Original page</h1>" + " ".repeat(1500))
        }
        for (encrypted in listOf(false, true)) {
            val app = WebApp(
                name = "Packaged web test", url = "", appType = AppType.HTML,
                htmlConfig = HtmlConfig(
                    entryFile = page.name,
                    files = listOf(HtmlFile(page.name, page.absolutePath, HtmlFileType.HTML)),
                    loadMode = HtmlLoadMode.LOCAL_HTTP, port = 17773, portConflictMode = PortConflictMode.ALERT
                ),
                apkExportConfig = ApkExportConfig(
                    customPackageName = "org.example.packagedweb.e$encrypted",
                    encryptionConfig = ApkEncryptionConfig(enabled = encrypted, keyMode = "EMBEDDED")
                )
            )
            val result = ApkBuilder(context).buildApk(app, forceFullRebuild = true) { _, _ -> }
            assertThat(result).isInstanceOf(BuildResult.Success::class.java)
            val apk = (result as BuildResult.Success).apkFile
            ZipFile(apk).use { zip ->
                val index = zip.getEntry("assets/${StartupAssetIndex.path("html")}")
                val entry = zip.getInputStream(index).use(StartupAssetIndex::read).single()
                assertThat(entry.encrypted).isEqualTo(encrypted)
                if (encrypted) {
                    assertThat(entry.path).isEqualTo(page.name + ".enc")
                    assertThat(entry.sha256).isNull()
                    assertThat(zip.getEntry("assets/html/${page.name}")).isNull()
                } else {
                    assertThat(entry.sha256).isNotNull()
                    InstalledWebAssets(listOf(apk.absolutePath)).use { site ->
                        assertThat(site.resolve("html", entry)).isSameInstanceAs(entry)
                    }
                }
            }
            val packaged = context.withProjectAssets(apk)
            for (useIndex in listOf(true, false)) {
                val directory = File(context.cacheDir, "web-$encrypted-$useIndex")
                directory.deleteRecursively()
                extractAssetsRecursive(packaged, "html", directory, useIndex)
                assertThat(File(directory, page.name).readText()).contains("Original page")
            }
            val outDir = File(System.getProperty("wta.demoOutDir") ?: "build/outputs/demo")
            outDir.mkdirs()
            apk.copyTo(File(outDir, "PackagedWeb-$encrypted.apk"), overwrite = true)
        }
    }
}
