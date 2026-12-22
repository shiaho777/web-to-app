package com.webtoapp.data.repository

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.app.ProjectDirCleaner
import com.webtoapp.core.host.files.EditorScriptFiles
import com.webtoapp.core.host.files.ProjectCopyFiles
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.home.ProjectNames
import com.webtoapp.data.model.*
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ProjectCopyTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private lateinit var repository: WebAppRepository
    private val web = WebApp(name = "Demo", url = "https://example.org")

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = WebAppRepository(database.webAppDao(), context)
    }

    @After
    fun close() = database.close()

    private fun make(path: String, content: String = path) = File(context.filesDir, path).apply {
        parentFile!!.mkdirs()
        writeText(content)
    }

    private suspend fun duplicate(app: WebApp): WebApp {
        val id = repository.createWebApp(app)
        return repository.getWebApp(repository.duplicateWebApp(id)!!)!!
    }

    @Test
    fun galleryWithAnExistingSingleFileCanBeCopied(): Unit = runBlocking {
        val old = make("media_apps/single.mp4")
        val restored = make("backup_media/restored.png")
        val original = web.copy(appType = AppType.GALLERY, url = "", galleryConfig = GalleryConfig(items = listOf(
            GalleryItem(path = old.path, type = GalleryItemType.VIDEO),
            GalleryItem(path = restored.path, type = GalleryItemType.IMAGE)
        )))
        val items = checkNotNull(duplicate(original).galleryConfig).items
        assertThat(items.map { File(it.path).readText() }).containsExactly(old.readText(), restored.readText())
        assertThat(items.all { File(it.path).parentFile?.name == "gallery_apps" }).isTrue()
    }

    @Test
    fun independentScriptsAssetsAndSigningIdentity(): Unit = runBlocking {
        val code = "window.demo = 1\n".repeat(500)
        val script = make("user_scripts/script_1_test.js", code)
        val icon = make("app_icons/icon.png")
        val splash = make("splash_media/intro.mp4")
        val original = web.copy(
            id = 1,
            packageName = "org.example.demo",
            isActivated = true,
            apkExportConfig = ApkExportConfig(
                customPackageName = "org.example.demo",
                publishedPerAppSigning = PublishedPerAppSigning("org.example.demo", "old")
            ),
            iconPath = icon.path,
            splashConfig = SplashConfig(mediaPath = splash.path),
            webViewConfig = WebViewConfig(injectScripts = listOf(UserScript("test", "FILE_REF:${script.name}")))
        )
        val copy = duplicate(original)
        assertThat(copy.packageName).isNotEqualTo(original.packageName)
        assertThat(copy.apkExportConfig!!.customPackageName).isNull()
        assertThat(copy.apkExportConfig!!.publishedPerAppSigning).isNull()
        assertThat(copy.isActivated).isFalse()
        assertThat(repository.renameWebApp(1, "  Renamed  ")).isTrue()
        assertThat(repository.getWebApp(1)!!.name).isEqualTo("Renamed")
        assertThat(repository.getWebApp(1)!!.packageName).isEqualTo(original.packageName)
        icon.delete()
        splash.delete()
        UserScriptStorage.deleteScriptsForApp(context, 1)
        val reference = copy.webViewConfig.injectScripts.single().code
        assertThat(reference).startsWith("FILE_REF:script_${copy.id}_")
        assertThat(UserScriptStorage.loadScriptCode(context, reference)).isEqualTo(code)
        assertThat(File(copy.iconPath!!).readText()).isEqualTo("app_icons/icon.png")
        assertThat(File(copy.splashConfig!!.mediaPath!!).readText()).isEqualTo("splash_media/intro.mp4")
    }

    @Test
    fun frontendCopiesUnlistedFilesAndRemapsEntries(): Unit = runBlocking {
        val entry = make("html_projects/site/sub/index.html")
        val style = make("html_projects/site/main.css")
        val app = web.copy(appType = AppType.FRONTEND, htmlConfig = HtmlConfig(
            projectId = "site", projectDir = style.parent, files = listOf(HtmlFile("sub/index.html", entry.path))
        ))
        val copy = duplicate(app)
        val html = copy.htmlConfig!!
        assertThat(html.projectId).isNotEqualTo("site")
        val copiedEntry = File(html.files.single().path)
        assertThat(copiedEntry.readText()).isEqualTo(entry.readText())
        assertThat(File(html.projectDir!!, "main.css").readText()).isEqualTo(style.readText())
        copiedEntry.writeText("new")
        ProjectDirCleaner.deleteForApp(context, copy)
        assertThat(copiedEntry.exists()).isFalse()
        assertThat(entry.readText()).isEqualTo("html_projects/site/sub/index.html")
    }

    @Test
    fun nodeSnapshotDoesNotResyncExternalSource(): Unit = runBlocking {
        val file = make("nodejs_projects/source/index.js")
        val app = web.copy(appType = AppType.NODEJS_APP, nodejsConfig = NodeJsConfig(
            projectId = "source", sourceProjectPath = "/other/checkout"
        ))
        val config = duplicate(app).nodejsConfig!!
        assertThat(config.sourceProjectPath).isEmpty()
        ProjectDirCleaner.deleteForApp(context, app)
        assertThat(file.exists()).isFalse()
        assertThat(File(context.filesDir, "nodejs_projects/${config.projectId}/index.js").readText())
            .isEqualTo("nodejs_projects/source/index.js")
    }

    @Test
    fun failedCopiesLeaveNeitherDbRowsNorPartialFiles(): Unit = runBlocking {
        val source = make("html_projects/original/index.html", "a".repeat(200000))
        val id = repository.createWebApp(web.copy(appType = AppType.HTML, htmlConfig = HtmlConfig(projectId = "original")))
        val cancelled = runCatching { repository.duplicateWebApp(id) { throw CancellationException() } }
        assertThat(cancelled.exceptionOrNull()).isInstanceOf(CancellationException::class.java)
        val changed = runCatching { repository.duplicateWebApp(id) { source.appendText("b") } }
        assertThat(changed.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(repository.getWebAppCount()).isEqualTo(1)
        assertThat(source.parentFile!!.parentFile!!.list()!!.toList()).containsExactly("original")
    }

    @Test
    fun conflictingNamesAreRejectedAfterSanitizingAndTruncation(): Unit = runBlocking {
        val id = repository.createWebApp(web.copy(name = "Demo:app"))
        assertThat(runCatching { repository.duplicateWebApp(id, " demo?App ") }.exceptionOrNull())
            .isInstanceOf(IllegalArgumentException::class.java)
        val copy = repository.duplicateWebApp(id)!!
        assertThat(runCatching { repository.renameWebApp(copy, "Demo/app") }.exceptionOrNull())
            .isInstanceOf(IllegalArgumentException::class.java)
        val long = "a".repeat(60)
        val first = ProjectNames(listOf(long)).suggestion(long, " (copy)")
        val names = ProjectNames(listOf(long, first))
        assertThat(names.conflicts(long + "b")).isTrue()
        val next = names.suggestion(long, " (copy)")
        assertThat(next).endsWith(" (copy) 2")
        assertThat(names.conflicts(next)).isFalse()
    }

    @Test
    fun restoredGalleryAndWebViewAssetsAreIndependentAndCleanedUp(): Unit = runBlocking {
        val image = make("backup_gallery/photo.jpg")
        val thumb = make("backup_gallery/thumb.jpg")
        val error = make("media_apps/error.mp4")
        val icon = make("website_icons/favicon.png")
        val app = web.copy(
            iconPath = icon.path,
            appType = AppType.GALLERY,
            galleryConfig = GalleryConfig(items = listOf(
                GalleryItem(path = image.path, type = GalleryItemType.IMAGE, thumbnailPath = thumb.path)
            )),
            webViewConfig = WebViewConfig(
                floatingWindowConfig = FloatingWindowConfig(minimizedIconPath = icon.path),
                errorPageConfig = web.webViewConfig.errorPageConfig.copy(customMediaPath = error.path)
            )
        )
        val copy = duplicate(app)
        val item = copy.galleryConfig!!.items.single()
        val files = listOf(item.path, item.thumbnailPath!!, copy.iconPath!!, copy.webViewConfig.errorPageConfig.customMediaPath!!)
        val originals = listOf(image, thumb, icon, error)
        for ((path, source) in files.zip(originals)) {
            assertThat(File(path)).isNotEqualTo(source.canonicalFile)
            assertThat(File(path).readText()).isEqualTo(source.readText())
        }
        assertThat(copy.webViewConfig.floatingWindowConfig.minimizedIconPath).isEqualTo(copy.iconPath)
        ProjectCopyFiles.deleteUnusedCopies(context, copy, listOf(app))
        assertThat(originals.all { it.exists() }).isTrue()
        assertThat(files.none { File(it).exists() }).isTrue()
    }

    @Test
    fun legacySharedProjectsAndScriptsSurviveDeletionOfOriginal() {
        val entry = make("html_projects/old/index.html")
        val script = make("user_scripts/script_4_shared.js")
        val source = web.copy(id = 4, appType = AppType.HTML, htmlConfig = HtmlConfig(projectId = "old"),
            webViewConfig = WebViewConfig(injectScripts = listOf(UserScript("test", "FILE_REF:${script.name}"))))
        val remaining = listOf(source.copy(id = 8))
        ProjectDirCleaner.deleteForApp(context, source, remaining)
        EditorScriptFiles.deleteForApp(context, 4, remaining)
        assertThat(entry.exists()).isTrue()
        assertThat(script.exists()).isTrue()
    }

    @Test
    fun multiWebCopiesItsLocalSiteFilesWithoutAdoptingLinkedSites(): Unit = runBlocking {
        val linked = make("html_projects/external/index.html")
        val local = make("html_projects/sites/one.html")
        val source = web.copy(appType = AppType.MULTI_WEB, multiWebConfig = MultiWebConfig(
            projectId = "sites", sites = listOf(
                MultiWebSite(type = "LOCAL", localFilePath = "one.html"),
                MultiWebSite(type = "EXISTING", sourceProjectId = "external")
            )
        ))
        val copy = duplicate(source)
        val config = copy.multiWebConfig!!
        assertThat(config.sites.last().sourceProjectId).isEqualTo("external")
        assertThat(config.projectId).isNotEqualTo("sites")
        val copiedFile = File(context.filesDir, "html_projects/${config.projectId}/one.html")
        assertThat(copiedFile.readText()).isEqualTo(local.readText())
        ProjectDirCleaner.deleteForApp(context, copy, listOf(source))
        assertThat(copiedFile.exists()).isFalse()
        assertThat(linked.exists()).isTrue()
        assertThat(local.exists()).isTrue()
    }

    @Test
    fun invalidPathsAndMissingScriptsFailWithoutSaving(): Unit = runBlocking {
        val entry = make("html_projects/site/index.html")
        val source = web.copy(appType = AppType.HTML, htmlConfig = HtmlConfig(projectId = "../html_projects/site"))
        val id = repository.createWebApp(source)
        assertThat(runCatching { repository.duplicateWebApp(id) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        ProjectDirCleaner.deleteForApp(context, source)
        assertThat(entry.exists()).isTrue()
        val broken = repository.createWebApp(web.copy(webViewConfig = WebViewConfig(
            injectScripts = listOf(UserScript("missing", "FILE_REF:missing.js"))
        )))
        assertThat(runCatching { repository.duplicateWebApp(broken) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(repository.getWebAppCount()).isEqualTo(2)
    }
}
