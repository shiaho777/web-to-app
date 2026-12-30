package com.webtoapp.core.apkbuilder

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.errorpage.ErrorPageConfig
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.ShellUserScript
import com.webtoapp.core.shell.WebViewShellConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HostMappingEntry
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.SwipeRefreshZone
import com.webtoapp.data.model.UserScript
import com.webtoapp.data.model.VirtualControllerConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.shell.buildWebViewConfig
import com.webtoapp.ui.shell.resolveSiteWebViewConfig
import com.webtoapp.util.GsonProvider
import java.lang.reflect.Modifier
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WebViewRuntimeParityTest {
    private val site = MultiWebSite(id = "dashboard", name = "Dashboard", url = "https://example.test")
    private val project = WebApp(
        name = "Dashboard",
        url = site.url,
        appType = AppType.MULTI_WEB,
        multiWebConfig = MultiWebConfig(sites = listOf(site))
    )

    private fun exported(app: WebApp): ShellConfig {
        val json = ApkConfigJsonFactory.toShellConfigJson(app.toApkConfig("org.example.dashboard"))
        return GsonProvider.gson.fromJson(json, ShellConfig::class.java)
    }

    @Test
    fun loginSettingsDefaultOffAndFollowTheContainingAppEvenForIndependentSites() {
        assertThat(WebViewConfig().systemAutofillEnabled).isFalse()
        assertThat(WebViewConfig().webViewLoginsEnabled).isFalse()
        assertThat(WebViewConfig().geckoLoginsEnabled).isFalse()
        val legacy = GsonProvider.gson.fromJson("""{"webViewConfig":{}}""", ShellConfig::class.java)
        assertThat(buildWebViewConfig(legacy).systemAutofillEnabled).isFalse()
        assertThat(buildWebViewConfig(legacy).webViewLoginsEnabled).isFalse()
        assertThat(buildWebViewConfig(legacy).geckoLoginsEnabled).isFalse()
        for (enabled in listOf(true, false)) for (inApp in listOf(true, false)) {
            val settings = WebViewConfig(
                systemAutofillEnabled = enabled, webViewLoginsEnabled = inApp, geckoLoginsEnabled = !enabled
            )
            val multi = project.copy(
                webViewConfig = settings,
                multiWebConfig = project.multiWebConfig!!.copy(sitesUseOwnConfig = true, independentSessions = true)
            )
            val single = multi.copy(appType = AppType.WEB, multiWebConfig = null)
            assertThat(single.withPreviewBrowserSettings().webViewConfig.systemAutofillEnabled).isEqualTo(enabled)
            assertThat(single.withPreviewBrowserSettings().webViewConfig.webViewLoginsEnabled).isEqualTo(inApp)
            assertThat(single.withPreviewBrowserSettings().webViewConfig.geckoLoginsEnabled).isEqualTo(!enabled)
            val child = WebViewShellConfig(
                systemAutofillEnabled = !enabled, webViewLoginsEnabled = !inApp,
                geckoLoginsEnabled = enabled, pageZoomPercent = 125
            )
            for (shell in listOf(exported(single), exported(multi), multi.buildMultiWebPreview(null))) {
                assertThat(buildWebViewConfig(shell).systemAutofillEnabled).isEqualTo(enabled)
                assertThat(buildWebViewConfig(shell).webViewLoginsEnabled).isEqualTo(inApp)
                assertThat(buildWebViewConfig(shell).geckoLoginsEnabled).isEqualTo(!enabled)
                assertThat(shell.toRestoredWebApp().webViewConfig.systemAutofillEnabled).isEqualTo(enabled)
                assertThat(shell.toRestoredWebApp().webViewConfig.webViewLoginsEnabled).isEqualTo(inApp)
                assertThat(shell.toRestoredWebApp().webViewConfig.geckoLoginsEnabled).isEqualTo(!enabled)
                val resolved = resolveSiteWebViewConfig(shell.webViewConfig, child, true, false)
                assertThat(resolved.systemAutofillEnabled).isEqualTo(enabled)
                assertThat(resolved.webViewLoginsEnabled).isEqualTo(inApp)
                assertThat(resolved.geckoLoginsEnabled).isEqualTo(!enabled)
                assertThat(resolved.pageZoomPercent).isEqualTo(125)
            }
        }
    }

    @Test
    fun dashboardUsesTheSameZoomInAllFourPaths() {
        for (zoom in listOf(70, 100, 150, 200)) {
            val settings = WebViewConfig(
                pageZoomPercent = zoom,
                initialScale = 82,
                textZoomPercent = 115,
                desktopMode = true,
                javaScriptEnabled = false,
                swipeRefreshZone = SwipeRefreshZone.ANYWHERE
            )
            val multi = project.copy(webViewConfig = settings)
            val single = multi.copy(appType = AppType.WEB, multiWebConfig = null)
            val preview = multi.buildMultiWebPreview(null)
            assertThat(preview.multiWebConfig).isEqualTo(exported(multi).multiWebConfig)
            for (config in listOf(preview, exported(multi), exported(single))) {
                val runtime = buildWebViewConfig(config)
                assertThat(runtime).isEqualTo(single.withPreviewBrowserSettings().webViewConfig)
                assertThat(runtime.enableScrollMemory).isFalse()
                assertThat(runtime.pageZoomPercent).isEqualTo(if (zoom == 100) 82 else zoom)
                assertThat(runtime.initialScale).isEqualTo(0)
            }
        }
    }

    @Test
    fun everyRuntimeFieldSurvivesBothMappings() {
        val input = WebViewConfig()
        val packaging = setOf(
            "enableAppReturn", "customAppReturnSchemes", "staticAssetPackIncludeImages",
            "staticAssetPackIncludeCdn", "staticAssetPackMaxTotalSizeMb"
        )
        val assets = setOf("statusBarBackgroundImage", "statusBarBackgroundImageDark", "minimizedIconPath")
        fun changeSettings(target: Any) {
            for (field in target.javaClass.declaredFields) {
                if (Modifier.isStatic(field.modifiers) || field.isSynthetic || field.name in packaging || field.name in assets) continue
                if (target is ErrorPageConfig && field.name == "language") continue
                field.isAccessible = true
                val original = field.get(target)
                val type = field.type
                val value = when {
                    type == Boolean::class.java || type == Boolean::class.javaObjectType -> original != true
                    type == Int::class.java || type == Int::class.javaObjectType -> (original as? Int ?: 0) + 7
                    type == Float::class.java -> 0.67f
                    field.name == "customMediaPath" -> "https://example.test/error.png"
                    type == String::class.java -> "custom-${field.name}"
                    type.isEnum -> requireNotNull(type.enumConstants).first { it != original }
                    type == VirtualControllerConfig::class.java ->
                        VirtualControllerConfig(enabled = true, selected = 5, opacity = 67, haptics = false).duplicate("Dashboard")
                    type == List::class.java -> when (field.name) {
                        "injectScripts" -> listOf(UserScript("probe", "void 0"))
                        "hostsMappings" -> listOf(HostMappingEntry("example.test", "127.0.0.1"))
                        else -> listOf("example.test")
                    }
                    else -> {
                        requireNotNull(original) { "Provide a value for ${field.name}" }
                        changeSettings(original)
                        continue
                    }
                }
                field.set(target, value)
            }
        }
        changeSettings(input)
        val settings = input.copy(clearBrowsingDataOnLaunch = false)
        val app = project.copy(webViewConfig = settings)
        val preview = app.buildMultiWebPreview(null)
        val shell = exported(app)
        assertThat(preview.webViewConfig).isEqualTo(shell.webViewConfig)
        val single = app.copy(appType = AppType.WEB, multiWebConfig = null)
        for ((source, config) in listOf(app to preview, single to exported(single))) {
            val expected = source.withPreviewBrowserSettings().webViewConfig
            val runtime = buildWebViewConfig(config)
            assertThat(runtime.resumeLastPageOnLaunch).isEqualTo(source.appType == AppType.WEB)
            for (field in WebViewConfig::class.java.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }) {
                field.isAccessible = true
                assertWithMessage("${source.appType} ${field.name}").that(field.get(runtime)).isEqualTo(field.get(expected))
            }
        }
    }

    @Test
    fun previewKeepsLocalAssetsAndDisablesCacheOnClear() {
        val settings = WebViewConfig(
            clearBrowsingDataOnLaunch = true,
            cacheEnabled = true,
            pwaOfflineEnabled = true,
            statusBarBackgroundImage = "/local/light.png",
            statusBarBackgroundImageDark = "/local/dark.png",
            floatingWindowConfig = WebViewConfig().floatingWindowConfig.copy(minimizedIconPath = "/local/icon.png")
        )
        val app = project.copy(webViewConfig = settings)
        val runtime = buildWebViewConfig(app.buildMultiWebPreview(null))
        assertThat(runtime.statusBarBackgroundImage).isEqualTo(settings.statusBarBackgroundImage)
        assertThat(runtime.statusBarBackgroundImageDark).isEqualTo(settings.statusBarBackgroundImageDark)
        assertThat(runtime.floatingWindowConfig.minimizedIconPath).isEqualTo("/local/icon.png")
        for (config in listOf(runtime, buildWebViewConfig(exported(app)))) {
            assertThat(config.cacheEnabled).isFalse()
            assertThat(config.pwaOfflineEnabled).isFalse()
        }
    }

    @Test
    fun ownSiteSettingsWinOnlyWhenSelectedAndScriptsMergeOnce() {
        val shared = ShellUserScript(name = "shared", code = "1")
        val parent = WebViewShellConfig(pageZoomPercent = 150, injectScripts = listOf(shared, ShellUserScript(name = "parent")))
        val own = WebViewShellConfig(
            pageZoomPercent = 70,
            swipeRefreshEnabled = false,
            injectScripts = listOf(shared.copy(code = "2"))
        )
        val inherited = resolveSiteWebViewConfig(parent, own, false, false)
        val selected = resolveSiteWebViewConfig(parent, own, true, false)
        assertThat(inherited.pageZoomPercent).isEqualTo(150)
        assertThat(inherited.swipeRefreshEnabled).isTrue()
        assertThat(selected.pageZoomPercent).isEqualTo(70)
        assertThat(selected.swipeRefreshEnabled).isFalse()
        assertThat(selected.injectScripts.map { it.name }).containsExactly("shared", "parent").inOrder()
        assertThat(selected.injectScripts.first().code).isEqualTo("2")
        assertThat(resolveSiteWebViewConfig(parent, null, true, false)).isEqualTo(parent)
        assertThat(resolveSiteWebViewConfig(parent, null, false, true).swipeRefreshEnabled).isFalse()
    }

    @Test
    fun fileAccessDoesNotImplyUniversalOrContentAccess() {
        val web = project.copy(webViewConfig = WebViewConfig(allowFileAccess = true, allowContentAccess = false))
        assertThat(buildWebViewConfig(exported(web)).allowContentAccess).isFalse()
        for (type in listOf(AppType.HTML, AppType.FRONTEND)) {
            val local = web.copy(appType = type, multiWebConfig = null)
            val config = buildWebViewConfig(exported(local))
            assertThat(config.allowFileAccess).isTrue()
            assertThat(config.allowContentAccess).isTrue()
            assertThat(config.allowFileAccessFromFileURLs).isFalse()
            assertThat(config.allowUniversalAccessFromFileURLs).isFalse()
        }
    }
}
