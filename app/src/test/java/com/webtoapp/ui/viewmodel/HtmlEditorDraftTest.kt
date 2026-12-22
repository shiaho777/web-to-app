package com.webtoapp.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.HtmlProjectProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class HtmlEditorDraftTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var draft: HtmlEditorDraft
    private lateinit var source: File
    private lateinit var project: WebApp
    private val handle = SavedStateHandle()

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Default)
        source = File(context.filesDir, "html_projects/published/index.html").apply {
            parentFile?.mkdirs()
            writeText("original")
        }
        val file = HtmlFile(source.name, source.path, HtmlFileType.HTML)
        project = WebApp(
            name = "Published",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(projectId = "published", files = listOf(file))
        )
        draft = HtmlEditorDraft(context, project, null, null, handle)
    }

    @After
    fun tearDown() {
        try {
            runBlocking { draft.release() }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun HtmlEditorDraft.release() {
        viewModelScope.cancel()
        withTimeout(5000) { cleanup.join() }
    }

    private suspend fun awaitIdle(target: HtmlEditorDraft = draft) = withTimeout(5000) {
        while (target.action != null) delay(5)
    }

    private fun recreate(app: WebApp = project): HtmlEditorDraft {
        assertThat(handle.keys()).containsExactly("htmlDraftId")
        val restored = SavedStateHandle(mapOf("htmlDraftId" to checkNotNull(handle.get<String>("htmlDraftId"))))
        return HtmlEditorDraft(context, app, null, null, restored)
    }

    @Test
    fun newHtmlFileReportsTheActualViewportWithoutEditingPublishedFiles() = runBlocking {
        awaitIdle()
        draft.open(HtmlFileType.HTML, null)
        val page = checkNotNull(draft.document).initial
        assertThat(page).contains("devicePixelRatio")
        assertThat(page).contains("navigator.userAgent")
        assertThat(page).contains("addEventListener('resize', measure)")
        assertThat(source.readText()).isEqualTo("original")
    }

    @Test
    fun restoredEntryKeepsStagedFileAndUnsavedCodeSeparate() = runBlocking {
        awaitIdle()
        draft.open(HtmlFileType.HTML)
        awaitIdle()
        draft.saveDocument("staged")
        awaitIdle()
        draft.open(HtmlFileType.HTML)
        awaitIdle()
        val editor = checkNotNull(draft.document).editor
        val input = TextFieldValue("abc".repeat(80000), TextRange(19, 4))
        editor.value.value = input
        editor.showSearch.value = true
        editor.showReplace.value = true
        editor.query.value = "abc"
        editor.replacement.value = "xyz"
        editor.softWrap.value = false
        editor.horizontalOffset.intValue = 33
        editor.verticalOffset.intValue = 72
        draft.checkpoint()
        val restored = recreate()
        try {
            awaitIdle(restored)
            assertThat(restored.recovered).isTrue()
            draft.release()
            val document = checkNotNull(restored.document)
            assertThat(document.initial).isEqualTo("staged")
            assertThat(document.editor.value.value).isEqualTo(input)
            assertThat(document.editor.showReplace.value).isTrue()
            assertThat(document.editor.query.value).isEqualTo("abc")
            assertThat(document.editor.replacement.value).isEqualTo("xyz")
            assertThat(document.editor.softWrap.value).isFalse()
            assertThat(document.editor.horizontalOffset.intValue).isEqualTo(33)
            assertThat(document.editor.verticalOffset.intValue).isEqualTo(72)
            assertThat(File(restored.files.single().path).readText()).isEqualTo("staged")
            assertThat(source.readText()).isEqualTo("original")
        } finally {
            restored.release()
        }
    }

    @Test
    fun aChangedProjectRequiresExplicitDiscardBeforeOpening() = runBlocking {
        awaitIdle()
        draft.appName.value = "stale"
        draft.checkpoint()
        val restored = recreate(project.copy(updatedAt = project.updatedAt + 1))
        try {
            awaitIdle(restored)
            assertThat(restored.recoveryFailed).isTrue()
            assertThat(restored.initialized).isFalse()
            restored.discardRecovery()
            awaitIdle(restored)
            assertThat(restored.initialized).isTrue()
            assertThat(restored.modified).isFalse()
            assertThat(restored.appName.value).isEqualTo(project.name)
            assertThat(source.readText()).isEqualTo("original")
        } finally {
            restored.release()
        }
    }

    @Test
    fun savingAndDiscardingCodeLeavesPublishedFilesIntact() = runBlocking {
        awaitIdle()
        draft.open(HtmlFileType.HTML)
        awaitIdle()
        assertThat(draft.document?.initial).isEqualTo("original")
        draft.saveDocument("edited")
        awaitIdle()
        val copy = File(draft.files.single().path)
        assertThat(copy.readText()).isEqualTo("edited")
        assertThat(draft.modified).isTrue()
        draft.release()
        assertThat(copy.exists()).isFalse()
        assertThat(source.readText()).isEqualTo("original")
    }

    @Test
    fun failedReadNeverOpensAnEmptyEditor() = runBlocking {
        awaitIdle()
        source.delete()
        draft.open(HtmlFileType.HTML)
        awaitIdle()
        assertThat(draft.document).isNull()
        assertThat(draft.error).isNotNull()
        assertThat(draft.modified).isFalse()
    }

    @Test
    fun referencesUseDraftNamesEvenWhenFilesHaveDifferentParents() {
        val page = File(context.cacheDir, "draft.html").apply {
            writeText("""<link rel="stylesheet" href="../styles/main.css?v=2"><img src="removed.png">""")
        }
        val style = File(context.filesDir, "alternate.css").apply { writeText("body {}") }
        File(page.parentFile, "removed.png").writeBytes(byteArrayOf(1))
        val analysis = HtmlProjectProcessor.analyzeProject(
            htmlFilePath = page.path,
            cssFilePath = style.path,
            jsFilePath = null,
            projectFiles = mapOf("pages/index.html" to page.path, "styles/main.css" to style.path)
        )
        val references = analysis.htmlFiles.single().references
        assertThat(references.single { it.originalPath.endsWith("v=2") }.resolvedPath).isEqualTo(style.path)
        assertThat(references.single { it.originalPath == "removed.png" }.isValid).isFalse()
    }

    @Test
    fun sameNameImportOnlyReplacesTheDraftAfterConfirmation() = runBlocking {
        awaitIdle()
        val imported = File(context.cacheDir, "index.html").apply { writeText("replacement") }
        draft.importFile(Uri.fromFile(imported))
        awaitIdle()
        assertThat(draft.pendingReplacement?.name).isEqualTo(source.name)
        assertThat(draft.modified).isFalse()
        draft.confirmReplacement(true)
        assertThat(File(draft.files.single().path).readText()).isEqualTo("replacement")
        assertThat(source.readText()).isEqualTo("original")
    }
}
