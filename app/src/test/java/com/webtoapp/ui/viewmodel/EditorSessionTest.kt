package com.webtoapp.ui.viewmodel

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.dao.WebAppDao
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.AppCategory
import com.webtoapp.data.model.SplashConfig
import com.webtoapp.data.model.UserScript
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.AppCategoryRepository
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class EditorSessionTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var database: AppDatabase
    private val dao get() = database.webAppDao()
    private val scripts get() = File(context.filesDir, "user_scripts").listFiles().orEmpty().toSet()

    private fun editor(source: WebAppDao = dao) =
        MainViewModel(context, WebAppRepository(source), AppCategoryRepository(database.appCategoryDao()))

    @Before
    fun prepare() {
        Dispatchers.setMain(Dispatchers.Default)
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun close() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun homeProjectIsReadyWithoutASecondQueryOrDraftReset(): Unit = runBlocking {
        val app = WebApp(id = 42L, name = "Original", url = "https://example.invalid", iconPath = "/icons/app.png")
        val vm = editor(object : WebAppDao by dao {
            override suspend fun getWebAppById(id: Long): WebApp? = error("Unexpected second query")
        })
        vm.initializeFromHome(app)
        assertThat(vm.currentApp.value).isEqualTo(app)
        assertThat(vm.editState.value.iconUri.toString()).isEqualTo(app.iconPath)
        assertThat(vm.editControls.value.changed).isFalse()
        vm.updateEditState { copy(name = "Draft") }
        vm.initializeFromHome(app)
        assertThat(vm.openEditor(app.id, null)).isTrue()
        assertThat(vm.editState.value.name).isEqualTo("Draft")
    }

    @Test
    fun reopeningRouteKeepsWorkAndDoesNotLeakToAnotherProject(): Unit = runBlocking {
        val id = dao.insert(WebApp(name = "One", url = "https://one.example"))
        val other = dao.insert(WebApp(name = "Two", url = "https://two.example"))
        val vm = editor()
        assertThat(vm.openEditor(id, null)).isTrue()
        vm.updateEditState { copy(name = "Edited") }
        vm.openEditor(id, null)
        assertThat(vm.editState.value.name).isEqualTo("Edited")
        val second = editor()
        second.openEditor(other, null)
        assertThat(second.editState.value.name).isEqualTo("Two")
        assertThat(second.editControls.value).isEqualTo(EditControls())
        assertThat(editor().openEditor(555L, null)).isFalse()
    }

    @Test
    fun previewSavesOnceAndKeepsCategoryAndIndependentScripts(): Unit = runBlocking {
        val vm = editor()
        val category = database.appCategoryDao().insert(AppCategory(name = "Work"))
        vm.openEditor(null, category)
        val content = listOf("x".repeat(3000), "y".repeat(4000))
        vm.updateEditState {
            copy(
                name = "Web", url = "example.com",
                webViewConfig = webViewConfig.copy(injectScripts = content.map { UserScript("same", it) })
            )
        }
        val id = vm.saveAndPreview()!!
        val saved = dao.getWebAppById(id)!!
        assertThat(saved.categoryId).isEqualTo(category)
        assertThat(vm.editControls.value).isEqualTo(EditControls())
        assertThat(saved.webViewConfig.injectScripts.all { it.code.startsWith("FILE_REF:script_${id}_") }).isTrue()
        assertThat(vm.saveAndPreview()).isEqualTo(id)
        assertThat(dao.getCount()).isEqualTo(1)
        assertThat(dao.getWebAppById(id)!!.updatedAt).isEqualTo(saved.updatedAt)
        val restored = editor()
        restored.initializeFromHome(saved)
        assertThat(restored.currentApp.value).isNull()
        restored.openEditor(id, null)
        assertThat(restored.editState.value.webViewConfig.injectScripts.map { it.code }).isEqualTo(content)
        restored.updateEditState { copy(name = "Another") }
        restored.restoreEdit(false)
        assertThat(restored.editControls.value.changed).isFalse()
    }

    @Test
    fun failedSaveKeepsOriginalScriptAndRetryableDraft(): Unit = runBlocking {
        val vm = editor()
        vm.updateEditState {
            copy(name = "A", url = "example.org",
                webViewConfig = webViewConfig.copy(injectScripts = listOf(UserScript("test", "a".repeat(3000)))))
        }
        val id = vm.saveAndPreview()!!
        val original = dao.getWebAppById(id)!!
        val before = scripts
        val failed = editor(object : WebAppDao by dao {
            override suspend fun updatePreservingPublishedIdentity(webApp: WebApp, formerAutoPackageName: String?): Boolean {
                throw IOException("Disk full")
            }
        })
        failed.openEditor(id, null)
        failed.updateEditState {
            copy(webViewConfig = webViewConfig.copy(injectScripts = listOf(UserScript("test", "b".repeat(3000)))))
        }
        assertThat(failed.saveAndPreview()).isNull()
        assertThat(failed.uiState.value).isInstanceOf(UiState.Error::class.java)
        assertThat(failed.editControls.value.changed).isTrue()
        assertThat(scripts).isEqualTo(before)
        val originalRef = original.webViewConfig.injectScripts.single().code
        assertThat(UserScriptStorage.loadScriptCode(context, originalRef)).isEqualTo("a".repeat(3000))
        failed.restoreEdit(false)
        assertThat(failed.uiState.value).isEqualTo(UiState.Idle)
    }

    @Test
    fun clearingSplashIsUndoableAndDeletedAppIsNotRecreated(): Unit = runBlocking {
        val vm = editor()
        val id = dao.insert(WebApp(name = "Web", url = "https://example.org",
            splashEnabled = true, splashConfig = SplashConfig(mediaPath = "/one.png")))
        vm.openEditor(id, null)
        vm.clearSplashMedia()
        assertThat(vm.editControls.value.changed).isTrue()
        vm.restoreEdit(false)
        assertThat(vm.editState.value.savedSplashPath).isEqualTo("/one.png")
        assertThat(vm.editControls.value.changed).isFalse()
        vm.restoreEdit(true)
        dao.deleteById(id)
        assertThat(vm.saveAndPreview()).isNull()
        assertThat(vm.editControls.value.changed).isTrue()
        assertThat(dao.getCount()).isEqualTo(0)
    }
}
