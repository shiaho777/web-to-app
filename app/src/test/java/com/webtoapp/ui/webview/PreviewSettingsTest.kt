package com.webtoapp.ui.webview

import android.content.pm.ActivityInfo
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.FullscreenVideoOrientation
import com.webtoapp.data.model.OrientationMode
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.SwipeRefreshZone
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.shared.projectOrientation
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element

class PreviewSettingsTest {
    private val app = WebApp(id = 1, name = "Preview", url = "https://example.org")
    private val web = app.webViewConfig

    @Test
    fun allModesKeepTheirAndroidMeaning() {
        val expected = mapOf(
            OrientationMode.PORTRAIT to ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            OrientationMode.LANDSCAPE to ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            OrientationMode.REVERSE_PORTRAIT to ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
            OrientationMode.REVERSE_LANDSCAPE to ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            OrientationMode.SENSOR_PORTRAIT to ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            OrientationMode.SENSOR_LANDSCAPE to ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            OrientationMode.AUTO to ActivityInfo.SCREEN_ORIENTATION_USER
        )
        for (mode in OrientationMode.entries) {
            assertThat(projectOrientation(mode, false, false)).isEqualTo(expected.getValue(mode))
            if (mode != OrientationMode.PORTRAIT) {
                assertThat(projectOrientation(mode, true, true)).isEqualTo(expected.getValue(mode))
            }
            assertThat(projectOrientation(mode, false, false, true)).isEqualTo(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        }
        assertThat(projectOrientation(OrientationMode.PORTRAIT, true, false)).isEqualTo(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        assertThat(projectOrientation(OrientationMode.PORTRAIT, false, true)).isEqualTo(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    }

    @Test
    fun windowAndRefreshChangesWorkInBothDirectionsWithoutReplacingThePage() {
        val changed = app.copy(
            updatedAt = app.updatedAt + 1,
            categoryId = 7,
            homeSortIndex = 42,
            webViewConfig = web.copy(
                orientationMode = OrientationMode.REVERSE_LANDSCAPE,
                landscapeMode = true,
                fullscreenVideoOrientation = FullscreenVideoOrientation.KEEP_CURRENT,
                screenAwakeMode = ScreenAwakeMode.TIMED,
                screenAwakeTimeoutMinutes = 3,
                screenBrightness = 60,
                swipeRefreshEnabled = !web.swipeRefreshEnabled,
                swipeRefreshZone = SwipeRefreshZone.ANYWHERE
            )
        )
        assertThat(app.canReusePreview(changed)).isTrue()
        assertThat(changed.canReusePreview(app)).isTrue()
        assertThat(app.canReusePreview(app.copy(webViewConfig = web.copy(keepScreenOn = true)))).isTrue()
    }

    @Test
    fun runtimeChangesRebuildEvenWithIdenticalIdsAndTimestamps() {
        val changed = listOf(
            app.copy(url = "https://example.org/next"),
            app.copy(pluginsEnabled = true, pluginIds = listOf("test")),
            app.copy(adBlockEnabled = true),
            app.copy(activationEnabled = true),
            app.copy(splashEnabled = true),
            app.copy(apkExportConfig = ApkExportConfig(engineType = "GECKOVIEW")),
            app.copy(webViewConfig = web.copy(orientationMode = OrientationMode.AUTO, hideToolbar = !web.hideToolbar)),
            app.copy(webViewConfig = web.copy(browserToolbarEnabled = !web.browserToolbarEnabled)),
            app.copy(webViewConfig = web.copy(javaScriptEnabled = !web.javaScriptEnabled)),
            app.copy(webViewConfig = web.copy(pageZoomPercent = 125)),
            app.copy(webViewConfig = web.copy(webViewLoginsEnabled = !web.webViewLoginsEnabled))
        )
        changed.forEach { assertThat(app.canReusePreview(it)).isFalse() }
        val external = web.copy(browserLaunch = BrowserLaunchConfig(mode = BrowserLaunchConfig.TWA))
        assertThat(app.copy(webViewConfig = external).canReusePreview(
            app.copy(webViewConfig = external.copy(orientationMode = OrientationMode.AUTO))
        )).isFalse()
    }

    @Test
    fun onlyProjectWindowsOptIntoAndroid16OrientationCompatibility() {
        val host = File("src/main/AndroidManifest.xml")
        val shell = File("../shell/src/main/AndroidManifest.xml")
        val windows = PreviewTrust.entries.flatMap {
            listOf(it.activity(false), it.activity(true))
        }.map { it.name.removePrefix("com.webtoapp") }
        assertThat(orientationActivities(host)).containsExactlyElementsIn(windows + listOf(
            ".ui.gallery.GalleryPlayerActivity", ".ui.media.MediaAppActivity",
            ".ui.splash.SplashLauncherActivity", ".ui.shell.ShellActivity"
        ))
        assertThat(orientationActivities(shell)).containsExactly(".ui.shell.ShellActivity")
    }

    private fun orientationActivities(manifest: File): List<String> {
        val properties = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
            .getElementsByTagName("property")
        return (0 until properties.length).mapNotNull { index ->
            val property = properties.item(index) as Element
            if (property.getAttribute("android:name") != "android.window.PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY") {
                return@mapNotNull null
            }
            assertThat(property.getAttribute("android:value")).isEqualTo("true")
            val owner = property.parentNode as Element
            assertThat(owner.tagName).isEqualTo("activity")
            owner.getAttribute("android:name")
        }
    }
}
