package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.BrowserProvider
import com.webtoapp.core.engine.browserFallback
import com.webtoapp.core.engine.chooseBrowser
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ApkRuntimePermissions
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.forBrowserLaunch
import com.webtoapp.ui.shell.buildWebViewConfig
import com.webtoapp.util.GsonProvider
import org.junit.Test

class BrowserLaunchTest {
    private val launch = BrowserLaunchConfig(
        mode = "TWA", browserPackage = "com.browser.test", toolbarColor = "#ab1234",
        additionalOrigins = "https://Login.Example.com/\nhttps://login.example.com:443\nhttps://site.example:8443",
        immersive = true, fallback = "ERROR"
    )
    private val start = "https://site.example/home?query=test#fragment"

    @Test
    fun originsAreCanonicalAndCannotContainPathsOrCredentials() {
        assertThat(launch.origins(start)).containsExactly(
            "https://site.example", "https://login.example.com", "https://site.example:8443"
        ).inOrder()
        for (bad in listOf("http://other.example", "https://u:p@example.com", "https://a.test/x",
            "https://a.test?a", "https://a.test/#fragment", "https://a.test/../", "https://a.test\\b")) {
            assertThat(launch.copy(additionalOrigins = bad).valid(start)).isFalse()
        }
        for (bad in listOf("file:///index.html", "javascript:alert(1)", "https://@example.org", "https:////example.org")) {
            assertThat(launch.copy(mode = "CUSTOM_TABS").valid(bad)).isFalse()
        }
        assertThat(launch.copy(toolbarColor = "blue").valid(start)).isFalse()
        assertThat(launch.valid("http://example.com")).isFalse()
        assertThat(launch.copy(mode = "CUSTOM_TABS").valid("http://example.com")).isTrue()
    }

    @Test
    fun hostOnlyChoicesStayOnTheProjectAndBothBrowserModesSurviveExport() {
        val gson = GsonProvider.gson
        assertThat(gson.fromJson("{}", WebViewConfig::class.java).browserLaunch.external).isFalse()
        assertThat(gson.fromJson("{}", ShellConfig::class.java).webViewConfig.browserLaunch.external).isFalse()
        for (mode in listOf("TWA", "CUSTOM_TABS")) {
            val config = launch.copy(mode = mode)
            val original = WebApp(name = "test", url = start, adBlockEnabled = true, pluginsEnabled = true,
                apkExportConfig = ApkExportConfig(engineType = "GECKOVIEW", runtimePermissions = ApkRuntimePermissions(camera = true)),
                webViewConfig = WebViewConfig(browserLaunch = config, injectScripts = emptyList(), webViewLoginsEnabled = true))
            val exported = original.forBrowserLaunch()
            assertThat(exported.apkExportConfig?.engineType).isEqualTo("SYSTEM_WEBVIEW")
            assertThat(original.apkExportConfig?.runtimePermissions?.camera).isTrue()
            assertThat(exported.apkExportConfig?.runtimePermissions?.camera).isFalse()
            assertThat(exported.pluginsEnabled).isFalse()
            assertThat(exported.adBlockEnabled).isFalse()
            assertThat(original.webViewConfig.webViewLoginsEnabled).isTrue()
            val json = ApkConfigJsonFactory.toShellConfigJson(exported.toApkConfig("org.example.launch"))
            val shell = gson.fromJson(json, ShellConfig::class.java)
            assertThat(shell.targetUrl).isEqualTo(start)
            assertThat(shell.webViewConfig.browserLaunch).isEqualTo(config)
            assertThat(buildWebViewConfig(shell).browserLaunch).isEqualTo(config)
            assertThat(shell.webViewConfig.webViewLoginsEnabled).isFalse()
        }
    }

    @Test
    fun previewUsesTabsAndFailureHonoursTheChosenPolicy() {
        val regular = BrowserProvider("plain", false, false)
        val tabs = BrowserProvider("tabs", true, false)
        val trusted = BrowserProvider("trusted", true, true)
        val browsers = listOf(regular, tabs, trusted)
        assertThat(chooseBrowser(browsers, "")).isEqualTo(tabs)
        assertThat(chooseBrowser(browsers, "trusted")).isEqualTo(trusted)
        assertThat(chooseBrowser(browsers, "missing")).isNull()
        assertThat(browserFallback(launch, tabs, true)).isEqualTo("CUSTOM_TABS")
        assertThat(browserFallback(launch, tabs, false)).isEqualTo("ERROR")
        assertThat(browserFallback(launch.copy(fallback = "BROWSER"), tabs, false)).isEqualTo("BROWSER")
        assertThat(browserFallback(launch.copy(fallback = "CUSTOM_TABS"), regular, false)).isEqualTo("BROWSER")
        assertThat(browserFallback(launch.copy(mode = "CUSTOM_TABS"), tabs, false)).isEqualTo("CUSTOM_TABS")
    }

    @Test
    fun assetLinksRequireTheRightRelationPackageAndAllExpectedCertificates() {
        val first = requireNotNull(SiteAssociation.fingerprint("ab".repeat(32)))
        val second = requireNotNull(SiteAssociation.fingerprint("CD".repeat(32)))
        assertThat(first).isEqualTo(List(32) { "AB" }.joinToString(":"))
        assertThat(SiteAssociation.fingerprint("ff:aa")).isNull()
        val expected = SiteAssociation("org.example.web", listOf(first, second))
        val local = expected.copy(fingerprints = listOf(first))
        assertThat(local.withPlayCertificate(first)).isEqualTo(local)
        assertThat(local.withPlayCertificate("cd".repeat(32))).isEqualTo(expected)
        val document = expected.document()
        assertThat(expected.inspect(document)).isEqualTo(SiteAssociation.Status.MATCH)
        for (bad in listOf(document.replace("org.example.web", "org.other"), document.replace(second, first),
            document.replace("handle_all_urls", "get_login_creds"), document.replace("android_app", "web"))) {
            assertThat(expected.inspect(bad)).isEqualTo(SiteAssociation.Status.MISMATCH)
        }
        for (bad in listOf("{}", "null", "broken", "[", document + "[]", "[123]")) {
            assertThat(expected.inspect(bad)).isEqualTo(SiteAssociation.Status.INVALID)
        }
    }
}
