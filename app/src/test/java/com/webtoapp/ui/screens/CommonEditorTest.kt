package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import java.io.File
import java.nio.file.Files
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.viewmodel.EditorHistory
import com.webtoapp.ui.viewmodel.withBrowserToolbarEnabled
import org.junit.Test

class CommonEditorTest {

    @Test
    fun pluginButtonChangeBelongsOnlyToPluginsAndRestoresIndependently() {
        val saved = EditState(appType = AppType.WEB, pluginsEnabled = true, pluginIds = setOf("reader"))
        val draft = saved.copy(webViewConfig = saved.webViewConfig.copy(hidePluginFloatingButton = true))
        val change = commonChanges(saved, draft).single()
        assertThat(change.card).isEqualTo(EditorConfigCard.PLUGINS)
        val edited = draft.copy(webViewConfig = draft.webViewConfig.copy(textZoomPercent = 125))
        assertThat(change.restore(edited, saved)).isEqualTo(saved.copy(webViewConfig = saved.webViewConfig.copy(textZoomPercent = 125)))
    }
    @Test
    fun undoSelectionOnlyDoesNotResetZoomOrEnableTheAccent() {
        val original = EditState(appType = AppType.WEB)
        val browser = original.webViewConfig
        val draft = original.copy(webViewConfig = browser.copy(
            controlAccent = browser.controlAccent.copy(selectionEnabled = true), textZoomPercent = 125
        ))
        val change = commonChanges(original, draft).single { it.card == EditorConfigCard.CONTROL_ACCENT }
        val restored = change.restore(draft, original).webViewConfig
        assertThat(restored.controlAccent).isEqualTo(browser.controlAccent)
        assertThat(restored.textZoomPercent).isEqualTo(125)
    }

    @Test
    fun frontendPreviewUsesTheActualEntryWhenTheFileListIsEmpty() {
        val filesDir = Files.createTempDirectory("common-preview").toFile()
        try {
            val config = HtmlConfig(projectId = "site", entryFile = "public/index.html")
            assertThat(config.previewEntryExists(filesDir)).isFalse()
            val file = File(filesDir, "html_projects/site/public/index.html")
            file.parentFile!!.mkdirs()
            file.writeText("ok")
            assertThat(config.previewEntryExists(filesDir)).isTrue()
            assertThat(config.copy(entryFile = "../site/public/index.html").previewEntryExists(filesDir)).isFalse()
        } finally {
            filesDir.deleteRecursively()
        }
    }

    @Test
    fun notificationChangeCanBeRestoredWithoutResettingOtherFeatures() {
        val saved = EditState(appType = AppType.HTML)
        val draft = saved.copy(
            apkExportConfig = saved.apkExportConfig.copy(notificationEnabled = !saved.apkExportConfig.notificationEnabled)
        )
        val change = commonChanges(saved, draft).single()
        assertThat(change.card).isEqualTo(EditorConfigCard.NOTIFICATIONS)
        val edited = draft.copy(pluginsEnabled = true)
        assertThat(change.restore(edited, saved)).isEqualTo(saved.copy(pluginsEnabled = true))
    }

    @Test
    fun everyVisibleCardHasOneContinuousScrollDestination() {
        for (type in AppType.entries) {
            for (external in if (type == AppType.WEB) listOf(false, true) else listOf(false)) {
                val cards = editorCards(type, external)
                assertThat(cards).containsExactlyElementsIn(
                    EditorConfigCard.entries.filter { it != EditorConfigCard.WEB_LAUNCH && it.isVisible(type, external) }
                ).inOrder()
                cards.forEachIndexed { index, card ->
                    assertThat(card.listIndex(type, false, external)).isEqualTo(index)
                    assertThat(card.listIndex(type, true, external)).isEqualTo(index + 1)
                }
            }
        }
    }

    @Test
    fun notificationSwitchFollowsAutoStartAndDisclosuresStayTogetherAtTheEnd() {
        for (type in AppType.entries) {
            val cards = editorCards(type)
            assertThat(cards[cards.indexOf(EditorConfigCard.AUTO_START) + 1]).isEqualTo(EditorConfigCard.NOTIFICATIONS)
            assertThat(cards.takeLast(4)).containsExactly(
                EditorConfigCard.BROWSER_ADVANCED, EditorConfigCard.SPECIAL,
                EditorConfigCard.APP_BUILD, EditorConfigCard.RUNTIME_PERMISSIONS
            ).inOrder()
        }
    }

    @Test
    fun restoringBuildSettingsPreservesPermissionAndLogEdits() {
        val saved = EditState(appType = AppType.WEB)
        val runtime = saved.apkExportConfig.copy(
            loggingEnabled = true,
            runtimePermissions = saved.apkExportConfig.runtimePermissions.copy(camera = true)
        )
        val draft = saved.copy(apkExportConfig = runtime.copy(customPackageName = "org.example.demo"))
        val changes = commonChanges(saved, draft)
        val build = changes.single { it.card == EditorConfigCard.APP_BUILD }
        assertThat(build.restore(draft, saved)).isEqualTo(saved.copy(apkExportConfig = runtime))
        val restored = changes.filter { it.card == EditorConfigCard.RUNTIME_PERMISSIONS }
            .fold(draft) { state, change -> change.restore(state, saved) }
        assertThat(restored).isEqualTo(saved.copy(apkExportConfig = saved.apkExportConfig.copy(customPackageName = "org.example.demo")))
    }

    @Test
    fun revertingOneBrowserGroupPreservesOtherGroupsAndUndo() {
        val history = EditorHistory(EditState(appType = AppType.FRONTEND))
        val saved = history.baseline
        val toolbar = saved.webViewConfig.withBrowserToolbarEnabled(true)
        val draft = saved.copy(
            name = "Draft",
            webViewConfig = toolbar.copy(hideToolbar = true, textZoomPercent = 125),
            apkExportConfig = saved.apkExportConfig.copy(iconBackgroundColor = "#123456")
        )
        history.update(draft, 0)
        val changes = commonChanges(saved, history.state.value)
        assertThat(changes.map { it.card }).containsExactly(
            EditorConfigCard.BASIC_INFO, EditorConfigCard.BASIC_INFO, EditorConfigCard.BROWSER_TOOLBAR,
            EditorConfigCard.FULLSCREEN, EditorConfigCard.BROWSER_ADVANCED
        )
        history.revertToSaved(changes.single { it.card == EditorConfigCard.BROWSER_ADVANCED }.restore)
        assertThat(history.state.value.webViewConfig).isEqualTo(toolbar.copy(hideToolbar = true))
        history.revertToSaved(changes.single { it.card == EditorConfigCard.BROWSER_TOOLBAR }.restore)
        assertThat(history.state.value.webViewConfig).isEqualTo(saved.webViewConfig.copy(hideToolbar = true))
        history.undo()
        assertThat(history.state.value.webViewConfig).isEqualTo(toolbar.copy(hideToolbar = true))
        history.undo()
        assertThat(history.state.value).isEqualTo(draft)
    }

    @Test
    fun restoreDoesNotMergeWithRecentTypingOrResetTheSavedBaseline() {
        val history = EditorHistory(EditState(name = "Saved"))
        val draft = history.baseline.copy(name = "Draft")
        history.update(draft, 0)
        history.revertToSaved(null)
        assertThat(history.controls.value.changed).isFalse()
        history.undo()
        assertThat(history.state.value).isEqualTo(draft)
        history.redo()
        assertThat(history.state.value.name).isEqualTo("Saved")
        history.reset(draft)
        assertThat(commonChanges(history.baseline, draft)).isEmpty()
    }
}
