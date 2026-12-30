package com.webtoapp.core.desktopbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.activation.ActivationCode
import com.webtoapp.core.kernel.KernelFlavor
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.DownloadLocationMode
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.JsOpenWindowsPolicy
import com.webtoapp.data.model.NewWindowBehavior
import com.webtoapp.data.model.RemoteActivationConfig
import com.webtoapp.data.model.ScriptRunTime
import com.webtoapp.data.model.UserScript
import com.webtoapp.data.model.UserAgentMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test

class DesktopProjectTest {
    private val app = WebApp(name = "Orbit Notes", url = "https://example.org/path?a=1#section")

    @Test
    fun geckoKeepsPageToolsWithPacAndPrivateDownloads() {
        val source = app.copy(
            pluginsEnabled = true,
            pluginIds = listOf("builtin-page-menu", "builtin-media-downloader"),
            webViewConfig = WebViewConfig(proxyMode = "PAC", pacUrl = "https://example.org/routing.pac",
                downloadLocationMode = DownloadLocationMode.APP_PRIVATE, downloadEnabled = true),
            apkExportConfig = ApkExportConfig(engineType = "GECKOVIEW")
        )
        val project = DesktopProject(source)
        assertThat(project.problem()).isNull()
        assertThat(project.gecko).isTrue()
        assertThat(project.pac.toString()).isEqualTo("https://example.org/routing.pac")
        assertThat(project.privateDownloads).isTrue()
        assertThat(project.downloads).isTrue()
    }

    @Test
    fun websiteUsesSavedIdentityAndExplicitBrowserSettings() {
        val project = DesktopProject(app.copy(
            apkExportConfig = ApkExportConfig(customPackageName = "org.sample.orbit_notes",
                customVersionName = "2.4", customVersionCode = 241),
            webViewConfig = WebViewConfig(userAgentMode = UserAgentMode.CUSTOM, customUserAgent = "Orbit/2",
                kernelFlavor = KernelFlavor.BLINK_CHROME, pageZoomPercent = 125, pageZoomBasisPoints = 12525)
        ))
        assertThat(project.problem()).isNull()
        assertThat(project.url.toString()).isEqualTo(app.url)
        assertThat(project.entry).isNull()
        assertThat(project.identifier).isEqualTo("org.sample.orbit-notes")
        assertThat(project.version).isEqualTo("2.4.0")
        assertThat(project.code).isEqualTo(241)
        assertThat(project.zoom).isEqualTo(12525)
        assertThat(project.userAgent).isEqualTo("Orbit/2")
    }

    @Test
    fun builtFrontendAndHtmlUseTheSelectedRelativeFile() {
        for (type in listOf(AppType.FRONTEND, AppType.HTML)) {
            val project = DesktopProject(app.copy(appType = type,
                htmlConfig = HtmlConfig(projectId = "notes", entryFile = "pages/home.html")))
            assertThat(project.problem()).isNull()
            assertThat(project.entry).isEqualTo("pages/home.html")
            assertThat(project.url).isNull()
            assertThat(project.userAgent).isNull()
        }
    }

    @Test
    fun invalidOrProtectedProjectsCannotBecomeUnprotectedDesktopApps() {
        listOf(
            app.copy(url = "file:///private"),
            app.copy(url = "https://user:secret@example.org/"),
            app.copy(name = "COM1.html"),
            app.copy(appType = AppType.HTML, htmlConfig = HtmlConfig(entryFile = "../index.html")),
            app.copy(appType = AppType.NODEJS_APP),
            app.copy(activationEnabled = true),
            app.copy(apkExportConfig = ApkExportConfig(encryptionConfig = ApkEncryptionConfig(enabled = true))),
            app.copy(apkExportConfig = ApkExportConfig(customVersionName = "invalid"))
        ).forEach { assertThat(DesktopProject(it).problem()).isNotNull() }
    }

    @Test
    fun mappedScriptsFollowProjectTimingAndExcludeInactiveEntries() {
        val scripts = ScriptRunTime.entries.map { UserScript(code = it.name, runAt = it) }
        val project = DesktopProject(app.copy(webViewConfig = WebViewConfig(
            injectScripts = scripts + UserScript(code = "private", enabled = false) + UserScript(code = " "),
            autoRefreshEnabled = true, autoRefreshIntervalSec = 1, downloadEnabled = false,
            newWindowBehavior = NewWindowBehavior.BLOCK
        )))
        assertThat(project.scripts).containsExactlyElementsIn(scripts).inOrder()
        assertThat(project.refreshSeconds).isEqualTo(5)
        assertThat(project.showCountdown).isTrue()
        assertThat(project.downloads).isFalse()
        assertThat(project.blockPopups).isTrue()
    }

    @Test
    fun localJavaScriptRestrictionsDisableDependentSettings() {
        val local = DesktopProject(app.copy(appType = AppType.HTML,
            htmlConfig = HtmlConfig(enableJavaScript = false, backgroundColor = "#FF0022AA"),
            webViewConfig = WebViewConfig(autoRefreshEnabled = true, injectScripts = listOf(UserScript(code = "a")))))
        assertThat(local.javaScript).isFalse()
        assertThat(local.showCountdown).isFalse()
        assertThat(local.refreshSeconds).isNull()
        assertThat(local.scripts).isEmpty()
        assertThat(local.background).containsExactly(0, 34, 170).inOrder()
        assertThat(DesktopProject(app).background).isNull()
    }

    @Test
    fun popupRestrictionsAreNotSilentlyOpened() {
        assertThat(DesktopProject(app).blockPopups).isFalse()
        val prompt = DesktopProject(app.copy(webViewConfig = WebViewConfig(jsOpenWindowsPolicy = JsOpenWindowsPolicy.PROMPT)))
        assertThat(prompt.blockPopups).isFalse()
        assertThat(prompt.web.jsOpenWindowsPolicy).isEqualTo(JsOpenWindowsPolicy.PROMPT)
        for (config in listOf(WebViewConfig(newWindowBehavior = NewWindowBehavior.BLOCK),
            WebViewConfig(jsOpenWindowsPolicy = JsOpenWindowsPolicy.BLOCK),
            WebViewConfig(javaScriptCanOpenWindows = false))) {
            assertThat(DesktopProject(app.copy(webViewConfig = config)).blockPopups).isTrue()
        }
    }

    @Test
    fun privateSessionsOverrideCookieAndReadingPersistence() {
        for (fresh in listOf(false, true)) {
            for (cookies in listOf(false, true)) {
                val config = WebViewConfig(clearBrowsingDataOnLaunch = fresh,
                    enableCookiePersistence = cookies, resumeLastPageOnLaunch = true)
                val project = DesktopProject(app.copy(webViewConfig = config))
                assertThat(project.persistCookies).isEqualTo(cookies && !fresh)
                assertThat(project.resumeLastPage).isEqualTo(cookies && !fresh)
                assertThat(project.freshSession).isEqualTo(fresh)
            }
        }
    }

    @Test
    fun readingPositionNeedsScriptedWebContentAndExplicitConsent() {
        val enabled = WebViewConfig(resumeLastPageOnLaunch = true)
        assertThat(DesktopProject(app).resumeLastPage).isFalse()
        assertThat(DesktopProject(app.copy(webViewConfig = enabled.copy(javaScriptEnabled = false))).resumeLastPage).isFalse()
        for (type in listOf(AppType.HTML, AppType.FRONTEND)) {
            assertThat(DesktopProject(app.copy(webViewConfig = enabled, appType = type)).resumeLastPage).isFalse()
        }
    }

    @Test
    fun pageNavigationOptionsStayIndependent() {
        for (back in listOf(true, false)) {
            for (bounce in listOf(true, false)) {
                val config = WebViewConfig(showFloatingBackButton = back, overscrollEffectEnabled = bounce)
                val project = DesktopProject(app.copy(webViewConfig = config))
                assertThat(project.floatingBack).isEqualTo(back)
                assertThat(project.overscroll).isEqualTo(bounce)
            }
        }
    }

    @Test
    fun pageControlsNeedJavascriptForRemoteAndBundledPages() {
        val config = WebViewConfig(showFloatingBackButton = true, overscrollEffectEnabled = false)
        val remote = app.copy(webViewConfig = config.copy(javaScriptEnabled = false))
        val local = app.copy(appType = AppType.HTML, webViewConfig = config,
            htmlConfig = HtmlConfig(enableJavaScript = false))
        for (project in listOf(DesktopProject(remote), DesktopProject(local))) {
            assertThat(project.floatingBack).isFalse()
            assertThat(project.overscroll).isTrue()
        }
    }

    @Test
    fun popupDownloadAndSessionPoliciesAreIndependent() {
        for (enabled in listOf(true, false)) {
            val project = DesktopProject(app.copy(webViewConfig = WebViewConfig(
                downloadEnabled = enabled, clearBrowsingDataOnLaunch = !enabled,
                popupBlockerEnabled = enabled, autoRefreshEnabled = true,
                autoRefreshIntervalSec = 5, autoRefreshShowCountdown = false
            )))
            assertThat(project.downloads).isEqualTo(enabled)
            assertThat(project.blockPopups).isFalse()
            assertThat(project.web.popupBlockerEnabled).isEqualTo(enabled)
            assertThat(project.freshSession).isEqualTo(!enabled)
            assertThat(project.refreshSeconds).isEqualTo(5)
            assertThat(project.showCountdown).isFalse()
        }
    }

    @Test
    fun desktopEngineAndUserAgentAreIndependent() {
        val project = DesktopProject(app.copy(
            apkExportConfig = ApkExportConfig(engineType = "GECKOVIEW"),
            webViewConfig = WebViewConfig(userAgentMode = UserAgentMode.CUSTOM, customUserAgent = "Private/3")
        ))
        assertThat(project.gecko).isTrue()
        assertThat(project.userAgent).isEqualTo("Private/3")
        assertThat(DesktopProject(app.copy(webViewConfig = WebViewConfig(
            userAgentMode = UserAgentMode.CUSTOM, customUserAgent = "Firefox/150"
        ))).gecko).isFalse()
    }

    @Test
    fun httpNavigationUsesTheProjectPolicy() {
        val source = app.copy(url = "http://example.org")
        fun project(mode: CleartextMode, hosts: String = "") = DesktopProject(source.copy(
            apkExportConfig = ApkExportConfig(networkTrustConfig = NetworkTrustConfig(cleartextMode = mode, cleartextHosts = hosts))
        ))
        assertThat(project(CleartextMode.AUTO).problem()).isNull()
        assertThat(project(CleartextMode.AUTO).cleartext.hosts).containsExactly("example.org")
        assertThat(project(CleartextMode.BLOCK).cleartext.hosts).isEmpty()
        assertThat(project(CleartextMode.BLOCK).cleartext.allowAll).isFalse()
        assertThat(project(CleartextMode.CUSTOM, "EXAMPLE.ORG").cleartext.hosts).containsExactly("example.org")
        assertThat(project(CleartextMode.ALLOW_ALL).cleartext.allowAll).isTrue()
        assertThat(project(CleartextMode.BLOCK).problem()).isNotNull()
        assertThat(project(CleartextMode.CUSTOM, "notexample.org").problem()).isNotNull()
        assertThat(project(CleartextMode.CUSTOM, "EXAMPLE.ORG").problem()).isNull()
        assertThat(project(CleartextMode.CUSTOM, "bad host!").problem()).isNotNull()
    }

    @Test
    fun proxyDoesNotExposeCredentialsOrDropRestrictions() {
        val proxy = WebViewConfig(proxyMode = "STATIC", proxyType = "SOCKS5", proxyHost = "::1", proxyPort = 1080)
        fun project(web: WebViewConfig) = DesktopProject(app.copy(webViewConfig = web))
        assertThat(project(proxy).proxy).isEqualTo("socks5://[::1]:1080")
        for (config in listOf(
            proxy.copy(proxyPort = 0), proxy.copy(proxyHost = "host@other"),
            proxy.copy(proxyUsername = "user"), proxy.copy(proxyPassword = "private"),
            proxy.copy(proxyMode = "PAC")
        )) {
            assertThat(project(config).proxy).isNull()
            assertThat(project(config).problem()).isNotNull()
        }
    }

    @Test
    fun proxyCredentialsRequireEncryptionAndStayOutOfTheEndpoint() {
        val web = WebViewConfig(proxyMode = "STATIC", proxyType = "SOCKS5", proxyHost = "proxy.example.org",
            proxyPort = 1080, proxyUsername = "demo", proxyPassword = "example",
            proxyBypassRules = listOf("*.INTERNAL", "localhost;127.0.0.1"))
        assertThat(DesktopProject(app.copy(webViewConfig = web)).problem()).isNotNull()
        val protected = app.copy(apkExportConfig = ApkExportConfig(encryptionConfig = ApkEncryptionConfig(
            enabled = true, customPassword = "desktop-demo"
        )))
        val project = DesktopProject(protected.copy(webViewConfig = web))
        assertThat(project.problem()).isNull()
        assertThat(project.proxy).isEqualTo("socks5://proxy.example.org:1080")
        assertThat(project.bypass).containsExactly("*.internal", "localhost", "127.0.0.1")
        assertThat(DesktopProject(protected.copy(webViewConfig = web.copy(proxyUsername = "a".repeat(256)))).problem()).isNotNull()
    }

    @Test
    fun pacRequiresATrustedUrlAndDoesNotInheritStaticCredentials() {
        fun project(url: String) = DesktopProject(app.copy(webViewConfig = WebViewConfig(
            proxyMode = "PAC", pacUrl = url, proxyUsername = "unused", proxyPassword = "unused"
        )))
        assertThat(project("http://127.0.0.1/pac").problem()).isNull()
        assertThat(project("https://example.org/route.pac").problem()).isNull()
        assertThat(project("http://example.org/route.pac").problem()).isNotNull()
        assertThat(project("https://user:secret@example.org/pac").problem()).isNotNull()
        assertThat(project("file:///tmp/test").problem()).isNotNull()
    }

    @Test
    fun remoteActivationRequiresHttpsAndDoesNotRequireEmbeddedCodes() {
        val verification = RemoteActivationConfig(enabled = true, verifyUrl = "https://example.org/verify",
            publicKeyBase64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE0jqqpMuSNoX7oVelWmObmBJX4Sw6aC/Z3NZ90gjgGY/rRyjCqjjko7XeaQlrtDqtNXwKRAClh0MEJAWFQzloyA==")
        fun project(config: RemoteActivationConfig) = DesktopProject(app.copy(
            apkExportConfig = ApkExportConfig(encryptionConfig = ApkEncryptionConfig(enabled = true, customPassword = "desktop-demo")),
            activationEnabled = true, activationRemoteConfig = config))
        assertThat(project(verification).problem()).isNull()
        assertThat(project(verification.copy(publicKeyBase64 = "invalid")).problem()).isNotNull()
        assertThat(project(verification.copy(verifyUrl = "http://example.org/verify")).problem()).isNotNull()
        assertThat(project(verification.copy(deliverUrl = true, encryptUrl = true)).problem()).isNotNull()
    }

    @Test
    fun controlsRespectFullscreenJavascriptAndStorage() {
        val web = WebViewConfig(fullscreenEnabled = true, browserToolbarEnabled = true, showToolbarInFullscreen = false,
            downloadLocationMode = DownloadLocationMode.APP_PRIVATE, resumeLastPageOnLaunch = true)
        fun project(config: WebViewConfig) = DesktopProject(app.copy(webViewConfig = config))
        assertThat(project(web).privateDownloads).isTrue()
        assertThat(project(web).toolbar).isTrue()
        assertThat(project(web.copy(browserToolbarEnabled = false)).toolbar).isFalse()
        assertThat(project(web.copy(showToolbarInFullscreen = true)).toolbar).isTrue()
        assertThat(project(web.copy(fullscreenEnabled = false)).toolbar).isTrue()
        assertThat(project(web.copy(fullscreenEnabled = false, javaScriptEnabled = false)).toolbar).isFalse()
        assertThat(project(web.copy(domStorageEnabled = false)).resumeLastPage).isFalse()
    }

    @Test
    fun protectedProjectsKeepBothSecretsAndCannotExportWithInvalidInputs() {
        fun project(password: String?, vararg codes: String) = DesktopProject(app.copy(
            activationEnabled = codes.isNotEmpty(),
            activationCodeList = codes.map { ActivationCode(it) },
            apkExportConfig = ApkExportConfig(encryptionConfig = ApkEncryptionConfig(
                enabled = password != null, customPassword = password
            ))
        ))
        val secured = project("secret.42", "first", "second")
        assertThat(secured.problem()).isNull()
        assertThat(secured.password).isEqualTo("secret.42")
        assertThat(secured.locked).isTrue()
        assertThat(project(null, "local").locked).isTrue()
        assertThat(project(null, "local").problem()).isNull()
        assertThat(project("secret.42").problem()).isNull()
        assertThat(project("short").problem()).isNotNull()
        assertThat(project("secret.42", "first", " first ").problem()).isNotNull()
        assertThat(project(null, "  ").problem()).isNotNull()
        assertThat(project(null, "a\u0000b").problem()).isNotNull()
        assertThat(project(null).locked).isFalse()
    }

    @Test
    fun pageFeaturesRequireJavascriptAndStaticProxyDoesNot() {
        val config = WebViewConfig(javaScriptEnabled = false, proxyMode = "STATIC",
            proxyHost = "127.0.0.1", proxyPort = 48773, proxyType = "HTTP")
        val source = app.copy(webViewConfig = config)
        val project = DesktopProject(source)
        assertThat(project.problem()).isNull()
        assertThat(project.proxy).isEqualTo("http://127.0.0.1:48773")
        assertThat(DesktopProject(source.copy(adBlockEnabled = true)).problem()).isNotNull()
        assertThat(DesktopProject(source.copy(pluginsEnabled = true)).problem()).isNotNull()
        val packetProtection = DesktopProject(source.copy(webViewConfig = config.copy(antiCapture = true)))
        assertThat(packetProtection.problem()).isNull()
    }
}
