package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
}
