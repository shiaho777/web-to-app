package com.webtoapp.core.lightentry

import android.app.Application
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.android.apksig.ApkVerifier
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.PerAppSigningIdentity
import com.webtoapp.core.backup.DataBackupManager
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.WebAppRepository
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class EntryBuildTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val repo by lazy { WebAppRepository(AppDatabase.getInstance(context).webAppDao(), context) }
    private val original = WebApp(name = "One", url = "https://one.example/private")

    @Before
    @After
    fun close() = AppDatabase.closeDatabase()

    @Test
    fun migrationBackfillsEveryExistingRow() {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE web_apps(id INTEGER PRIMARY KEY)")
                    db.execSQL("INSERT INTO web_apps VALUES (1), (2)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_49_50.migrate(db)
            db.query("SELECT entryId, entrySigner FROM web_apps").use { cursor ->
                val ids = mutableSetOf<String>()
                while (cursor.moveToNext()) {
                    ids.add(requireNotNull(EntryIdentity.validId(cursor.getString(0))))
                    assertThat(cursor.isNull(1)).isTrue()
                }
                assertThat(ids).hasSize(2)
            }
        }
    }

    @Test
    fun editCopyAndDuplicateImportsCannotRedirectAnEntry(): Unit = runBlocking {
        val id = repo.createWebApp(original)
        val app = checkNotNull(repo.getWebApp(id))
        assertThat(repo.pinEntrySigner(app, "first")).isTrue()
        assertThat(repo.pinEntrySigner(app, "different")).isFalse()
        repo.updateWebApp(original.copy(id = id, name = "Renamed", url = "https://two.example"))
        assertThat(repo.entryMatches(app.entryId).single().entrySigner).isEqualTo("first")
        val copy = checkNotNull(repo.getWebApp(checkNotNull(repo.duplicateWebApp(id))))
        assertThat(copy.entryId).isNotEqualTo(app.entryId)
        assertThat(copy.entrySigner).isNull()
        val imported = repo.insertProject(app.copy(id = 0, name = "Imported", entrySigner = "untrusted"))
        assertThat(imported.entryId).isNotEqualTo(app.entryId)
        assertThat(imported.entrySigner).isNull()
        assertThat(repo.entryMatches(app.entryId).single().id).isEqualTo(id)
    }

    @Test
    fun signedEntryAndEncryptedBackupSurviveProjectIdChanges(): Unit = runBlocking {
        val id = repo.createWebApp(original)
        val builder = EntryBuilder(context, repo)
        val first = builder.build(listOf(id), EntryVersion(2, "2.0")) { _, _ -> }
        val app = checkNotNull(repo.getWebApp(id))
        val pkg = EntryIdentity.packageFor(app.entryId)
        val cert = verify(first)
        assertThat(app.entrySigner).isEqualTo(cert)
        val archive = Uri.fromFile(File(context.cacheDir, "entry-backup.zip"))
        val backup = DataBackupManager(context)
        val password = "entry-backup-test"
        val hostKeys = com.webtoapp.core.backup.HostSigningBackup.present(context)
        assertThat(backup.exportAllData(repo, archive, password).getOrThrow().signingKeyCount).isEqualTo(hostKeys.size + 1)
        repo.deleteWebAppById(id)
        assertThat(PerAppSigningIdentity.identityFor(context, pkg).storeFile.delete()).isTrue()
        repo.createWebApp(original.copy(name = "Other"))
        assertThat(backup.importAllData(repo, archive, password).getOrThrow().missingSigningKeys).isEqualTo(0)
        val restored = repo.entryMatches(app.entryId).single()
        assertThat(restored.id).isNotEqualTo(id)
        assertThat(restored.entrySigner).isEqualTo(cert)
        val rebuilt = builder.build(listOf(restored.id), EntryVersion(3, "3.0")) { _, _ -> }
        assertThat(verify(rebuilt)).isEqualTo(cert)
    }

    @Test
    fun batchHasOneInstallableFilePerProject(): Unit = runBlocking {
        val ids = repo.createWebApps(listOf(original, original.copy(url = "https://two.example")))
        val archive = EntryBuilder(context, repo).build(ids, null) { _, _ -> }
        ZipFile(archive).use { zip ->
            assertThat(zip.size()).isEqualTo(2)
            assertThat(zip.entries().asSequence().map { it.name }.toList())
                .containsExactly("One_v1.0.0.apk", "One_v1.0.0 (1).apk")
            val certs = zip.entries().asSequence().map { entry ->
                val file = File(context.cacheDir, entry.name)
                zip.getInputStream(entry).use { source -> file.outputStream().use { source.copyTo(it) } }
                verify(file)
            }.toSet()
            assertThat(certs).hasSize(2)
        }
    }

    private fun verify(file: File): String {
        assertThat(com.webtoapp.core.apkbuilder.ZipAligner.verifyAlignment(file)).isTrue()
        ZipFile(file).use { zip ->
            assertThat(zip.getEntry("resources.arsc").method).isEqualTo(java.util.zip.ZipEntry.STORED)
            val entries = zip.entries().asSequence().map { it.name }.filterNot { it.startsWith("META-INF/") }.toList()
            assertThat(entries).containsExactly("classes.dex", "resources.arsc", "AndroidManifest.xml",
                "res/mipmap-mdpi-v4/ic_launcher.png", "assets/entry")
            val data = zip.getInputStream(zip.getEntry("assets/entry")).use { it.readBytes() }
            assertThat(data.toString(Charsets.UTF_8)).doesNotContain(original.url)
        }
        val result = ApkVerifier.Builder(file).setMinCheckedPlatformVersion(24).build().verify()
        assertThat(result.isVerified).isTrue()
        return PerAppSigningIdentity.fingerprint(result.signerCertificates.single())
    }
}
