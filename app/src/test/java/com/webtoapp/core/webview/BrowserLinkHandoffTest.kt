package com.webtoapp.core.webview

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BrowserLinkHandoffTest {

    @Test
    fun `a dashboard can hand off links on its host and other ports`() {
        val dashboard = "http://nas.local:8080/dash"
        assertThat(BrowserLinkHandoff.canOpen("http://nas.local:8080/service", dashboard)).isTrue()
        assertThat(BrowserLinkHandoff.canOpen("http://nas.local:8090/", dashboard)).isTrue()
        assertThat(BrowserLinkHandoff.canOpen("https://elsewhere.example/", dashboard)).isTrue()
    }

    @Test
    fun `anchors and local runtime navigation remain in the page`() {
        val dashboard = "https://nas.example/dash#top"
        assertThat(BrowserLinkHandoff.canOpen("https://nas.example/dash#tools", dashboard)).isFalse()
        assertThat(BrowserLinkHandoff.canOpen("http://127.0.0.1:8080/page", "http://localhost:8080/")).isFalse()
        assertThat(BrowserLinkHandoff.canOpen("file:///android_asset/service.html", dashboard)).isFalse()
        assertThat(BrowserLinkHandoff.canOpen("https://nas.example/service", "file:///android_asset/index.html")).isTrue()
    }

    @Test
    fun `startup and known sign-in URLs stay in the engine`() {
        assertThat(BrowserLinkHandoff.canOpen("https://nas.example/dash", null)).isFalse()
        assertThat(BrowserLinkHandoff.canOpen("https://accounts.google.com/o/oauth2/auth", "https://nas.example/")).isFalse()
        assertThat(BrowserLinkHandoff.canOpen("intent://nas.example/", "https://nas.example/")).isFalse()
    }

    @Test
    fun `a browser with a generic view filter receives the tapped web URL`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val browserPackage = "org.example.browser"
        val browserQuery = Intent(Intent.ACTION_VIEW, Uri.parse("https:")).addCategory(Intent.CATEGORY_BROWSABLE)
        val browser = ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                name = "$browserPackage.BrowserActivity"
                packageName = browserPackage
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = browserPackage }
            }
        }
        shadowOf(context.packageManager).addResolveInfoForIntent(browserQuery, browser)

        assertThat(BrowserLinkHandoff.open(context, "https://nas.example/service")).isTrue()

        val launched = shadowOf(context).nextStartedActivity
        assertThat(launched.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(launched.dataString).isEqualTo("https://nas.example/service")
        assertThat(launched.`package`).isEqualTo(browserPackage)
        assertThat(launched.selector).isNull()
    }
}
