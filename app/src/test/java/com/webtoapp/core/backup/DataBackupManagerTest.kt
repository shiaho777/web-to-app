package com.webtoapp.core.backup

import android.app.Application
import android.content.Context
import android.net.Uri
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.PerAppSigningIdentity
import com.webtoapp.ui.viewmodel.BackupImport
import com.webtoapp.ui.viewmodel.ImportState
import kotlinx.coroutines.withTimeout
import com.webtoapp.data.model.*
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.stats.AppUsageStats
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class DataBackupManagerTest {


    private lateinit var context: Context
    private lateinit var manager: DataBackupManager
    private lateinit var repository: WebAppRepository
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        AppDatabase.closeDatabase()
        context = RuntimeEnvironment.getApplication()
        db = AppDatabase.getInstance(context)
        repository = WebAppRepository(db.webAppDao())
        manager = DataBackupManager(context)
    }

    @After
    fun tearDown() {
        AppDatabase.closeDatabase()
        File(context.filesDir, "nodejs_projects").deleteRecursively()
        File(context.filesDir, "backup_icons").deleteRecursively()
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun backupFileUri(): Pair<File, Uri> {
        val file = File(context.cacheDir, "test_backup_${System.nanoTime()}.zip")
        return file to Uri.fromFile(file)
    }

    private suspend fun wipeApps() {
        repository.allWebApps.first().forEach { repository.deleteWebApp(it) }
    }

    @Test
    fun `nodejs project files survive export and import`(): Unit = runBlocking {

        val projectId = "proj-node-1"
        val projectDir = File(context.filesDir, "nodejs_projects/$projectId").apply { mkdirs() }
        File(projectDir, "server.js").writeText("console.log('hi')")
        File(projectDir, "node_modules/dep/index.js").apply {
            parentFile?.mkdirs()
            writeText("module.exports = 1")
        }

        val app = WebApp(
            name = "My Node App",
            url = "http://127.0.0.1:3000",
            appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = projectId, projectName = "My Node App")
        )
        repository.createWebApp(app)

        val (file, uri) = backupFileUri()
        val exportResult = manager.exportAllData(repository, uri)
        assertThat(exportResult.isSuccess).isTrue()
        assertThat(file.exists()).isTrue()

        wipeApps()
        projectDir.deleteRecursively()
        assertThat(File(context.filesDir, "nodejs_projects/$projectId").exists()).isFalse()

        val importResult = manager.importAllData(repository, uri)
        assertThat(importResult.isSuccess).isTrue()
        assertThat(importResult.getOrThrow().importedCount).isEqualTo(1)

        val restored = repository.allWebApps.first().single { it.appType == AppType.NODEJS_APP }
        assertThat(restored.nodejsConfig?.projectId).isEqualTo(projectId)

        val restoredProject = File(context.filesDir, "nodejs_projects/$projectId")
        assertThat(File(restoredProject, "server.js").readText()).isEqualTo("console.log('hi')")
        assertThat(File(restoredProject, "node_modules/dep/index.js").exists()).isTrue()
    }

    @Test
    fun `usage stats are remapped to the new app id`(): Unit = runBlocking {
        wipeApps()
        val originalId = repository.createWebApp(
            WebApp(name = "Tracked", url = "https://example.com", appType = AppType.WEB)
        )
        db.appUsageStatsDao().insert(
            AppUsageStats(appId = originalId, launchCount = 7, totalUsageMs = 123_456L)
        )

        val (_, uri) = backupFileUri()
        assertThat(manager.exportAllData(repository, uri).isSuccess).isTrue()

        wipeApps()
        assertThat(db.appUsageStatsDao().getAllStats().first()).isEmpty()

        assertThat(manager.importAllData(repository, uri).isSuccess).isTrue()

        val newApp = repository.allWebApps.first().single { it.name == "Tracked" }
        val stats = db.appUsageStatsDao().getStatsByAppId(newApp.id)
        assertThat(stats).isNotNull()
        assertThat(stats!!.launchCount).isEqualTo(7)
        assertThat(stats.totalUsageMs).isEqualTo(123_456L)

        assertThat(stats.appId).isEqualTo(newApp.id)
    }

    @Test
    fun `legacy v3 backup without usageStats still imports`(): Unit = runBlocking {
        wipeApps()
        val (file, uri) = backupFileUri()
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("apps.json"))
            zip.write("""{"version":3,"apps":[{"id":2,"name":"Legacy App","url":"https://legacy.example"}]}""".toByteArray())
            zip.closeEntry()
        }
        assertThat(manager.importAllData(repository, uri).getOrThrow().importedCount).isEqualTo(1)
        assertThat(repository.allWebApps.first().single().name).isEqualTo("Legacy App")
    }

    private fun make(path: String, content: String = "example") = File(context.filesDir, path).apply {
        parentFile!!.mkdirs()
        writeText(content)
    }

    @Test
    fun selectedBackupIsIsolatedAndRestoresWithNewIds(): Unit = runBlocking {
        val category = db.appCategoryDao().insert(AppCategory(name = "Work"))
        db.appCategoryDao().insert(AppCategory(name = "Unrelated"))
        val source = make("html_projects/first/sub/index.html", "saved")
        make("html_projects/first/theme.css", "theme")
        make("html_projects/other/private.html")
        make("user_scripts/script_7_unrelated.js")
        make("aicoding/other/private.txt")
        make("app_icons/other.png")
        val icon = make("app_icons/first.png", "image")
        val code = "document.title = 1\n".repeat(500)
        val script = make("user_scripts/script_3_editor.js", code)
        val app = WebApp(
            name = "First", url = "", categoryId = category, appType = AppType.HTML,
            iconPath = icon.path,
            htmlConfig = HtmlConfig(
                projectId = "first", projectDir = source.parentFile!!.parent,
                entryFile = "sub/index.html", files = listOf(HtmlFile("sub/index.html", source.path))
            ),
            webViewConfig = WebViewConfig(injectScripts = listOf(UserScript("script", "FILE_REF:${script.name}")))
        )
        val id = repository.createWebApp(app)
        val other = repository.createWebApp(WebApp(name = "Other", url = "https://other.example"))
        db.appUsageStatsDao().insert(AppUsageStats(appId = id, launchCount = 3))
        val (file, uri) = backupFileUri()
        assertThat(manager.exportSelectedProjects(repository, setOf(id), uri).getOrThrow().appCount).isEqualTo(1)
        ZipFile(file).use { zip ->
            val data = manager.parseBackupData(zip.getInputStream(zip.getEntry("apps.json")).reader().readText())
            assertThat(data.apps.single().name).isEqualTo("First")
            assertThat(data.categories.single().name).isEqualTo("Work")
            assertThat(data.usageStats).isEmpty()
            assertThat(data.healthRecords).isEmpty()
            assertThat(zip.entries().asSequence().map { it.name }.toList()).containsExactly(
                "apps.json", "resources/icons/${id}_icon.png", "resources/scripts/${id}_0.js",
                "local/files/html_projects/first/sub/index.html", "local/files/html_projects/first/theme.css"
            )
        }
        source.writeText("newer")
        assertThat(manager.importAllData(repository, uri).getOrThrow().duplicateCount).isEqualTo(1)
        assertThat(source.readText()).isEqualTo("newer")
        assertThat(File(context.filesDir, "backup_icons").listFiles().orEmpty()).isEmpty()
        repository.deleteWebAppById(id)
        script.delete()
        icon.delete()
        val restored = manager.importAllData(repository, uri).getOrThrow()
        assertThat(restored.importedCount).isEqualTo(1)
        assertThat(restored.localFilesRestored).isFalse()
        val saved = repository.allWebApps.first().single { it.id != other }
        assertThat(saved.categoryId).isEqualTo(category)
        assertThat(File(saved.iconPath!!).readText()).isEqualTo("image")
        val html = saved.htmlConfig!!
        assertThat(html.projectId).isNotEqualTo("first")
        assertThat(File(html.files.single().path).readText()).isEqualTo("saved")
        assertThat(File(html.projectDir!!, "theme.css").readText()).isEqualTo("theme")
        assertThat(source.readText()).isEqualTo("newer")
        val ref = saved.webViewConfig.injectScripts.single().code
        assertThat(ref).startsWith("FILE_REF:script_${saved.id}_")
        assertThat(UserScriptStorage.loadScriptCode(context, ref)).isEqualTo(code)
    }

    @Test
    fun fullBackupRestoresLargeScriptUnderNewAppId(): Unit = runBlocking {
        val content = "x".repeat(5000)
        val script = make("user_scripts/script_2_shared.js", content)
        val app = WebApp(name = "Test", url = "https://example.org", webViewConfig = WebViewConfig(
            injectScripts = listOf(UserScript("one", "FILE_REF:${script.name}"), UserScript("two", "ok"))
        ))
        val oldId = repository.createWebApp(app)
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        repository.deleteWebAppById(oldId)
        script.delete()
        manager.importAllData(repository, uri).getOrThrow()
        val saved = repository.allWebApps.first().single()
        val scripts = saved.webViewConfig.injectScripts
        assertThat(scripts.last().code).isEqualTo("ok")
        assertThat(scripts.first().code).startsWith("FILE_REF:script_${saved.id}_")
        assertThat(UserScriptStorage.loadScriptCode(context, scripts.first().code)).isEqualTo(content)
    }

    @Test
    fun selectedExportRefusesAnEmptyChangedOrIncompleteSelection(): Unit = runBlocking {
        val (_, uri) = backupFileUri()
        val app = WebApp(name = "Demo", url = "https://example.org")
        val id = repository.createWebApp(app)
        assertThat(manager.exportSelectedProjects(repository, emptySet(), uri).isFailure).isTrue()
        assertThat(manager.exportSelectedProjects(repository, setOf(id, id + 1), uri).isFailure).isTrue()
        val missing = repository.createWebApp(app.copy(appType = AppType.HTML, htmlConfig = HtmlConfig(projectId = "absent")))
        assertThat(manager.exportSelectedProjects(repository, setOf(id, missing), uri).isFailure).isTrue()
        val unsafe = repository.createWebApp(app.copy(iconPath = make("datastore/private.pb").path))
        assertThat(manager.exportSelectedProjects(repository, setOf(unsafe), uri).isFailure).isTrue()
        val script = repository.createWebApp(app.copy(webViewConfig = WebViewConfig(
            injectScripts = listOf(UserScript("lost", "FILE_REF:script_42_missing.js"))
        )))
        assertThat(manager.exportSelectedProjects(repository, setOf(script), uri).isFailure).isTrue()
    }

    @Test
    fun selectedRestoreDiscardsFilesAndRollsBackAppsOnFailure(): Unit = runBlocking {
        val file = make("nodejs_projects/source/index.js", "node")
        val id = repository.createWebApp(WebApp(
            name = "Node", url = "", appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = "source", sourceProjectPath = "/external")
        ))
        val (_, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, setOf(id), uri).getOrThrow()
        wipeApps()
        val result = manager.importAllData(repository, uri) { percent, _, _ ->
            if (percent == 100) throw java.io.IOException("stop")
        }
        assertThat(result.isFailure).isTrue()
        assertThat(repository.getWebAppCount()).isEqualTo(0)
        assertThat(file.parentFile!!.parentFile!!.list()!!.toList()).containsExactly("source")
        assertThat(manager.importAllData(repository, uri).getOrThrow().importedCount).isEqualTo(1)
        val config = repository.allWebApps.first().single().nodejsConfig!!
        assertThat(config.sourceProjectPath).isEmpty()
        assertThat(config.projectId).isNotEqualTo("source")
        assertThat(File(context.filesDir, "nodejs_projects/${config.projectId}/index.js").readText()).isEqualTo("node")
    }

    @Test
    fun mixedRestoreKeepsNewerFilesAndRemapsSiteReferences(): Unit = runBlocking {
        val old = repository.createWebApp(WebApp(name = "Existing", url = "https://example.org",
            iconPath = make("app_icons/old.png", "old").path))
        val code = "console.log('test')".repeat(500)
        val script = make("user_scripts/script_80_shared.js", code)
        val site = MultiWebSite(
            name = "Site", type = "EXISTING", sourceAppId = old, url = "https://example.org",
            webViewConfig = WebViewConfig(injectScripts = listOf(UserScript("nested", "FILE_REF:${script.name}")))
        )
        val multi = repository.createWebApp(WebApp(
            name = "Sites", url = "", appType = AppType.MULTI_WEB, multiWebConfig = MultiWebConfig(sites = listOf(site)),
            iconPath = make("app_icons/new.png", "new").path
        ))
        val (_, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, setOf(old, multi), uri).getOrThrow()
        wipeApps()
        val updated = make("app_icons/old.png", "updated")
        val existing = repository.createWebApp(WebApp(name = "Existing", url = "https://example.org", iconPath = updated.path))
        script.delete()
        val restored = manager.importAllData(repository, uri).getOrThrow()
        assertThat(restored.selectedProjects).isTrue()
        assertThat(restored.importedCount).isEqualTo(1)
        assertThat(restored.duplicateCount).isEqualTo(1)
        val imported = repository.allWebApps.first().single { it.id != existing }
        val restoredSite = imported.multiWebConfig!!.sites.single()
        assertThat(restoredSite.sourceAppId).isEqualTo(existing)
        val reference = restoredSite.webViewConfig!!.injectScripts.single().code
        assertThat(UserScriptStorage.loadScriptCode(context, reference)).isEqualTo(code)
        assertThat(File(imported.iconPath!!).readText()).isEqualTo("new")
        assertThat(updated.readText()).isEqualTo("updated")
        assertThat(File(context.filesDir, "backup_icons").listFiles()!!.size).isEqualTo(1)
    }

    @Test
    fun incompleteArchiveDoesNotCreateAnAppOrReplaceFiles(): Unit = runBlocking {
        val file = make("app_icons/one.png")
        val id = repository.createWebApp(WebApp(name = "First", url = "", iconPath = file.path))
        val (archive, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, setOf(id), uri).getOrThrow()
        val incomplete = File(context.cacheDir, "incomplete.zip")
        ZipOutputStream(incomplete.outputStream()).use { out ->
            ZipFile(archive).use { zip ->
                out.putNextEntry(ZipEntry("apps.json"))
                zip.getInputStream(zip.getEntry("apps.json")).use { it.copyTo(out) }
                out.closeEntry()
            }
        }
        wipeApps()
        assertThat(manager.importAllData(repository, Uri.fromFile(incomplete)).isFailure).isTrue()
        assertThat(repository.getWebAppCount()).isEqualTo(0)
        assertThat(file.readText()).isEqualTo("example")
    }

    @Test
    fun cancellationRollsBackFilesCategoriesAndRows(): Unit = runBlocking {
        make("html_projects/project/index.html")
        val category = db.appCategoryDao().insert(AppCategory(name = "Saved"))
        val app = WebApp(name = "Offline", url = "", appType = AppType.HTML,
            categoryId = category, htmlConfig = HtmlConfig(projectId = "project"))
        val id = repository.createWebApp(app)
        val (_, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, setOf(id), uri).getOrThrow()
        wipeApps()
        val dao = db.appCategoryDao()
        dao.delete(dao.getAllCategories().first().single())
        val error = runCatching {
            manager.importAllData(repository, uri) { percent, _, _ ->
                if (percent >= 65) throw kotlinx.coroutines.CancellationException()
            }
        }.exceptionOrNull()
        assertThat(error).isInstanceOf(kotlinx.coroutines.CancellationException::class.java)
        assertThat(repository.getWebAppCount()).isEqualTo(0)
        assertThat(dao.getAllCategories().first()).isEmpty()
        assertThat(File(context.filesDir, "html_projects").list()!!.toList()).containsExactly("project")
        assertThat(context.cacheDir.listFiles().orEmpty().none { it.extension == "part" }).isTrue()
    }

    @Test
    fun reviewImportsOnlyChosenFilesAndCategoriesAndRechecksDuplicates(): Unit = runBlocking {
        val old = repository.createWebApp(WebApp(name = "Existing", url = "https://example.org"))
        val work = db.appCategoryDao().insert(AppCategory(name = "Work"))
        val other = db.appCategoryDao().insert(AppCategory(name = "Other"))
        val kept = repository.createWebApp(WebApp(name = "Keep", url = "https://host.org/page?token=test",
            categoryId = work, iconPath = make("app_icons/keep.png", "keep").path))
        val skipped = repository.createWebApp(WebApp(name = "Skip", url = "", appType = AppType.HTML,
            htmlConfig = HtmlConfig(projectId = "skip"), categoryId = other,
            iconPath = make("app_icons/skip.png", "skip").path))
        val raced = repository.createWebApp(WebApp(name = "Other device", url = "https://test.org"))
        make("html_projects/skip/index.html")
        val (_, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, setOf(kept, skipped, old, raced), uri).getOrThrow()
        wipeApps()
        val dao = db.appCategoryDao()
        dao.getAllCategories().first().forEach { dao.delete(it) }
        repository.createWebApp(WebApp(name = "existing", url = "https://example.org/"))
        val result = manager.importData(repository, uri, BackupPrompt(review = { preview ->
            assertThat(preview.selective).isTrue()
            assertThat(preview.duplicateCount).isEqualTo(1)
            assertThat(preview.available).containsExactly(kept, skipped, raced)
            assertThat(preview.projects.single { it.id == kept }.address).isEqualTo("https://host.org/page")
            assertThat(preview.projects.single { it.id == kept }.category).isEqualTo("Work")
            assertThat(File(context.filesDir, "backup_icons").listFiles().orEmpty()).isEmpty()
            repository.createWebApp(WebApp(name = "Other device", url = "https://test.org"))
            setOf(kept, raced)
        }, password = { error("Unexpected password") })).getOrThrow()
        assertThat(result.importedCount).isEqualTo(1)
        assertThat(result.duplicateCount).isEqualTo(2)
        assertThat(result.skippedCount).isEqualTo(1)
        assertThat(dao.getAllCategories().first().map { it.name }).containsExactly("Work")
        assertThat(File(context.filesDir, "backup_icons").listFiles()!!.single().readText()).isEqualTo("keep")
        assertThat(File(context.filesDir, "html_projects").list()!!.toList()).containsExactly("skip")
        assertThat(repository.allWebApps.first().map { it.name }).containsExactly("existing", "Other device", "Keep")
    }

    @Test
    fun cancellingFullRestoreAtReviewLeavesLocalDataUntouched(): Unit = runBlocking {
        val file = make("nodejs_projects/demo/server.js", "original")
        repository.createWebApp(WebApp(name = "Saved", url = ""))
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        wipeApps()
        file.writeText("newer")
        val failure = runCatching {
            manager.importData(repository, uri, BackupPrompt(review = { preview ->
                assertThat(preview.selective).isFalse()
                assertThat(preview.projects.single().name).isEqualTo("Saved")
                throw kotlinx.coroutines.CancellationException()
            }, password = { error("Unexpected password") }))
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(kotlinx.coroutines.CancellationException::class.java)
        assertThat(file.readText()).isEqualTo("newer")
        assertThat(repository.getWebAppCount()).isEqualTo(0)
    }

    @Test
    fun reviewRejectsUnknownIdsAndEmptySelection(): Unit = runBlocking {
        val id = repository.createWebApp(WebApp(name = "Example", url = ""))
        val (_, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, setOf(id), uri).getOrThrow()
        wipeApps()
        for (ids in listOf(emptySet(), setOf(id, id + 42))) {
            val result = manager.importData(repository, uri, BackupPrompt({ ids }, { error("Unexpected password") }))
            assertThat(result.isFailure).isTrue()
        }
        assertThat(repository.getWebAppCount()).isEqualTo(0)
    }

    @Test
    fun reviewCanBeCancelledAndReopenedWithFreshSelection(): Unit = runBlocking {
        val ids = listOf("One", "Two").map { repository.createWebApp(WebApp(name = it, url = "")) }.toSet()
        val (_, uri) = backupFileUri()
        manager.exportSelectedProjects(repository, ids, uri).getOrThrow()
        wipeApps()
        val model = BackupImport(context, repository, this)
        withTimeout(15000) {
            model.open(uri)
            model.state.first { it is ImportState.Reviewing }
            model.select(emptySet())
            model.confirm()
            assertThat(model.state.value).isInstanceOf(ImportState.Reviewing::class.java)
            model.dismiss()
            model.state.first { it == null }
            assertThat(repository.getWebAppCount()).isEqualTo(0)
            model.open(uri)
            val state = model.state.first { it is ImportState.Reviewing } as ImportState.Reviewing
            assertThat(state.selected).isEqualTo(ids)
            model.select(setOf(ids.first()))
            model.confirm()
            model.confirm()
            val done = model.state.first { it is ImportState.Finished } as ImportState.Finished
            assertThat(done.result.getOrThrow().importedCount).isEqualTo(1)
            assertThat(repository.allWebApps.first().single().name).isEqualTo("One")
        }
    }

    @Test
    fun signingBackupRejectsMismatchedCertificate() {
        val first = PerAppSigningIdentity.identityFor(context, "com.example.first")
        val second = PerAppSigningIdentity.identityFor(context, "com.example.second")
        val mismatched = first.toSigningIdentity().copy(certificate = second.certificate)
        val password = "backup-pair-test"
        val payload = PerAppSigningBackup.encrypt(mapOf(first.packageName to mismatched), password)
        val error = runCatching { PerAppSigningBackup.decrypt(payload, password) }.exceptionOrNull()
        assertThat(error).isInstanceOf(SigningBackupUnreadable::class.java)
    }

    @Test
    fun signingPasswordRetryKeepsSelectionAndRestoresOnlyChosenKey(): Unit = runBlocking {
        val unsigned = repository.createWebApp(WebApp(name = "Unsigned", url = ""))
        val projects = listOf("Review One", "Review Two").map {
            WebApp(name = it, url = "", apkExportConfig = ApkExportConfig(perAppSigningEnabled = true))
        }
        val ids = projects.map { repository.createWebApp(it) }
        val packages = ids.map { ApkBuilder.resolvePackageName(checkNotNull(repository.getWebApp(it))) }
        val keys = packages.map { PerAppSigningIdentity.identityFor(context, it) }
        val password = "backup-review-password"
        val (_, uri) = backupFileUri()
        val saved = manager.exportSelectedProjects(repository, ids.toSet() + unsigned, uri, password).getOrThrow()
        assertThat(saved.signingKeyCount).isEqualTo(2)
        wipeApps()
        keys.forEach { assertThat(it.storeFile.delete()).isTrue() }
        manager.importData(repository, uri, BackupPrompt({ setOf(unsigned) }, { error("Unexpected password") })).getOrThrow()
        assertThat(packages.all { PerAppSigningIdentity.readExisting(context, it) == null }).isTrue()
        var reviews = 0
        val retries = mutableListOf<Boolean>()
        val result = manager.importData(repository, uri, BackupPrompt(review = {
            reviews++
            setOf(ids.first())
        }, password = { invalid ->
            retries.add(invalid)
            check(retries.size <= 2)
            if (invalid) password else "wrong"
        })).getOrThrow()
        assertThat(retries).containsExactly(false, true).inOrder()
        assertThat(reviews).isEqualTo(1)
        assertThat(result.importedCount).isEqualTo(1)
        assertThat(PerAppSigningIdentity.readExisting(context, packages.first())?.certSha256Hex())
            .isEqualTo(keys.first().certSha256Hex())
        assertThat(PerAppSigningIdentity.readExisting(context, packages.last())).isNull()
    }

    @Test
    fun fullRestoreSkipsDuplicateProjectFilesAndIsolatesDirectoryCollisions(): Unit = runBlocking {
        val path = make("nodejs_projects/shared/server.js", "old")
        val node = WebApp(name = "Node", url = "http://127.0.0.1:3000", appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = "shared", projectName = "Node"))
        val source = repository.createWebApp(node)
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        path.writeText("new")
        val duplicate = manager.importAllData(repository, uri).getOrThrow()
        assertThat(duplicate.duplicateCount).isEqualTo(1)
        assertThat(duplicate.importedCount).isEqualTo(0)
        assertThat(path.readText()).isEqualTo("new")
        repository.deleteWebAppById(source)
        repository.createWebApp(node.copy(name = "Other"))
        val result = manager.importAllData(repository, uri).getOrThrow()
        assertThat(result.importedCount).isEqualTo(1)
        val imported = repository.allWebApps.first().single { it.name == node.name }
        val folder = imported.nodejsConfig!!.projectId
        assertThat(folder).isNotEqualTo("shared")
        assertThat(File(context.filesDir, "nodejs_projects/$folder/server.js").readText()).isEqualTo("old")
        assertThat(path.readText()).isEqualTo("new")
    }

    @Test
    fun fullRestoreCannotAdoptUnrelatedLocalSourceWhenBackupHasNoFiles(): Unit = runBlocking {
        val node = WebApp(name = "Node", url = "", appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = "missing", projectName = "Node"))
        repository.createWebApp(node)
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        wipeApps()
        val local = make("nodejs_projects/missing/server.js", "local")
        assertThat(manager.importAllData(repository, uri).isFailure).isTrue()
        assertThat(repository.getWebAppCount()).isEqualTo(0)
        assertThat(local.readText()).isEqualTo("local")
    }

    @Test
    fun fullRestoreRollsBackWhenSettingsCannotBeWritten(): Unit = runBlocking {
        val settings = make("datastore/theme_settings.preferences_pb", "saved")
        val server = make("nodejs_projects/app/server.js", "old")
        repository.createWebApp(WebApp(name = "Node", url = "", appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = "app", projectName = "Node")))
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        wipeApps()
        server.parentFile!!.deleteRecursively()
        check(settings.delete() && settings.mkdir())
        val result = manager.importAllData(repository, uri)
        assertThat(result.exceptionOrNull()).isInstanceOf(java.io.IOException::class.java)
        assertThat(settings.isDirectory).isTrue()
        assertThat(server.exists()).isFalse()
        assertThat(repository.getWebAppCount()).isEqualTo(0)
    }

    @Test
    fun fullRestoreMapsNewExistingAndMissingSourcesWithoutReusingForeignIds(): Unit = runBlocking {
        val source = WebApp(name = "Source", url = "https://one.example")
        val shared = WebApp(name = "Shared", url = "https://two.example")
        val oldId = repository.createWebApp(source)
        val sharedId = repository.createWebApp(shared)
        val multi = WebApp(name = "Group", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = listOf(oldId, sharedId, 999L).map {
                MultiWebSite(id = it.toString(), type = "EXISTING", sourceAppId = it)
            }))
        repository.createWebApp(multi)
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        wipeApps()
        repository.createWebApp(WebApp(id = oldId, name = "Unrelated", url = "https://unrelated.example"))
        val existing = repository.createWebApp(shared)
        val result = manager.importAllData(repository, uri).getOrThrow()
        assertThat(result.duplicateCount).isEqualTo(1)
        val saved = repository.allWebApps.first()
        val newId = saved.single { it.name == source.name }.id
        assertThat(newId).isNotEqualTo(oldId)
        val sites = saved.single { it.name == multi.name }.multiWebConfig!!.sites
        assertThat(sites.map { it.sourceAppId }).containsExactly(newId, existing, 0L).inOrder()
    }

    @Test
    fun fullRestoreRollsBackLocalSettingsProjectsAndRowsOnCancellation(): Unit = runBlocking {
        val settings = make("datastore/theme_settings.preferences_pb", "saved")
        val server = make("nodejs_projects/app/server.js", "old")
        val node = WebApp(name = "Node", url = "", appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = "app", projectName = "Node"))
        repository.createWebApp(node)
        val (_, uri) = backupFileUri()
        manager.exportAllData(repository, uri).getOrThrow()
        wipeApps()
        server.parentFile!!.deleteRecursively()
        settings.writeText("keep")
        val result = runCatching {
            manager.importAllData(repository, uri) { percent, _, _ ->
                if (percent == 100) throw kotlinx.coroutines.CancellationException()
            }
        }
        assertThat(result.exceptionOrNull()).isInstanceOf(kotlinx.coroutines.CancellationException::class.java)
        assertThat(settings.readText()).isEqualTo("keep")
        assertThat(server.exists()).isFalse()
        assertThat(repository.getWebAppCount()).isEqualTo(0)
    }
}
