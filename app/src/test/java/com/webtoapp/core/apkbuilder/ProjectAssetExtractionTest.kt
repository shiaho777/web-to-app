package com.webtoapp.core.apkbuilder

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.StartupAssetIndex
import com.webtoapp.core.shell.extractAssetsRecursive
import com.webtoapp.core.shell.extractIndexedProject
import com.webtoapp.ui.shell.InstalledWebAssets
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal fun Context.withProjectAssets(apk: File): Context {
    val manager = AssetManager::class.java.getDeclaredConstructor().newInstance()
    val cookie = AssetManager::class.java.getMethod("addAssetPath", String::class.java).invoke(manager, apk.path)
    check(cookie != 0)
    return object : ContextWrapper(this) {
        override fun getAssets() = manager
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ProjectAssetExtractionTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val root = "python_runtime/lib"
    private val path = "tcl9.0/encoding/ascii.enc"
    private val encoding = "# Encoding file: ascii, single-byte\nS\n003F 0 1\n".toByteArray()

    private fun archive(
        folder: String,
        version: Int = 3,
        encrypted: Boolean = false,
        encryptedConfig: Boolean = false
    ): File {
        val file = temp.newFile()
        StartupIndexedZipOutputStream(file.outputStream()).use { zip ->
            if (encryptedConfig) {
                zip.putNextEntry(ZipEntry("assets/app_config.json.enc"))
                zip.write(1)
            }
            val name = "assets/$folder/$path"
            zip.putNextEntry(if (encrypted) EncryptedAssetEntry(name.removeSuffix(".enc")) else ZipEntry(name))
            zip.write(encoding)
            zip.closeEntry()
            if (version == 3) {
                zip.writeStartupIndices()
            } else if (version > 0) {
                zip.putNextEntry(ZipEntry("assets/${StartupAssetIndex.path(folder)}"))
                DataOutputStream(zip).apply {
                    writeByte(version)
                    writeInt(1)
                    writeUTF(path)
                    writeLong(encoding.size.toLong())
                    writeInt(CRC32().apply { update(encoding) }.value.toInt())
                    if (version == 2) writeByte(0)
                }
            }
        }
        return file
    }

    @Test
    fun pythonEncodingTablesSurviveAllIndexVersionsAndRecursiveExtraction() {
        for (version in 0..3) {
            val apk = archive(root, version, encryptedConfig = true)
            val host = context.withProjectAssets(apk)
            for (useIndex in listOf(true, false)) {
                val dir = temp.newFolder()
                extractAssetsRecursive(host, root, dir, useIndex)
                assertThat(File(dir, path).readBytes()).isEqualTo(encoding)
                assertThat(File(dir, path.removeSuffix(".enc")).exists()).isFalse()
            }
        }
    }

    @Test
    fun installedEntriesKeepPlainNamesAndValidatorsEvenWithEncryptedConfig() {
        for (folder in listOf("html", "multiweb_sites/one/frontend_app", "python_app", "nodejs_app")) {
            val apk = archive(folder, encryptedConfig = true)
            val host = context.withProjectAssets(apk)
            val index = host.assets.open(StartupAssetIndex.path(folder)).use(StartupAssetIndex::read)
            assertThat(index.single().encrypted).isFalse()
            assertThat(index.single().sha256).isNotNull()
            InstalledWebAssets(listOf(apk.path)).use { assets ->
                val dir = temp.newFolder()
                val installed = requireNotNull(assets.extractionIndex(folder))
                assertThat(extractIndexedProject(host, folder, dir, installed)).isTrue()
                assertThat(File(dir, path).readBytes()).isEqualTo(encoding)
            }
        }
    }

    @Test
    fun invalidEncryptedEntriesFailWithTheirPathAndNeverBecomePlainFiles() {
        for (version in 0..3) {
            val apk = archive("html", version, encrypted = true, encryptedConfig = version < 3)
            val host = context.withProjectAssets(apk)
            for (useIndex in listOf(true, false)) {
                val dir = temp.newFolder()
                val failure = runCatching { extractAssetsRecursive(host, "html", dir, useIndex) }.exceptionOrNull()
                assertThat(failure).isInstanceOf(IOException::class.java)
                assertThat(failure?.message).contains("html/$path")
                assertThat(dir.walk().any { it.isFile }).isFalse()
            }
        }
    }

    @Test
    fun changingOnlyEncryptionSemanticsInvalidatesTheExtractionMarker() {
        fun digest(encrypted: Boolean) = ZipFile(archive("html", encrypted = encrypted)).use { zip ->
            zip.getInputStream(zip.getEntry("assets/${StartupAssetIndex.digestPath("html")}")).bufferedReader().use { it.readText() }
        }
        assertThat(digest(true)).isNotEqualTo(digest(false))
    }
}
