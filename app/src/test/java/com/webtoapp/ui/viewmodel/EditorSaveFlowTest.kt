package com.webtoapp.ui.viewmodel

import android.app.Application
import android.database.sqlite.SQLiteFullException
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.host.html.HtmlHistory
import com.webtoapp.core.host.html.HtmlUpdate
import com.webtoapp.core.host.html.nextHtmlVersion
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.ui.screens.htmlRevisionTree
import com.webtoapp.data.dao.WebAppDao
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.GalleryConfig
import com.webtoapp.data.model.GalleryItem
import com.webtoapp.data.model.GalleryItemType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.MediaConfig
import com.webtoapp.data.model.PythonAppConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.AppCategoryRepository
import com.webtoapp.data.repository.WebAppRepository
import com.webtoapp.ui.screens.GalleryEditorDraft
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class EditorSaveFlowTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Default)
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `legacy media keeps playback settings and can become an album without changing project identity`(): Unit = runBlocking {
        val dao = database.webAppDao()
        val viewModel = mainViewModel(dao)
        for (type in listOf(AppType.IMAGE, AppType.VIDEO)) {
            val source = File(context.filesDir, "legacy-$type").apply { writeText("original") }
            val media = MediaConfig(source.path, fillScreen = false, keepScreenOn = false, backgroundColor = "#123456")
            val app = WebApp(name = type.name, url = source.path, appType = type, mediaConfig = media, packageName = "a.b.c")
            val id = dao.insert(app)
            val draft = GalleryEditorDraft().apply { load(app) }
            assertThat(draft.preferSingle).isTrue()
            assertThat(draft.keepScreenOn).isFalse()
            assertThat(draft.fillScreen).isFalse()
            assertThat(draft.background).isEqualTo("#123456")
            viewModel.updateMediaApp(id, app.name, type, null, media, null)
            assertThat(dao.getWebAppById(id)?.mediaConfig).isEqualTo(media)
            val gallery = GalleryConfig(items = draft.items.value, showThumbnailBar = false, rememberPosition = true)
            viewModel.updateGalleryApp(id, app.name, gallery, null)
            val updated = checkNotNull(dao.getWebAppById(id))
            assertThat(updated.appType).isEqualTo(AppType.GALLERY)
            assertThat(updated.packageName).isEqualTo(app.packageName)
            assertThat(updated.mediaConfig).isNull()
            assertThat(updated.galleryConfig).isEqualTo(gallery)
            assertThat(source.readText()).isEqualTo("original")
            val album = GalleryEditorDraft().apply { load(updated) }
            assertThat(album.preferSingle).isFalse()
            assertThat(album.thumbnails).isFalse()
            assertThat(album.resume).isTrue()
        }
    }

    @Test
    fun `editing a Python app retains its stored icon and saves the new configuration`(): Unit = runBlocking {
        val dao = database.webAppDao()
        val viewModel = mainViewModel(dao)
        val icons = File(context.filesDir, "app_icons").apply { mkdirs() }
        val original = PythonAppConfig(projectId = "python-source", serverPort = 8010)
        val edited = original.copy(serverPort = 8011)

        for (name in listOf("existing.png", "literal %20 #?.png")) {
            val icon = File(icons, name).apply { writeText("existing icon") }
            val id = dao.insert(WebApp(
                name = "Python project",
                url = "",
                appType = AppType.PYTHON_APP,
                iconPath = icon.absolutePath,
                pythonAppConfig = original
            ))

            viewModel.updatePythonApp(id, "Edited Python project", edited, Uri.parse(icon.absolutePath))

            val saved = checkNotNull(dao.getWebAppById(id))
            assertThat(saved.name).isEqualTo("Edited Python project")
            assertThat(saved.pythonAppConfig).isEqualTo(edited)
            assertThat(saved.iconPath).isEqualTo(icon.absolutePath)
            assertThat(icon.readText()).isEqualTo("existing icon")
        }
        assertThat(icons.list().orEmpty().asList()).containsExactly("existing.png", "literal %20 #?.png")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `editing imports a selected content URI even when its path equals the stored icon path`(): Unit = runBlocking {
        val dao = database.webAppDao()
        val icon = File(context.filesDir, "app_icons/previous.png").apply {
            parentFile?.mkdirs()
            writeText("previous icon")
        }
        val config = PythonAppConfig(projectId = "python-source")
        val id = dao.insert(WebApp(
            name = "Python project",
            url = "",
            appType = AppType.PYTHON_APP,
            iconPath = icon.absolutePath,
            pythonAppConfig = config
        ))
        val selected = Uri.Builder().scheme("content").authority("replacement").path(icon.absolutePath).build()
        val bytes = ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            output.toByteArray()
        }
        shadowOf(context.contentResolver).registerInputStreamSupplier(selected) { ByteArrayInputStream(bytes) }

        mainViewModel(dao).updatePythonApp(id, "Edited Python project", config, selected)

        val saved = checkNotNull(dao.getWebAppById(id))
        val replacement = File(checkNotNull(saved.iconPath))
        assertThat(replacement.absolutePath).isNotEqualTo(icon.absolutePath)
        assertThat(replacement.length()).isGreaterThan(0L)
        assertThat(icon.exists()).isFalse()
    }

    @Test
    fun `gallery waits for the insert, retains imports after failure and can retry`(): Unit = runBlocking {
        val realDao = database.webAppDao()
        val insertStarted = CompletableDeferred<Unit>()
        val failInsert = CompletableDeferred<Unit>()
        val dao = object : WebAppDao by realDao {
            override suspend fun insert(webApp: WebApp): Long {
                if (!failInsert.isCompleted) {
                    insertStarted.complete(Unit)
                    failInsert.await()
                    throw SQLiteFullException("simulated database failure")
                }
                return realDao.insert(webApp)
            }
        }
        val viewModel = mainViewModel(dao)
        val editor = EditorSaveViewModel()
        val draft = GalleryEditorDraft()
        val media = File(context.filesDir, "gallery-draft.mp4").apply { writeText("test media") }
        val item = GalleryItem(path = media.path, type = GalleryItemType.VIDEO)
        draft.trackImportedItem(item)
        val config = GalleryConfig(items = listOf(item))

        fun submit(): CompletableDeferred<Boolean> {
            val finished = CompletableDeferred<Boolean>()
            draft.isSaving = true
            assertThat(editor.submit(onFinished = {
                draft.finishSave(it)
                finished.complete(it)
            }) {
                viewModel.saveGalleryApp("Retained gallery", config, null)
            }).isTrue()
            return finished
        }

        val first = submit()
        withTimeout(5_000) { insertStarted.await() }
        assertThat(editor.state.value).isInstanceOf(EditorSaveState.Saving::class.java)
        assertThat(editor.submit { error("Duplicate save reached the database") }).isFalse()
        assertThat(realDao.getCount()).isEqualTo(0)

        failInsert.complete(Unit)
        assertThat(withTimeout(5_000) { first.await() }).isFalse()
        assertThat(editor.state.value).isInstanceOf(EditorSaveState.Failed::class.java)
        assertThat(media.exists()).isTrue()
        assertThat(draft.importedItems).containsKey(item.id)

        editor.dismissError()
        assertThat(withTimeout(5_000) { submit().await() }).isTrue()
        assertThat(editor.state.value).isEqualTo(EditorSaveState.Saved)
        assertThat(realDao.getAllWebApps().first().single().galleryConfig?.items).containsExactly(item)
        assertThat(draft.importedItems).isEmpty()
        assertThat(media.exists()).isTrue()
    }

    @Test
    fun `saving HTML settings keeps the original project and unlisted resources`(): Unit = runBlocking {
        val dao = database.webAppDao()
        val project = File(context.filesDir, "html_projects/published").apply { mkdirs() }
        val page = File(project, "main.html").apply { writeText("<html>Saved</html>") }
        val nested = File(project, "assets/extra.bin").apply {
            parentFile?.mkdirs()
            writeText("extra")
        }
        val original = HtmlConfig(
            projectId = "published",
            projectDir = project.path,
            entryFile = page.name,
            files = listOf(htmlFile(page))
        )
        val id = dao.insert(WebApp(name = "HTML", url = "", appType = AppType.HTML, htmlConfig = original))
        val edited = HtmlConfig(entryFile = page.name, files = listOf(htmlFile(page)), enableJavaScript = false)

        val model = mainViewModel(dao)
        model.updateHtmlApp(id, "Renamed", edited, null)

        val saved = checkNotNull(dao.getWebAppById(id))
        assertThat(saved.name).isEqualTo("Renamed")
        assertThat(saved.htmlConfig).isEqualTo(original.copy(enableJavaScript = false))
        val discovered = File(project, "extra.css").apply { writeText("body {}") }
        val files = edited.files + HtmlFile(discovered.name, discovered.path, HtmlFileType.CSS)
        model.updateHtmlApp(id, "Renamed", edited.copy(files = files), null)
        val restored = checkNotNull(dao.getWebAppById(id)?.htmlConfig)
        assertThat(restored.projectId).isEqualTo(original.projectId)
        assertThat(restored.files).isEqualTo(files)
        assertThat(nested.readText()).isEqualTo("extra")
        assertThat(page.readText()).contains("Saved")
    }

    @Test
    fun `failed HTML update preserves the old project and imported draft until a retry commits`(): Unit = runBlocking {
        val realDao = database.webAppDao()
        val projects = File(context.filesDir, "html_projects")
        val oldFile = File(projects, "published/index.html").apply {
            parentFile?.mkdirs()
            writeText("<html><body>Published</body></html>")
        }
        val input = File(context.cacheDir, "html_temp/index.html").apply {
            parentFile?.mkdirs()
            writeText("<html><body>Draft</body></html>")
        }
        val savedId = realDao.insert(WebApp(
            name = "Published",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(projectId = "published", files = listOf(htmlFile(oldFile)))
        ))
        var failUpdate = true
        val dao = object : WebAppDao by realDao {
            override suspend fun updatePreservingPublishedIdentity(webApp: WebApp, formerAutoPackageName: String?): Boolean {
                if (failUpdate) throw SQLiteFullException("simulated database failure")
                return realDao.updatePreservingPublishedIdentity(webApp, formerAutoPackageName)
            }
        }
        val viewModel = mainViewModel(dao)
        val config = HtmlConfig(files = listOf(htmlFile(input)))

        val failed = runCatching { viewModel.updateHtmlApp(savedId, "Updated", config, null) }
        assertThat(failed.exceptionOrNull()).isInstanceOf(SQLiteFullException::class.java)
        assertThat(realDao.getWebAppById(savedId)?.htmlConfig?.projectId).isEqualTo("published")
        assertThat(projects.list().orEmpty()).asList().containsExactly("published")
        val history = HtmlHistory(context, checkNotNull(realDao.getWebAppById(savedId)))
        assertThat(history.revisions(HtmlConfig(projectId = "published"))).isEmpty()
        assertThat(oldFile.readText()).contains("Published")
        assertThat(input.readText()).contains("Draft")

        failUpdate = false
        viewModel.updateHtmlApp(savedId, "Updated", config, null)
        val after = checkNotNull(realDao.getWebAppById(savedId))
        assertThat(after.name).isEqualTo("Updated")
        assertThat(history.revisions(checkNotNull(after.htmlConfig))).hasSize(2)
        assertThat(File(checkNotNull(after.htmlConfig).files.single().path).readText()).contains("Draft")
        assertThat(oldFile.exists()).isFalse()
        assertThat(input.exists()).isFalse()
    }

    @Test
    fun `reviewed HTML replacement and branching preserve identity, settings and both lines of history`(): Unit = runBlocking {
        val dao = database.webAppDao()
        val model = mainViewModel(dao)
        val root = File(context.filesDir, "html_projects/initial").apply { mkdirs() }
        val entry = File(root, "start.html").apply { writeText("one") }
        File(root, "old.js").writeText("old")
        val shared = File(root, "static/logo.png").apply { parentFile!!.mkdirs(); writeText("same") }
        val config = HtmlConfig(
            projectId = "initial", entryFile = entry.name, files = listOf(htmlFile(entry)),
            backgroundColor = "#112233", allowFileAccess = false
        )
        val id = dao.insert(WebApp(
            name = "HTML", url = "", appType = AppType.HTML, packageName = "org.example.stable",
            htmlConfig = config, apkExportConfig = ApkExportConfig(customVersionCode = 5, customVersionName = "1.3.5")
        ))
        val original = checkNotNull(dao.getWebAppById(id))
        val history = HtmlHistory(context, original)
        val source = File(context.cacheDir, "folder_import_test").apply { mkdirs() }
        File(source, entry.name).writeText("two")
        File(source, "new.js").writeText("new")
        shared.copyTo(File(source, "static/logo.png"))
        val before = history.snapshot(config)
        val after = history.snapshot(source, entry.name)
        val changes = after.changesFrom(before)
        assertThat(changes.added).containsExactly("new.js")
        assertThat(changes.removed).containsExactly("old.js")
        assertThat(changes.modified).containsExactly("start.html")
        val version = nextHtmlVersion(original, emptyList(), 8)
        assertThat(version).isEqualTo(9 to "1.3.6")
        val review = HtmlUpdate(before, after, note = "Second", version = version)
        File(source, "new.js").delete()
        val failed = runCatching { model.replaceHtmlProject(original, config, source.path, review) }
        assertThat(failed.isFailure).isTrue()
        assertThat(dao.getWebAppById(id)).isEqualTo(original)
        assertThat(history.revisions(config)).isEmpty()
        assertThat(entry.readText()).isEqualTo("one")
        File(source, "new.js").writeText("new")
        model.replaceHtmlProject(original, config, source.path, review)
        val second = checkNotNull(dao.getWebAppById(id))
        val current = checkNotNull(second.htmlConfig)
        assertThat(second.packageName).isEqualTo(original.packageName)
        assertThat(current.backgroundColor).isEqualTo(config.backgroundColor)
        assertThat(current.allowFileAccess).isFalse()
        assertThat(second.apkExportConfig?.customVersionCode).isEqualTo(9)
        assertThat(source.exists()).isFalse()
        assertThat(root.exists()).isFalse()
        val revisions = history.revisions(current)
        assertThat(revisions.map { it.note }).containsExactly("", "Second").inOrder()
        assertThat(history.read(revisions.first())).isEqualTo(before)
        assertThat(history.read(revisions.last())).isEqualTo(after)
        val objects = File(context.noBackupFilesDir, "html_history/$id-${second.createdAt}/objects")
        assertThat(objects.walk().filter { it.isFile }.count()).isEqualTo(7)
        val branch = HtmlUpdate(after, before, revisions.first(), "Fork", nextHtmlVersion(second, revisions, null))
        model.replaceHtmlProject(second, current, null, branch)
        val third = checkNotNull(dao.getWebAppById(id))
        val restored = checkNotNull(third.htmlConfig)
        assertThat(history.snapshot(restored)).isEqualTo(before)
        assertThat(third.apkExportConfig?.customVersionCode).isEqualTo(10)
        val tree = history.revisions(restored)
        assertThat(tree.map { it.parent }).containsExactly(null, 1, 1).inOrder()
        assertThat(htmlRevisionTree(tree).map { it.first.number }).containsExactly(1, 3, 2).inOrder()
        assertThat(history.read(tree[1])).isEqualTo(after)
        assertThat(nextHtmlVersion(original, tree, null)?.first).isEqualTo(11)
        assertThat(nextHtmlVersion(original, tree, Int.MAX_VALUE.toLong())).isNull()
        assertThat(runCatching { model.replaceHtmlProject(second, current, null, branch) }.isFailure).isTrue()
        assertThat(history.revisions(restored)).isEqualTo(tree)
        history.clear()
        assertThat(history.revisions(restored)).isEmpty()
        assertThat(history.snapshot(restored)).isEqualTo(before)
    }

    private fun mainViewModel(dao: WebAppDao): MainViewModel =
        MainViewModel(context, WebAppRepository(dao), AppCategoryRepository(database.appCategoryDao()))

    private fun htmlFile(file: File): HtmlFile = HtmlFile(file.name, file.path, HtmlFileType.HTML)
}
