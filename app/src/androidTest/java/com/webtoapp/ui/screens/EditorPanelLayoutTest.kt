package com.webtoapp.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.webtoapp.core.appearance.DeviceDisguiseConfig
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.privacy.IsolationConfig
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.ApkArchitecture
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ApkRuntimePermissions
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.PermissionFeatureDefaults
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.MainActivity
import com.webtoapp.ui.design.LocalProjectControls
import com.webtoapp.ui.design.LocalWtaSettingReveal
import com.webtoapp.ui.design.WtaSettingReveal
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.WebToAppTheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorPanelLayoutTest {
    private enum class Editor { BUILD, RUNTIME, BROWSER, SPECIAL, ANNOUNCEMENT }
    private data class Panel(val editor: Editor, val path: List<String>)

    private fun panels() = buildList {
        fun group(editor: Editor, title: String, vararg tabs: String) {
            val parent = when (editor) {
                Editor.BUILD -> listOf(Strings.editorAppBuild)
                Editor.RUNTIME -> listOf(Strings.editorRuntimePermissions)
                Editor.BROWSER -> listOf(Strings.advancedSettings)
                Editor.SPECIAL -> listOf(Strings.specialSettingsTitle)
                else -> emptyList()
            }
            tabs.forEach { add(Panel(editor, parent + title + it)) }
        }
        group(Editor.RUNTIME, Strings.networkTrustTitle, Strings.editorTrustRoots, Strings.editorTrustClient, "HTTP")
        group(Editor.BUILD, Strings.apkIdentityBuildSection, Strings.editorPackage, Strings.editorCompatibility, Strings.editorDeepLinks)
        group(Editor.BUILD, Strings.signingSectionTitle, Strings.editorKeys, Strings.editorSignMethods)
        group(Editor.BROWSER, Strings.sectionWebEngine, Strings.menuBrowserKernel, pageLayoutTitle())
        group(Editor.BROWSER, Strings.sectionNavigation, Strings.editorRefreshControls, Strings.editorPopupControls, Strings.editorActionControls)
        group(Editor.BROWSER, Strings.download, Strings.editorDownloadFiles, Strings.editorDownloadWeb)
        group(Editor.BROWSER, Strings.sectionOfflineCache, Strings.editorSessions, Strings.editorOffline, Strings.editorOfflinePage)
        group(Editor.BROWSER, Strings.sectionNetworkAccess, Strings.editorProxy, "Hosts", Strings.editorTransport)
        group(Editor.SPECIAL, Strings.specialBrowsingSectionTitle, Strings.editorLook, Strings.editorAccounts, Strings.editorBrowserData)
        group(Editor.SPECIAL, Strings.specialMediaSectionTitle, Strings.editorMediaPlayback, Strings.editorMediaVideo, Strings.editorMediaGesture)
        group(Editor.SPECIAL, Strings.specialSystemBridgeSectionTitle, Strings.editorBridgeDevice, Strings.editorBridgeWeb, Strings.editorBridgeAccess)
        group(Editor.SPECIAL, Strings.specialLinksSectionTitle, Strings.editorLinkActions, Strings.editorShareActions)
        group(Editor.SPECIAL, Strings.specialSiteCompatSectionTitle, Strings.editorSiteLoading, Strings.editorWebAccess, Strings.editorBackupSites)
        group(Editor.ANNOUNCEMENT, Strings.popupAnnouncement, Strings.announcementWriting, Strings.announcementDesign,
            Strings.announcementButtons, Strings.announcementTiming)
    }

    @Composable
    private fun Content(panel: Panel, rtl: Boolean) {
        val scale = if (rtl) 1.3f else 1f
        val web = remember { WebViewConfig(downloadEnabled = true) }
        CompositionLocalProvider(
            LocalWtaSettingReveal provides remember(panel) { WtaSettingReveal(panel.path) },
            LocalProjectControls provides true,
            LocalShowDescriptions provides true,
            LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            LocalDensity provides Density(LocalDensity.current.density, scale)
        ) {
            Column(Modifier.requiredWidth(if (rtl) 320.dp else 360.dp)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                when (panel.editor) {
                    Editor.BUILD -> AppBuildSettings(ApkExportConfig(), {}, AppType.WEB)
                    Editor.RUNTIME -> RuntimePermissionSettings(
                        false, ApkExportConfig(), {}, { _, _ -> }, {}, web, {}, null, false, AppType.WEB, PermissionFeatureDefaults()
                    )
                    Editor.BROWSER -> BrowserAdvancedConfigCard(null, ApkArchitecture.UNIVERSAL, {}, {}, true,
                        DeviceDisguiseConfig(), IsolationConfig(), { _, _ -> }, web, {})
                    Editor.SPECIAL -> SpecialSettingsCard(null, web, {}, ApkRuntimePermissions(), {})
                    Editor.ANNOUNCEMENT -> AnnouncementCard(true, Announcement(), {}, {})
                }
            }
        }
    }

    private fun SemanticsNode.tree(): Sequence<SemanticsNode> = sequence {
        yield(this@tree)
        children.forEach { yieldAll(it.tree()) }
    }

    private fun SemanticsNode.label() = config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

    private fun inspect(root: SemanticsNode, panel: Panel): List<String> {
        val nodes = root.tree().toList()
        val selected = nodes.any { node ->
            node.config.getOrNull(SemanticsProperties.Selected) == true &&
                node.tree().any { it.label() == panel.path.last() }
        }
        if (!selected) return listOf("Missing selection")
        val labels = nodes.mapNotNull { node ->
            val label = node.label()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val rect = Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
            label.take(32) to rect
        }
        return buildList {
            for ((index, first) in labels.withIndex()) {
                for (second in labels.drop(index + 1)) {
                    val intersection = first.second.intersect(second.second)
                    if (intersection.width > 2f && intersection.height > 2f) add("$first overlaps $second")
                }
            }
        }
    }

    @Test
    fun editorTabsKeepDistinctTextBounds() {
        val previous = Strings.currentLanguage.value
        val failures = mutableListOf<String>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var view: ComposeView
                val current = mutableStateOf<Panel?>(null)
                val rtl = mutableStateOf(false)
                scenario.onActivity { activity ->
                    view = ComposeView(activity)
                    activity.setContentView(view)
                    view.setContent {
                        WebToAppTheme { _ ->
                            current.value?.let { panel ->
                                key(panel, rtl.value) { Content(panel, rtl.value) }
                            }
                        }
                    }
                }
                for (language in listOf(AppLanguage.CHINESE, AppLanguage.ARABIC)) {
                    scenario.onActivity {
                        Strings.setLanguage(language)
                        rtl.value = language == AppLanguage.ARABIC
                        current.value = null
                    }
                    for (panel in panels()) {
                        scenario.onActivity { current.value = panel }
                        val deadline = SystemClock.uptimeMillis() + 3500
                        var errors: List<String>
                        do {
                            SystemClock.sleep(350)
                            errors = emptyList()
                            scenario.onActivity {
                                val owner = (view.getChildAt(0) as ViewRootForTest).semanticsOwner
                                errors = inspect(owner.unmergedRootSemanticsNode, panel)
                            }
                        } while (errors.isNotEmpty() && SystemClock.uptimeMillis() < deadline)
                        errors.forEach { failures.add("$language ${panel.path} $it") }
                    }
                }
            }
        } finally {
            Strings.setLanguage(previous)
        }
        check(failures.isEmpty()) { failures.joinToString("\n") }
    }
}
