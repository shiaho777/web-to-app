package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.crypto.AesCryptoEngine
import com.webtoapp.core.crypto.AssetEncryptor
import com.webtoapp.core.crypto.EncryptionConfig
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.GalleryItem
import com.webtoapp.data.model.GalleryItemType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.WebApp
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class BuildPerformanceTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `listed files and repeated project roots share reads only within a plan`() {
        val dir = File(context.cacheDir, "project").apply { mkdirs() }
        val asset = File(dir, "data").apply { writeText("hello") }
        val page = File(dir, "index.html").apply { writeText("page") }
        File(dir, ".git/config").apply {
            parentFile!!.mkdirs()
            writeText("ignored")
        }
        val reads = mutableListOf<File>()
        val digests = BuildFileDigests { file ->
            reads += file
            file.inputStream()
        }
        val hash = digests.fingerprint(asset.path)
        assertThat(digests.fingerprint(asset.path)).isEqualTo(hash)
        val tree = digests.tree(dir)
        assertThat(digests.tree(dir)).isEqualTo(tree)
        assertThat(reads).containsExactly(asset, page)
        assertThat(BuildFileDigests().tree(dir)).isEqualTo(tree)

        val timestamp = asset.lastModified()
        asset.writeText("world")
        assertThat(asset.setLastModified(timestamp)).isTrue()
        assertThat(BuildFileDigests().tree(dir)).isNotEqualTo(tree)
        asset.writeText("hello")
        assertThat(asset.renameTo(File(dir, "other"))).isTrue()
        assertThat(BuildFileDigests().tree(dir)).isNotEqualTo(tree)
    }

    @Test
    fun `encrypted plans never read the template or populate cache fingerprints`() {
        val cache = ApkBuildCache(context)
        val app = WebApp(name = "Protected", url = "https://example.org")
        val config = ApkConfig(MetaBlock(app.name, "org.example.protectedapp", app.url))
        for (force in listOf(false, true)) {
            val plan = cache.plan(
                app, config.packageName, config, File(context.cacheDir, "absent.apk"), true,
                emptyList(), emptyList(), null, null, emptyList(),
                htmlFiles = emptyList(), galleryItems = emptyList(), errorPageMediaPath = null,
                forceFullRebuild = force
            )
            assertThat(plan.mode).isEqualTo(IncrementalBuildMode.FULL)
            assertThat(plan.reason).isEqualTo(if (force) "forceFullRebuild" else "encryptionEnabled")
            assertThat(plan.cachedUnsigned).isNull()
            assertThat(plan.identityFingerprint).isEmpty()
            assertThat(plan.contentFingerprint).isEmpty()
            assertThat(plan.shellTemplateId).isEmpty()
        }
    }

    @Test
    fun `large gallery entries keep compression modes and decrypt to the source bytes`() {
        val builder = ApkBuilder(context)
        val plain = ByteArray(2 * 1024 * 1024 + 17) { (it % 251).toByte() }
        val file = File(context.cacheDir, "photo.png").apply { writeBytes(plain) }
        val item = GalleryItem(path = file.path, type = GalleryItemType.IMAGE, thumbnailPath = file.path)
        val archive = File(context.cacheDir, "gallery.zip")
        val key = SecretKeySpec(ByteArray(32), "AES")
        val paths = listOf("gallery/item_0.png", "gallery/thumb_0.jpg")

        ZipOutputStream(archive.outputStream().buffered()).use {
            builder.addGalleryItemsToAssets(it, listOf(item))
        }
        ZipFile(archive).use { zip ->
            paths.forEachIndexed { index, name ->
                val entry = zip.getEntry("assets/$name")
                assertThat(entry.method).isEqualTo(if (index == 0) ZipEntry.STORED else ZipEntry.DEFLATED)
                assertThat(zip.getInputStream(entry).use { it.readBytes() }).isEqualTo(plain)
            }
        }
        ZipOutputStream(archive.outputStream().buffered()).use {
            builder.addGalleryItemsToAssets(it, listOf(item), AssetEncryptor(key), EncryptionConfig.MAXIMUM)
        }
        ZipFile(archive).use { zip ->
            for (name in paths) {
                assertThat(zip.getEntry("assets/$name")).isNull()
                val entry = zip.getEntry("assets/$name.enc")
                val envelope = ByteBuffer.wrap(zip.getInputStream(entry).use { it.readBytes() })
                val path = ByteArray(envelope.int).also { envelope.get(it) }
                assertThat(path.decodeToString()).isEqualTo(name)
                val payload = ByteArray(envelope.remaining()).also { envelope.get(it) }
                assertThat(AesCryptoEngine.decryptWithKey(payload, key, path)).isEqualTo(plain)
            }
        }
    }

    @Test
    fun `same size edit refreshes exported assets and encrypted export leaves normal cache intact`(): Unit = runBlocking {
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val builder = ApkBuilder(context)
        val dir = File(context.filesDir, "html_projects/incremental").apply { mkdirs() }
        val page = File(dir, "index.html").apply { writeText("<html><body>Test</body></html>") }
        val data = File(dir, "data.bin").apply { writeText("first") }
        val html = HtmlConfig(projectId = dir.name, files = listOf(
            HtmlFile(page.name, page.path, HtmlFileType.HTML),
            HtmlFile(data.name, data.path)
        ))
        val app = WebApp(name = "Incremental", url = "", appType = AppType.HTML, htmlConfig = html)
        suspend fun export(mode: IncrementalBuildMode, encrypted: Boolean = false) {
            val input = if (encrypted) app.copy(
                apkExportConfig = ApkExportConfig(encryptionConfig = ApkEncryptionConfig(enabled = true))
            ) else app
            val result = builder.buildApk(input) { _, _ -> }
            check(result is BuildResult.Success) { result.toString() }
            assertThat(result.buildMode).isEqualTo(mode.name)
            ZipFile(result.apkFile).use { zip ->
                val path = "assets/html/data.bin"
                if (encrypted) {
                    assertThat(zip.getEntry(path)).isNull()
                    assertThat(zip.getEntry("$path.enc")).isNotNull()
                } else {
                    assertThat(zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }).isEqualTo(data.readBytes())
                }
            }
        }

        export(IncrementalBuildMode.FULL)
        val timestamp = data.lastModified()
        data.writeText("other")
        assertThat(data.setLastModified(timestamp)).isTrue()
        export(IncrementalBuildMode.CONTENT_OVERLAY)
        export(IncrementalBuildMode.FULL, encrypted = true)
        export(IncrementalBuildMode.REUSE_UNSIGNED)
    }
}
