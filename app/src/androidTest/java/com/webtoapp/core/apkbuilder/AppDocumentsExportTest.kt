package com.webtoapp.core.apkbuilder

import android.content.pm.PackageManager
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.activation.ActivationCode
import com.webtoapp.core.shell.AppDocumentFiles
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppDocumentsConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDocumentsExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun exportAddsAndRemovesTheProtectedProvider() = runBlocking {
        val pkg = "org.example.wtadocuments"
        val builder = ApkBuilder(context)
        val sharing = AppDocumentsConfig(enabled = true, title = "WTA Files", downloads = true, logs = true)
        val writable = sharing.copy(writable = true)
        val disabled = writable.withEnabled(false)
        val variants = linkedMapOf("read" to sharing, "write" to writable, "off" to disabled, "again" to disabled.withEnabled(true))
        val fixtures = InstrumentationRegistry.getArguments().containsKey("exportFixture")
        if (fixtures) {
            variants["renamed"] = writable.copy(title = "New title")
            variants["locked"] = writable
        }
        for ((name, policy) in variants) {
            val locked = name == "locked"
            val app = WebApp(name = "Documents", url = "https://example.org",
                activationEnabled = locked,
                activationCodeList = if (locked) listOf(ActivationCode("WTA2093")) else emptyList(),
                apkExportConfig = ApkExportConfig(customPackageName = pkg, appDocuments = policy))
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            val info = requireNotNull(context.packageManager.getPackageArchiveInfo(
                result.apkFile.path, PackageManager.GET_PROVIDERS or PackageManager.GET_ACTIVITIES
            ))
            val provider = info.providers.orEmpty().singleOrNull { it.name.endsWith(".AppDocumentsProvider") }
            assertEquals(policy.enabled, provider != null)
            assertEquals(policy.enabled, info.activities.orEmpty().any { it.name.endsWith(".AppDocumentsSettingsActivity") })
            assertTrue(info.activities.orEmpty().any { it.name.endsWith(".ShellActivity") })
            provider?.let {
                assertTrue(it.exported && it.grantUriPermissions)
                assertEquals("android.permission.MANAGE_DOCUMENTS", it.readPermission)
                assertEquals(it.readPermission, it.writePermission)
                assertEquals("$pkg.documents", it.authority)
            }
            ZipFile(result.apkFile).use { zip ->
                val json = zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use { JSONObject(it.readText()) }
                val exported = json.optJSONObject("appDocuments")
                assertEquals(policy.enabled, exported != null)
                if (policy.enabled) {
                    assertEquals(policy.writable, exported!!.getBoolean("writable"))
                    assertEquals(policy.grantId, exported.getString("grantId"))
                }
            }
            if (fixtures) {
                result.apkFile.copyTo(File(context.cacheDir, "documents-$name.apk"), overwrite = true)
            }
        }
    }

    @Test
    fun linksAndPrivateNamesAreNeverShared() {
        val base = File(context.cacheDir, "document-safety")
        val area = File(base, "area").apply { mkdirs() }
        val outside = File(base, "private").apply { writeText("private") }
        val files = AppDocumentFiles(base, listOf("area"), runtime = true)
        try {
            for (name in listOf(".", "..", ".env", "a/b", "a\\b", "live.db", "live.db-wal", "db.sqlite3")) {
                assertFalse(files.accepts(name))
            }
            Os.symlink(outside.path, File(area, "link").path)
            try {
                Os.link(outside.path, File(area, "hard").path)
            } catch (error: ErrnoException) {
                assertTrue(error.errno == OsConstants.EACCES || error.errno == OsConstants.EPERM)
                assertFalse(File(area, "hard").exists())
            }
            Os.symlink(base.path, File(area, "parent").path)
            files.directory(emptyList()) { folder ->
                for (file in folder.listFiles()!!) assertNull(files.stat(file))
                assertEquals("文档.txt", files.create(folder, "文档.txt", false))
                assertEquals("文档 (1).txt", files.create(folder, "文档.txt", false))
            }
            assertTrue(runCatching { files.directory(listOf("parent")) { error("escaped") } }.exceptionOrNull() is android.system.ErrnoException)
            assertEquals("private", outside.readText())
        } finally {
            File(area, "parent").delete()
            base.deleteRecursively()
        }
    }
}
