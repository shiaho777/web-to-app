package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.*
import com.webtoapp.ui.shell.fetchFeedItems
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MultiWebAppearanceTest {
    @Test
    fun artworkSurvivesExportAndSourceRestore() {
        val image = MultiWebPicture(asset = "ab".repeat(32) + ".webp", focusX = 0.15f, focusY = 0.9f)
        val site = MultiWebSite(id = "site", name = "Alias", url = "https://example.org", sourceAppId = 17,
            artwork = MultiWebSiteArtwork(icon = image, cover = image, accent = "#245069"))
        val style = MultiWebAppearance(background = image, backgroundColor = "#263846", showDomains = false, followPageColor = false,
            tabContent = "ICONS", tabWidth = "SCROLL", tabIndicator = "LINE", tabBackground = "CUSTOM",
            hideTabsOnScroll = true, swipeEnabled = false, swipeArea = "BAR", preferSiteSwitch = true,
            tabAnimation = "FADE", loopTabs = true, reselectAction = "TOP", cardRadius = 24, cardSpacing = 16,
            coverPercent = 60, coverScale = "FIT", cardTitle = "TOP", cardShadow = 5, cardBorder = true,
            cardOpacity = 85, drawerEnd = true, drawerWidth = 305, drawerGesture = "EDGE",
            drawerSearch = false, drawerFavorites = false)
        val app = WebApp(name = "Sites", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = listOf(site), projectId = "photos", appearance = style))
        val config = app.toApkConfig("com.example.sites")
        assertThat(config.multiWeb.pictures()).containsExactly(image)
        val json = ApkConfigJsonFactory.toShellConfigJson(config)
        val shell = Gson().fromJson(json, ShellConfig::class.java)
        assertThat(shell.multiWebConfig.sites.single().sourceAppId).isEqualTo(17L)
        val restored = requireNotNull(shell.toRestoredWebApp().multiWebConfig)
        assertThat(restored.appearance).isEqualTo(style)
        assertThat(restored.sites.single().artwork).isEqualTo(site.artwork)
        assertThat(restored.sites.single().name).isEqualTo("Alias")
        assertThat(image.packagedPath()).isEqualTo("multi_web/${MultiWebPicture.DIRECTORY}/${image.asset}")
        assertThat(Gson().toJson(image.copy(pickedUri = "content://temporary/item"))).doesNotContain("temporary")
    }

    @Test
    fun feedUsesTheFinalPageAddressToResolveArticleLinks() {
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val serve = FutureTask {
                repeat(4) {
                    server.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        val path = reader.readLine().split(' ')[1]
                        while (!reader.readLine().isNullOrEmpty()) { }
                        val response = if (path == "/start") {
                            "HTTP/1.1 302 Found\r\nLocation: /news/index.html\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        } else {
                            val html = """<a href="/first">First article</a><a href="second">Second article</a>"""
                            "HTTP/1.1 200 OK\r\nContent-Length: ${html.length}\r\nConnection: close\r\n\r\n$html"
                        }
                        socket.getOutputStream().write(response.toByteArray())
                    }
                }
            }
            Thread(serve).apply { isDaemon = true }.start()
            val origin = "http://127.0.0.1:${server.localPort}"
            val site = MultiWebSiteShellConfig(id = "news", name = "News", url = "$origin/start")
            for (selector in listOf("", "a")) {
                val articles = fetchFeedItems(listOf(site.copy(cssSelector = selector)), WebViewConfig())
                assertThat(articles.map { it.url }).containsExactly("$origin/first", "$origin/news/second")
                assertThat(articles.map { it.siteId }.distinct()).containsExactly("news")
            }
            serve.get(10, TimeUnit.SECONDS)
        }
    }

    @Test
    fun legacyColorsStayWithEnabledSitesWhenReordered() {
        val old = Gson().fromJson("""{"sites":[{"id":"a","enabled":true},{"id":"b","enabled":false},{"id":"c","enabled":true}]}""", MultiWebConfig::class.java)
        assertThat(old.appearance).isNull()
        val migrated = old.copy(sites = old.withStableCardColors().reversed(), appearance = MultiWebAppearance())
        assertThat(migrated.withStableCardColors().filter { it.enabled }.map { it.artwork?.legacyPaletteIndex }).containsExactly(1, 0).inOrder()
        assertThat(MultiWebPicture(asset = "../escape.webp").runCatching { packagedPath() }.isFailure).isTrue()
    }
}
