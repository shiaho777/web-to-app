package com.webtoapp.core.backup

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.android.apksig.ApkVerifier
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.JarSigner
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.BuildFailureCause
import com.webtoapp.core.apkbuilder.BuildResult
import com.webtoapp.core.apkbuilder.PerAppSigningIdentity
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.WebAppRepository
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class SigningMigrationTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val repository by lazy { WebAppRepository(AppDatabase.getInstance(context).webAppDao(), context) }
    private val backup by lazy { DataBackupManager(context) }
    private val password = "migration-test-password"

    @Before
    @After
    fun resetDatabase() {
        AppDatabase.closeDatabase()
    }

    @Test
    fun `encrypted backup preserves the signature of an exported APK across rename and restore`(): Unit = runBlocking {
        assumeTrue(runCatching { context.assets.open("template/webview_shell.apk").use { it.read() >= 0 } }
            .getOrDefault(false))
        val project = WebApp(
            name = "WTA Signing Migration Probe",
            url = "http://127.0.0.1:18742/",
            apkExportConfig = ApkExportConfig(perAppSigningEnabled = true)
        )
        val id = repository.createWebApp(project)
        val packageName = checkNotNull(repository.getWebApp(id)?.packageName)
        val first = build(project.copy(id = id))
        val firstCertificate = signingCertificate(first)
        val published = checkNotNull(repository.getWebApp(id))
        assertThat(published.packageName).isEqualTo(packageName)
        val original = checkNotNull(PerAppSigningIdentity.readExisting(context, packageName))
        assertThat(published.apkExportConfig?.publishedPerAppSigning?.certificateSha256)
            .isEqualTo(original.certSha256Hex())

        repository.updateWebApp(project.copy(id = id, name = "WTA Signing Migration Renamed"))
        val renamed = checkNotNull(repository.getWebApp(id))
        assertThat(ApkBuilder.resolvePackageName(renamed)).isEqualTo(packageName)
        assertThat(renamed.apkExportConfig?.publishedPerAppSigning).isEqualTo(published.apkExportConfig?.publishedPerAppSigning)

        val archive = File(context.cacheDir, "protected-projects.zip")
        val uri = Uri.fromFile(archive)
        val expectedKeys = 1 + HostSigningBackup.present(context).size
        assertThat(backup.exportAllData(repository, uri, password).getOrThrow().signingKeyCount).isEqualTo(expectedKeys)
        ZipFile(archive).use { zip ->
            assertThat(zip.getEntry(PerAppSigningBackup.ENTRY)).isNotNull()
            assertThat(zip.entries().asSequence().none {
                it.name.endsWith(original.storeFile.name) || it.name.contains(PerAppSigningIdentity.CREDENTIAL_FILE)
            }).isTrue()
        }

        repository.deleteWebAppById(id)
        removeLocalKey(original)
        assertThat(backup.importAllData(repository, uri).exceptionOrNull()).isInstanceOf(SigningBackupPasswordRequired::class.java)
        assertThat(backup.importAllData(repository, uri, "incorrect-password").exceptionOrNull())
            .isInstanceOf(SigningBackupUnreadable::class.java)
        assertThat(repository.getWebAppCount()).isEqualTo(0)

        val conflicting = PerAppSigningIdentity.identityFor(context, packageName)
        val conflict = backup.importAllData(repository, uri, password).exceptionOrNull()
        assertThat(conflict?.message).isEqualTo(Strings.signingBackupConflict)
        assertThat(PerAppSigningIdentity.identityFor(context, packageName).certSha256Hex())
            .isEqualTo(conflicting.certSha256Hex())
        assertThat(repository.getWebAppCount()).isEqualTo(0)
        assertThat(conflicting.storeFile.delete()).isTrue()

        assertThat(backup.importAllData(repository, uri, password).getOrThrow().missingSigningKeys).isEqualTo(0)
        val restored = repository.allWebApps.first().single()
        val second = build(restored.copy(
            apkExportConfig = checkNotNull(restored.apkExportConfig).copy(customVersionCode = 2, customVersionName = "2.0.0")
        ))

        assertThat(first.packageName).isEqualTo(packageName)
        assertThat(second.packageName).isEqualTo(packageName)
        assertThat(signingCertificate(second)).isEqualTo(firstCertificate)
        assertThat(backup.importAllData(repository, uri, password).getOrThrow().duplicateCount).isEqualTo(1)

        System.getenv("WTA_SIGNING_SMOKE_DIR")?.let { path ->
            val dir = File(path).apply { mkdirs() }
            first.apkFile.copyTo(File(dir, "migration-v1.apk"), overwrite = true)
            second.apkFile.copyTo(File(dir, "migration-v2.apk"), overwrite = true)
            File(dir, "package-name.txt").writeText(packageName)
            val offline = buildOfflineHtml()
            offline.apkFile.copyTo(File(dir, "offline-startup.apk"), overwrite = true)
            File(dir, "offline-package-name.txt").writeText(checkNotNull(offline.packageName))
        }
    }

    @Test
    fun `backup without keys remembers an existing signer and prevents generating a replacement`(): Unit = runBlocking {
        val project = WebApp(
            name = "Plain signing backup",
            url = "https://example.invalid",
            apkExportConfig = ApkExportConfig(perAppSigningEnabled = true)
        )
        val id = repository.createWebApp(project)
        val packageName = checkNotNull(repository.getWebApp(id)?.packageName)
        val original = PerAppSigningIdentity.identityFor(context, packageName)
        val archive = File(context.cacheDir, "plain-projects.zip")
        val uri = Uri.fromFile(archive)
        assertThat(backup.exportAllData(repository, uri).getOrThrow().signingKeyCount).isEqualTo(0)
        ZipFile(archive).use { zip ->
            assertThat(zip.getEntry(PerAppSigningBackup.ENTRY)).isNull()
        }
        repository.deleteWebAppById(id)
        removeLocalKey(original)
        assertThat(backup.importAllData(repository, uri).getOrThrow().missingSigningKeys).isEqualTo(1)
        val restored = repository.allWebApps.first().single()
        assertThat(restored.apkExportConfig?.publishedPerAppSigning?.certificateSha256)
            .isEqualTo(original.certSha256Hex())
        val result = ApkBuilder(context).buildApk(restored) as BuildResult.Error
        assertThat(result.diagnostic?.cause).isEqualTo(BuildFailureCause.SIGNING_EXCEPTION)
        assertThat(result.message).contains(Strings.signingBackupMissingKey)
        assertThat(PerAppSigningIdentity.readExisting(context, packageName)).isNull()
    }

    @Test
    fun defaultSigningSurvivesFullBackupAndCleanRestore(): Unit = runBlocking {
        assumeTrue(runCatching { context.assets.open("template/webview_shell.apk").close() }.isSuccess)
        val html = File(context.filesDir, "index.html").apply { writeText("<h1>Signing continuity</h1>") }
        val project = WebApp(
            name = "Offline signing probe", url = "", appType = AppType.HTML,
            htmlConfig = HtmlConfig(files = listOf(HtmlFile(html.name, html.path, HtmlFileType.HTML)), loadMode = HtmlLoadMode.FILE),
            apkExportConfig = ApkExportConfig(customPackageName = "org.example.wta.signingprobe", customVersionCode = 1)
        )
        val id = repository.createWebApp(project)
        val first = build(project.copy(id = id))
        val fingerprint = signingCertificate(first)
        val smoke = System.getenv("WTA_SIGNING_SMOKE_DIR")?.let { File(it).apply { mkdirs() } }
        smoke?.let { first.apkFile.copyTo(File(it, "host-v1.apk"), overwrite = true) }
        val store = File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE)
        val credential = File(context.filesDir, JarSigner.DEFAULT_PASSWORD_FILE)
        val original = credential.readText()
        val zip = File(context.cacheDir, "default.zip")
        val uri = Uri.fromFile(zip)
        assertThat(backup.exportAllData(repository, uri, password).getOrThrow().signingKeyCount).isEqualTo(1)
        ZipFile(zip).use { archive ->
            assertThat(archive.getEntry(PerAppSigningBackup.ENTRY)).isNotNull()
            for (entry in archive.entries().asSequence()) {
                assertThat(entry.name).doesNotContain(".p12")
                assertThat(entry.name).doesNotContain("credential")
                assertThat(archive.getInputStream(entry).use { it.readBytes().decodeToString() }).doesNotContain(original)
            }
        }
        repository.deleteWebAppById(id)
        assertThat(store.delete()).isTrue()
        assertThat(credential.delete()).isTrue()
        assertThat(html.delete()).isTrue()
        assertThat(backup.importAllData(repository, uri, "invalid").exceptionOrNull()).isInstanceOf(SigningBackupUnreadable::class.java)
        assertThat(store.exists()).isFalse()
        assertThat(backup.importAllData(repository, uri, password).getOrThrow().missingSigningKeys).isEqualTo(0)
        assertThat(credential.readText()).isNotEqualTo(original)
        val restored = repository.allWebApps.first().single()
        val second = build(restored.copy(apkExportConfig = checkNotNull(restored.apkExportConfig).copy(customVersionCode = 2)))
        assertThat(second.packageName).isEqualTo(first.packageName)
        assertThat(signingCertificate(second)).isEqualTo(fingerprint)
        smoke?.let { second.apkFile.copyTo(File(it, "host-v2.apk"), overwrite = true) }
    }

    @Test
    fun lostOrBrokenCredentialsNeverRotateAnExistingKey() {
        val signer = JarSigner(context)
        val before = signer.getCertificateSignatureHash()
        val store = File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE)
        val bytes = store.readBytes()
        val credential = File(context.filesDir, JarSigner.DEFAULT_PASSWORD_FILE)
        val original = credential.readText()
        assertThat(credential.delete()).isTrue()
        assertThat(JarSigner(context).getCertificateFingerprints()).isNull()
        assertThat(credential.exists()).isFalse()
        credential.writeText("wrong")
        assertThat(JarSigner(context).getCertificateFingerprints()).isNull()
        assertThat(store.readBytes()).isEqualTo(bytes)
        credential.writeText(original)
        assertThat(JarSigner(context).getCertificateSignatureHash()).isEqualTo(before)
        store.writeText("broken")
        assertThat(JarSigner(context).getCertificateFingerprints()).isNull()
        assertThat(store.readText()).isEqualTo("broken")
    }

    @Test
    fun existingIdentityIsProtectedAndSkippingKeysLeavesNoStore(): Unit = runBlocking {
        val id = repository.createWebApp(WebApp(name = "keep", url = "https://example.org"))
        JarSigner(context).getCertificateSignatureHash()
        val archive = File(context.cacheDir, "host.zip")
        val uri = Uri.fromFile(archive)
        backup.exportAllData(repository, uri).getOrThrow()
        ZipFile(archive).use { zip ->
            assertThat(zip.entries().asSequence().any { it.name.endsWith(".p12") || it.name == PerAppSigningBackup.ENTRY }).isFalse()
        }
        backup.exportSelectedProjects(repository, setOf(id), uri, password).getOrThrow()
        ZipFile(archive).use { assertThat(it.getEntry(PerAppSigningBackup.ENTRY)).isNull() }
        backup.exportAllData(repository, uri, password).getOrThrow()
        File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE).delete()
        File(context.filesDir, JarSigner.DEFAULT_PASSWORD_FILE).delete()
        val replacement = JarSigner(context).getCertificateSignatureHash()
        assertThat(backup.importAllData(repository, uri, password).exceptionOrNull()?.message).isEqualTo(Strings.signingBackupConflict)
        assertThat(JarSigner(context).getCertificateSignatureHash()).isEqualTo(replacement)
    }

    @Test
    fun legacyArchiveWithoutCredentialWarnsAndPreservesTheOriginalStore(): Unit = runBlocking {
        JarSigner(context).getCertificateSignatureHash()
        val originalStore = File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE)
        val bytes = originalStore.readBytes()
        val archive = File(context.cacheDir, "legacy.zip")
        java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(DataBackupManager.APPS_JSON))
            zip.write("""{"version":6,"appCount":0,"apps":[]}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry("local/keystores/webtoapp_keystore.p12"))
            zip.write(bytes)
            zip.closeEntry()
        }
        assertThat(originalStore.delete()).isTrue()
        assertThat(File(context.filesDir, JarSigner.DEFAULT_PASSWORD_FILE).delete()).isTrue()
        val result = backup.importAllData(repository, Uri.fromFile(archive)).getOrThrow()
        assertThat(result.missingSigningKeys).isEqualTo(1)
        assertThat(JarSigner(context).getCertificateFingerprints()).isNull()
        assertThat(originalStore.readBytes()).isEqualTo(bytes)
    }

    @Test
    fun customKeyAndDefaultKeyBothSurviveRestore(): Unit = runBlocking {
        val first = JarSigner(context)
        val key = File(context.cacheDir, "external.p12")
        assertThat(first.exportPkcs12(key, password)).isTrue()
        File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE).delete()
        File(context.filesDir, JarSigner.DEFAULT_PASSWORD_FILE).delete()
        val second = JarSigner(context)
        val auto = second.getCertificateSignatureHash()
        assertThat(second.importKeystore(key, password)).isInstanceOf(JarSigner.KeystoreImportResult.Success::class.java)
        val custom = second.getCertificateSignatureHash()
        assertThat(custom).isNotEqualTo(auto)
        repository.createWebApp(WebApp(name = "custom", url = "https://example.org"))
        val uri = Uri.fromFile(File(context.cacheDir, "both.zip"))
        assertThat(backup.exportAllData(repository, uri, password).getOrThrow().signingKeyCount).isEqualTo(2)
        listOf(JarSigner.CUSTOM_PKCS12_FILE, JarSigner.CUSTOM_PASSWORD_FILE, JarSigner.CUSTOM_KEYPASS_FILE,
            JarSigner.CUSTOM_ALIAS_FILE, JarSigner.DEFAULT_PKCS12_FILE, JarSigner.DEFAULT_PASSWORD_FILE).forEach {
            File(context.filesDir, it).delete()
        }
        backup.importAllData(repository, uri, password).getOrThrow()
        val restored = JarSigner(context)
        assertThat(restored.getCertificateSignatureHash()).isEqualTo(custom)
        assertThat(restored.removeCustomPkcs12()).isTrue()
        assertThat(restored.getCertificateSignatureHash()).isEqualTo(auto)
    }

    private suspend fun buildOfflineHtml(): BuildResult.Success {
        val html = File(context.cacheDir, "index.html").apply {
            writeText(
                """
                <!doctype html><html lang="en"><head><meta charset="utf-8"></head>
                <body><h1 id="state"></h1><script>
                document.getElementById('state').textContent = 'PACKAGED OFFLINE HTML STARTED';
                </script></body></html>
                """.trimIndent()
            )
        }
        return build(WebApp(
            name = "WTA Offline Startup Probe",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                files = listOf(HtmlFile(html.name, html.path, HtmlFileType.HTML)),
                loadMode = HtmlLoadMode.FILE
            ),
            apkExportConfig = ApkExportConfig(customPackageName = "org.example.wta.smoke.offline")
        ))
    }

    private suspend fun build(project: WebApp): BuildResult.Success {
        val result = ApkBuilder(context).buildApk(project)
        check(result is BuildResult.Success) { result.toString() }
        return result
    }

    private fun signingCertificate(build: BuildResult.Success): ByteArray {
        val verification = ApkVerifier.Builder(build.apkFile).build().verify()
        assertThat(verification.isVerified).isTrue()
        return verification.signerCertificates.single().encoded
    }

    private fun removeLocalKey(identity: PerAppSigningIdentity.Identity) {
        assertThat(identity.storeFile.delete()).isTrue()
        assertThat(File(context.filesDir, PerAppSigningIdentity.CREDENTIAL_FILE).delete()).isTrue()
    }
}
