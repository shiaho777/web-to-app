package com.webtoapp.ui.webview

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.io.File

class WebViewStatePersistenceParityTest {

    private val activitySrc = readSanitized("com/webtoapp/ui/webview/WebViewActivity.kt")
    private val shellSrc = readSanitized("com/webtoapp/ui/shell/ShellActivity.kt")
    private val shellScreenSrc = readSanitized("com/webtoapp/ui/shell/ShellScreen.kt")

    @Test
    fun `multi-site preview preserves the refresh zone and both surfaces rebind after restoration`() {
        val multi = activitySrc.substringAfter("val mwApp = webApp")
            .substringBefore("com.webtoapp.ui.shell.MultiWebShellMode(")
        assertWithMessage("Preview must use the shared browser and site configuration")
            .that(multi).contains("mwApp.buildMultiWebPreview(context)")
        assertWithMessage("The preview shell must not fall back to TOP_EDGE")
            .that(multi).contains("swipeRefreshZone = swipeRefreshZone.name")
        val browser = readSanitized("com/webtoapp/ui/shell/ShellBrowserView.kt")
        for (source in listOf(activitySrc, browser)) {
            val update = source.substringAfter("update = { swipeLayout ->", "")
                .substringBefore("onRelease =")
            assertWithMessage("Reattached browsers must use the same live refresh settings")
                .that(update).contains("swipeLayout.bindRefresh(")
        }
    }

    @Test
    fun `host preview saves WebView state into the instance bundle`() {
        val onSave = activitySrc.substringAfter("override fun onSaveInstanceState")
            .substringBefore("private fun", "")
        assertWithMessage("WebViewActivity must capture bounded history from the current surface")
            .that(onSave).contains("browserSurface?.webView ?: webView")
        assertWithMessage("WebViewActivity must persist bounded WebView state")
            .that(onSave).contains("restoreGuard.captureState(currentView)")
        assertWithMessage("WebViewActivity must nest the state in the Activity bundle")
            .that(onSave).contains("ACTIVITY_STATE_KEY")
    }

    @Test
    fun `host preview restores the WebView bundle before the initial load`() {
        val restore = activitySrc.substringAfter("val savedState = host?.consumeWebViewState()", "")
            .substringBefore("addView(createdWebView)", "")
        assertWithMessage("WebViewActivity must restore the captured history")
            .that(restore).contains("restoreGuard.restoreHistory(this, it)")
        assertWithMessage("WebViewActivity must read the saved URL for oversized history")
            .that(restore).contains("restoreGuard::fallbackUrl")
        assertWithMessage("restored sessions must reload the entry or open its saved URL")
            .that(restore).contains("if (restored != null) reload() else loadUrl(restoredUrl)")
    }

    @Test
    fun `host preview persists and consumes the last-visited URL`() {
        assertWithMessage("WebViewActivity must persist the resume URL on pause/save")
            .that(activitySrc).contains("persistResumeUrl()")
        assertWithMessage("the initial load must prefer the persisted resume URL")
            .that(activitySrc).contains("consumeResumeUrl")
    }

    @Test
    fun `host preview does not recreate on bare relaunch intents`() {
        val onNewIntent = activitySrc.substringAfter("override fun onNewIntent")
            .substringBefore("override fun", "")
        assertWithMessage("onNewIntent must gate recreate() on the intent carrying a target")
            .that(onNewIntent).contains("shouldRecreateForNewIntent")
        assertWithMessage("bare intents must not destroy the live WebView session")
            .that(onNewIntent).doesNotContain("newAppId <= 0 || newAppId != trackedAppId")
        assertWithMessage("bare intents must leave the current launch target intact")
            .that(onNewIntent.substringBefore("setIntent(intent)")).contains("!intent.hasExtra(EXTRA_PREVIEW_APP_JSON)) return")
        val reuse = onNewIntent.indexOf("updatePreview(saved)")
        val sameDocument = onNewIntent.indexOf("previousKey == sessionKeyForDocument(intent)")
        val restart = onNewIntent.indexOf("restartPreview()")
        assertWithMessage("saved projects must check for edits before reusing their document")
            .that(reuse).isAtLeast(0)
        assertThat(sameDocument).isGreaterThan(reuse)
        assertThat(restart).isGreaterThan(sameDocument)
        assertThat(onNewIntent.substring(sameDocument, restart)).contains("return@resolveLaunch")
        assertThat(activitySrc.substringAfter("private fun restartPreview()").substringBefore("private fun"))
            .contains("recreate()")
    }

    @Test
    fun `shell saves bounded state from the current surface`() {
        val onSave = shellSrc.substringAfter("override fun onSaveInstanceState")
            .substringBefore("override fun", "")
        assertWithMessage("ShellActivity must resolve the current surface before the Activity view")
            .that(onSave).contains("browserSurface?.webView ?: webView")
        assertWithMessage("ShellActivity must capture bounded state for the active surface")
            .that(onSave).contains("captureWebViewState(currentView)")
        assertWithMessage("ShellActivity must nest the state in the Activity bundle")
            .that(onSave).contains("ACTIVITY_STATE_KEY")
    }

    @Test
    fun `memory-teardown stash keeps the multi-web site guard`() {
        val stash = shellSrc.substringAfter("internal fun stashWebViewState")
            .substringBefore("internal fun", "")
        val capture = shellSrc.substringAfter("private fun captureWebViewState")
            .substringBefore("internal fun", "")
        assertWithMessage("stashWebViewState must capture the retiring view")
            .that(stash).contains("captureWebViewState(view)")
        assertWithMessage("captured state must record the retiring surface's site id")
            .that(capture).contains("state.putString(KEY_SAVED_SURFACE_SITE_ID, (view as? com.webtoapp.core.webview.WtaWebView)?.siteId)")
        assertWithMessage("the restore path must still consume the saved site id")
            .that(shellSrc).contains("getString(KEY_SAVED_SURFACE_SITE_ID)")

        val trim = shellScreenSrc.substringAfter("onTrimMemory")
            .substringBefore("registerComponentCallbacks", "")
        assertWithMessage("the trim-stash call must supply the retiring WebView")
            .that(trim).contains("stashWebViewState(wv)")
    }

    private fun readSanitized(relativePath: String): String {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists)
            ?: error("Cannot locate java directory")
        val file = File(javaRoot, relativePath)
        assertWithMessage("Parity harness cannot find source file: $relativePath")
            .that(file.isFile).isTrue()
        var s = file.readText()
        s = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL).replace(s, "\"\"")
        s = Regex("\"(?:\\\\.|[^\"\\\\])*\"").replace(s, "\"\"")
        s = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(s, " ")
        s = s.lines().joinToString("\n") { it.substringBefore("//") }
        return s
    }
}
