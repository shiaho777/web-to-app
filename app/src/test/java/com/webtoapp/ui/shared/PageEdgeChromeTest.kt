package com.webtoapp.ui.shared

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.core.view.WindowInsetsControllerCompat
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.webview.PageEdgeColors
import com.webtoapp.core.webview.StatusBarPageColorSampler
import com.webtoapp.core.webview.pageEdgeStrip
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.ui.components.statusBarImageSamples
import com.webtoapp.ui.shell.resolveTabBar
import com.webtoapp.ui.shell.samplesTabHeader
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PageEdgeChromeTest {

    @Test
    fun `custom and page tabs share readable header text and automatic icons on the same blue`() {
        val blue = "#5E72E3"
        val colors = TopTabColors()
        val custom = MultiWebAppearance(tabBackground = "CUSTOM", backgroundColor = blue.lowercase())
        val page = MultiWebAppearance(tabBackground = "PAGE")
        val surface = ComposeColor.White
        assertThat(custom.samplesTabHeader(true)).isTrue()
        assertThat(page.samplesTabHeader(true)).isTrue()
        val preview = custom.resolveTabBar(true, surface, null)
        assertThat(preview).isEqualTo(TabBarAppearance(blue, false))
        assertThat(page.resolveTabBar(true, surface, TabBarAppearance(blue))).isEqualTo(preview)
        for (foreground in listOf("#FFFFFF", "#000000", null, "#6974E3", "#000000", "#FFFFFF")) {
            colors.recordSample("router", blue, foreground)
            val sample = colors.siteAppearance("router", null)
            val bar = custom.resolveTabBar(true, surface, sample)
            val dark = foreground == "#000000"
            assertThat(bar).isEqualTo(TabBarAppearance(blue, dark))
            assertThat(page.resolveTabBar(true, surface, sample)).isEqualTo(bar)
            for (mode in listOf("TRANSPARENT", "PAGE_TOP", "CUSTOM")) {
                assertThat(statusBar(mode, customColor = blue, pageTop = blue, topTabs = bar).darkIcons).isEqualTo(dark)
                assertThat(statusBar(mode, customColor = blue, pageTop = blue, topTabs = bar, darkIcons = !dark).darkIcons).isEqualTo(!dark)
            }
        }
        colors.recordSample("router", blue, "#000000")
        colors.recordSample("router", null)
        assertThat(custom.resolveTabBar(true, surface, colors.siteAppearance("router", null))).isEqualTo(preview)
        assertThat(statusBar(topTabs = preview).darkIcons).isFalse()
    }

    @Test
    fun `unrelated pages and surfaces never supply a custom tab foreground`() {
        val blue = "#5E72E3"
        val custom = MultiWebAppearance(tabBackground = "CUSTOM", backgroundColor = blue)
        val blackText = TabBarAppearance("#FFFFFF", true)
        val surface = ComposeColor.White
        val bar = custom.resolveTabBar(true, surface, blackText)
        assertThat(bar).isEqualTo(TabBarAppearance(blue, false))
        assertThat(statusBar("PAGE_TOP", pageTop = "#FFFFFF", topTabs = bar).darkIcons).isTrue()
        assertThat(statusBar("CUSTOM", customColor = blue, topTabs = bar).darkIcons).isFalse()
        assertThat(custom.samplesTabHeader(false)).isFalse()
        assertThat(custom.resolveTabBar(false, surface, bar).darkContent).isFalse()
        for (style in listOf(
            custom.copy(tabBackground = "THEME"), custom.copy(background = MultiWebPicture()),
            custom.copy(backgroundColor = "#805E72E3"), custom.copy(backgroundColor = "invalid")
        )) {
            assertThat(style.samplesTabHeader(true)).isFalse()
            assertThat(style.resolveTabBar(true, surface, bar).darkContent).isNull()
        }
        for (color in listOf("#FFFFFF", "#777777", "#FFFF00", "#3598DB", "#000000")) {
            val result = custom.copy(backgroundColor = color).resolveTabBar(true, surface, bar)
            assertThat(result).isEqualTo(TabBarAppearance(color))
            assertThat(statusBar(topTabs = result).darkIcons).isEqualTo(color != "#000000")
        }
    }

    @Test
    fun `adaptive tabs carry their own header contrast through same-color site switches`() {
        val colors = TopTabColors()
        val blue = "#5E72E3"
        colors.recordSample("router", blue, "#FFFFFF")
        colors.recordSample("other", blue, "#000000")
        val router = requireNotNull(colors.siteAppearance("router", null))
        val other = requireNotNull(colors.siteAppearance("other", null))
        assertThat(router.darkContent).isFalse()
        assertThat(other.darkContent).isTrue()
        for (mode in listOf("PAGE_TOP", "TRANSPARENT")) {
            assertThat(statusBar(mode, pageTop = blue, topTabs = router, pageForeground = "#000000").darkIcons).isFalse()
            assertThat(statusBar(mode, pageTop = blue, topTabs = other, pageForeground = "#FFFFFF").darkIcons).isTrue()
            assertThat(statusBar(mode, pageTop = blue, topTabs = router, darkIcons = true).darkIcons).isTrue()
        }
        colors.rememberDisplayedColor(router)
        assertThat(colors.displayed(null, false)).isEqualTo(TabBarAppearance(blue))
        assertThat(colors.siteAppearance("new", blue)).isEqualTo(TabBarAppearance(blue))
        assertThat(statusBar("CUSTOM", customColor = blue, topTabs = router).darkIcons).isFalse()
        assertThat(statusBar("PAGE_TOP", pageTop = "#FFFFFF", topTabs = router).darkIcons).isTrue()
        assertThat(statusBar(topTabs = router, browserToolbarVisible = true).darkIcons).isTrue()
    }

    @Test
    fun `missing or unreadable text clears a previous tab foreground`() {
        val colors = TopTabColors()
        val blue = "#5E72E3"
        for (invalid in listOf(null, "#80FFFFFF", "#6974E3", "invalid")) {
            colors.recordSample("site", blue, "#FFFFFF")
            colors.recordSample("site", blue, invalid)
            val tabs = requireNotNull(colors.siteAppearance("site", null))
            assertThat(tabs.darkContent).isNull()
            assertThat(statusBar(topTabs = tabs, pageTop = blue, pageForeground = "#000000").darkIcons).isFalse()
        }
    }

    @Test
    fun `hidden tabs stop influencing either edge and reappear with their own color`() {
        for (top in listOf(true, false)) {
            for (hidden in listOf(false, true, false)) {
                val tabs = visibleTabs(TabBarAppearance("#000000"), top, hidden)
                val bars = statusBar(pageTop = "#FFFFFF", pageBottom = "#FFFFFF", topTabs = tabs.top, bottomTabs = tabs.bottom)
                assertThat(bars.darkIcons).isEqualTo(hidden || !top)
                assertThat(bars.navigation.darkIcons).isEqualTo(hidden || top)
                assertThat(bars.navigation.visibleColor).isEqualTo(if (hidden || top) Color.WHITE else Color.BLACK)
            }
        }
        val white = TabBarAppearance("#FFFFFF")
        assertThat(statusBar("PAGE_TOP", pageBottom = "#111111", bottomTabs = white).navigation.darkIcons).isTrue()
        assertThat(statusBar("CUSTOM", customColor = "#000000", bottomTabs = white).navigation.darkIcons).isFalse()
        assertThat(statusBar(bottomTabs = white, darkIcons = false).navigation.darkIcons).isFalse()
    }

    @Test
    fun `image contrast follows the crop behind icons and both alpha channels`() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        bitmap.setPixels(IntArray(1000) { Color.BLACK }, 0, 100, 0, 45, 100, 10)
        val crop = statusBarImageSamples(bitmap, 100, 10)
        assertThat(statusBar(imageSamples = crop).darkIcons).isFalse()
        assertThat(statusBar(imageSamples = statusBarImageSamples(bitmap, 100, 100)).darkIcons).isTrue()
        assertThat(statusBar(imageSamples = crop, backgroundAlpha = 0.2f).darkIcons).isTrue()
        assertThat(statusBar(imageSamples = crop, darkIcons = true).darkIcons).isTrue()
        assertThat(statusBar(imageSamples = intArrayOf(Color.TRANSPARENT)).darkIcons).isTrue()
        assertThat(statusBar(imageSamples = intArrayOf(0x80000000.toInt()), backgroundAlpha = 0.5f).darkIcons).isTrue()
        assertThat(statusBar(imageSamples = crop, pageBottom = "#FFFFFF").navigation.darkIcons).isTrue()
    }

    @Test
    fun `page bands and navigation use their own rendered edge`() {
        for (mode in listOf("TRANSPARENT", "PAGE_TOP")) {
            val bars = statusBar(mode, customColor = "#FF0000", pageTop = "#112233", pageBottom = "#EEEEEE")
            assertThat(bars.topMarginColor).isEqualTo(Color.parseColor("#112233"))
            assertThat(bars.darkIcons).isFalse()
            assertThat(bars.navigation.visibleColor).isEqualTo(Color.parseColor("#EEEEEE"))
            assertThat(bars.navigation.darkIcons).isTrue()
            assertThat(bars.navigation.windowColor).isEqualTo(if (mode == "TRANSPARENT") Color.TRANSPARENT else bars.navigation.visibleColor)
            for (missing in listOf(null, " ", "invalid")) {
                assertThat(statusBar(mode, pageTop = "#112233", pageBottom = missing).navigation.visibleColor).isEqualTo(Color.WHITE)
            }
        }
    }

    @Test
    fun `theme and custom margins use the actual theme and configured opacity`() {
        val theme = Color.parseColor("#26384A")
        val themed = statusBar("THEME", pageTop = "#FFFFFF", pageBottom = "#FFFFFF", themeColor = theme)
        assertThat(themed.topMarginColor).isEqualTo(theme)
        assertThat(themed.navigation.visibleColor).isEqualTo(theme)
        val custom = statusBar("CUSTOM", customColor = "#000000", backgroundAlpha = 0.2f)
        assertThat(custom.topMarginColor).isEqualTo(Color.parseColor("#CCCCCC"))
        assertThat(custom.bandColor).isEqualTo(custom.topMarginColor)
        assertThat(custom.navigation.visibleColor).isEqualTo(custom.bandColor)
        assertThat(custom.navigation.windowColor).isEqualTo(custom.bandColor)
        assertThat(custom.navigation.darkIcons).isTrue()
        assertThat(statusBar("CUSTOM", customColor = null, themeColor = theme).navigation.visibleColor).isEqualTo(theme)
    }

    @Test
    fun `automatic foreground stays consistent across modes and manual choices win`() {
        for ((hex, dark) in mapOf("#5E72E3" to false, "#777777" to true, "#FFFFFF" to true, "#000000" to false)) {
            for (mode in listOf("PAGE_TOP", "TRANSPARENT", "CUSTOM")) {
                val bars = statusBar(mode, customColor = hex, pageTop = hex, pageBottom = hex)
                assertThat(bars.darkIcons).isEqualTo(dark)
                assertThat(bars.navigation.darkIcons).isEqualTo(dark)
                val manual = statusBar(mode, customColor = hex, pageTop = hex, pageBottom = hex, darkIcons = !dark)
                assertThat(manual.darkIcons).isEqualTo(!dark)
                assertThat(manual.navigation.darkIcons).isEqualTo(!dark)
            }
        }
        assertThat(statusBar("CUSTOM", customColor = "#3598DB", pageTop = "#3598DB", pageForeground = "#FFFFFF").darkIcons).isFalse()
    }

    @Test
    fun `only visible page-dependent surfaces need bottom pixels`() {
        for (mode in listOf("PAGE_TOP", "TRANSPARENT")) {
            assertThat(PageEdgeChrome.needsBottomSample(mode, true, 0)).isTrue()
            assertThat(PageEdgeChrome.needsBottomSample(mode, false, 48)).isTrue()
            assertThat(PageEdgeChrome.needsBottomSample(mode, false, 0)).isFalse()
        }
        for (mode in listOf("THEME", "CUSTOM", null)) {
            assertThat(PageEdgeChrome.needsBottomSample(mode, true, 48)).isFalse()
        }
    }

    @Test
    fun `rendered bottom requests are independent of the top and use the visible edge`() {
        val sample = StatusBarPageColorSampler.decodeSample(
            """{"top":"#353A40","bottom":null,"renderBottom":true}"""
        )
        assertThat(sample.renderTop).isFalse()
        assertThat(sample.renderBottom).isTrue()
        assertThat(sample.colors.bottom).isNull()
        val visible = Rect(20, 60, 1020, 1720)
        assertThat(pageEdgeStrip(visible, 50, true)).isEqualTo(Rect(120, 1670, 920, 1720))
        assertThat(pageEdgeStrip(visible, 50, false)).isEqualTo(Rect(120, 60, 920, 110))
        assertThat(pageEdgeStrip(Rect(0, 50, 100, 60), 50, true)).isEqualTo(Rect(10, 50, 90, 60))
    }

    @Test
    fun `navigation icons follow the bottom unless explicitly configured`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val window = activity.window
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        for (bottom in listOf("#666666", "#494949", "#FFFFFF")) {
            statusBar("PAGE_TOP", pageBottom = bottom).navigation.applyTo(activity)
            assertThat(window.navigationBarColor).isEqualTo(Color.parseColor(bottom))
            assertThat(window.isNavigationBarContrastEnforced).isFalse()
            assertThat(controller.isAppearanceLightNavigationBars).isEqualTo(bottom == "#FFFFFF")
        }
        statusBar(pageBottom = "#494949").navigation.applyTo(activity)
        assertThat(window.navigationBarColor).isEqualTo(Color.TRANSPARENT)
        assertThat(controller.isAppearanceLightNavigationBars).isFalse()
        statusBar("PAGE_TOP", pageBottom = "#494949", darkIcons = true).navigation.applyTo(activity)
        assertThat(controller.isAppearanceLightNavigationBars).isTrue()
    }

    @Test
    fun `sampler accepts a hex and a top-bottom object`() {
        assertThat(StatusBarPageColorSampler.decodePageEdgeColors(null)).isEqualTo(PageEdgeColors(null, null))
        assertThat(StatusBarPageColorSampler.decodePageEdgeColors("null")).isEqualTo(PageEdgeColors(null, null))
        assertThat(StatusBarPageColorSampler.decodePageEdgeColors("\"#AABBCC\""))
            .isEqualTo(PageEdgeColors("#AABBCC", "#AABBCC", "#AABBCC"))
        assertThat(
            StatusBarPageColorSampler.decodePageEdgeColors(
                """{"top":"#112233","bottom":"#445566","page":"#778899"}"""
            )
        ).isEqualTo(PageEdgeColors("#112233", "#445566", "#778899"))
        assertThat(
            StatusBarPageColorSampler.decodePageEdgeColors(
                "\"{\\\"top\\\":\\\"#112233\\\",\\\"bottom\\\":\\\"#445566\\\"}\""
            )
        ).isEqualTo(PageEdgeColors("#112233", "#445566"))
        assertThat(
            StatusBarPageColorSampler.decodePageEdgeColors("""{"top":null,"bottom":"#445566"}""")
        ).isEqualTo(PageEdgeColors(null, "#445566"))
        assertThat(StatusBarPageColorSampler.decodePageEdgeColors("not-a-color"))
            .isEqualTo(PageEdgeColors(null, null))
    }

    @Test
    fun `page foreground belongs to the same rendered background`() {
        val sample = StatusBarPageColorSampler.decodePageEdgeColors(
            """{"top":"#3598DB","topForeground":"#FFFFFF","bottom":"#FFFFFF"}"""
        )
        assertThat(sample.topForeground).isEqualTo("#FFFFFF")
        assertThat(sample.withRenderedTop("#3598DB")).isEqualTo(sample)
        assertThat(sample.withRenderedTop("#101010")).isEqualTo(PageEdgeColors("#101010", "#FFFFFF"))
    }

    @Test
    fun `automatic icons match legible text on solid blue and red headers`() {
        for (mode in listOf("PAGE_TOP", "TRANSPARENT")) {
            for (color in listOf("#3598DB", "#E84C3D")) {
                val light = statusBar(mode, pageTop = color, pageForeground = "#FFFFFF")
                assertThat(light.darkIcons).isFalse()
                assertThat(light.bandColor).isEqualTo(Color.parseColor(color))
                assertThat(statusBar(mode, pageTop = color, pageForeground = "#000000").darkIcons).isTrue()
                assertThat(statusBar(mode, pageTop = color).darkIcons).isTrue()
                assertThat(statusBar(mode, pageTop = color, pageForeground = "#FFFFFF", darkIcons = true).darkIcons).isTrue()
            }
        }
    }

    @Test
    fun `poor contrast and unrelated surfaces do not inherit the page foreground`() {
        val blue = "#3598DB"
        val white = "#FFFFFF"
        assertThat(statusBar(pageTop = blue, pageForeground = "#CCCCCC").darkIcons).isTrue()
        assertThat(statusBar(pageTop = blue, pageForeground = "#80FFFFFF").darkIcons).isTrue()
        assertThat(statusBar(pageTop = "#FFFF00", pageForeground = white).darkIcons).isTrue()
        assertThat(statusBar(pageTop = "#101010", pageForeground = "#000000").darkIcons).isFalse()
        assertThat(statusBar(pageTop = blue, topTabs = TabBarAppearance(blue), pageForeground = white).darkIcons).isTrue()
        assertThat(statusBar(pageTop = blue, browserToolbarVisible = true, themeColor = Color.parseColor(blue),
            pageForeground = white).darkIcons).isTrue()
        assertThat(statusBar("CUSTOM", pageTop = blue, customColor = "#FFFFFF", pageForeground = white).darkIcons).isTrue()
        assertThat(statusBar("PAGE_TOP", pageTop = blue, backgroundAlpha = 0.2f, pageForeground = white).darkIcons).isTrue()
    }

    @Test
    fun `normal transparent layout paints the sampled color and switches icons with it`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val light = statusBar(pageTop = "#E2EAEE")
        val dark = statusBar(pageTop = "#171923")

        light.applyTo(activity)
        assertThat(light.bandColor).isEqualTo(Color.parseColor("#E2EAEE"))
        assertThat(activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR).isNotEqualTo(0)

        WindowHelper.applyImmersiveFullscreen(activity, enabled = false, statusBarAppearance = dark)
        assertThat(dark.bandColor).isEqualTo(Color.parseColor("#171923"))
        assertThat(activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR).isEqualTo(0)
        assertThat(activity.window.statusBarColor).isEqualTo(Color.TRANSPARENT)
        assertThat(activity.window.isStatusBarContrastEnforced).isFalse()
    }

    @Test
    fun `missing and invalid page colors fall back to the rendered shell surface`() {
        for (sample in listOf(null, "not-a-color")) {
            val darkSurface = statusBar(pageTop = sample, themeColor = Color.parseColor("#121215"))
            assertThat(darkSurface.darkIcons).isFalse()
            assertThat(darkSurface.bandColor).isEqualTo(Color.parseColor("#121215"))

            val lightSurface = statusBar(pageTop = sample, themeColor = Color.WHITE)
            assertThat(lightSurface.darkIcons).isTrue()
            assertThat(lightSurface.bandColor).isEqualTo(Color.WHITE)
        }
    }

    @Test
    fun `fullscreen transparency and native toolbars use their visible backdrop`() {
        val fullscreen = statusBar(pageTop = "#171923", pageBehindBar = true)
        assertThat(fullscreen.bandColor).isNull()
        assertThat(fullscreen.darkIcons).isFalse()

        val withTabs = statusBar(pageTop = "#171923", topTabs = TabBarAppearance("#FFFFFF"))
        assertThat(withTabs.bandColor).isEqualTo(Color.WHITE)
        assertThat(withTabs.darkIcons).isTrue()

        val withToolbar = statusBar(pageTop = "#171923", browserToolbarVisible = true)
        assertThat(withToolbar.bandColor).isEqualTo(Color.WHITE)
        assertThat(withToolbar.darkIcons).isTrue()
    }

    @Test
    fun `theme mode and translucent colors use the rendered color for contrast`() {
        val themed = statusBar(mode = "THEME", pageTop = "#FFFFFF", themeColor = Color.BLACK)
        assertThat(themed.bandColor).isEqualTo(Color.BLACK)
        assertThat(themed.darkIcons).isFalse()

        val translucent = statusBar(mode = "CUSTOM", customColor = "#000000", backgroundAlpha = 0.2f)
        assertThat(translucent.bandColor).isEqualTo(Color.parseColor("#CCCCCC"))
        assertThat(translucent.darkIcons).isTrue()
        assertThat(statusBar(pageTop = "#777777").darkIcons).isTrue()
        assertThat(statusBar(pageTop = "#FFFFFF", darkIcons = false).darkIcons).isFalse()
    }

    @Test
    @Config(sdk = [29])
    fun `classic window uses a solid native bar and no Compose band`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val appearance = statusBar(pageTop = "#FFFFFF", themeColor = Color.BLACK, classicWindow = true)
        appearance.applyTo(activity)

        assertThat(appearance.bandColor).isNull()
        assertThat(activity.window.statusBarColor).isEqualTo(Color.BLACK)
        assertThat(appearance.darkIcons).isFalse()
    }

    @Test
    fun `preview and shell paint the margin bands and the navigation bar`() {
        val shellLayout = readSource("com/webtoapp/ui/shell/ShellScaffoldLayout.kt")
        val preview = readSource("com/webtoapp/ui/webview/WebViewActivity.kt")
        val shellActivity = readSource("com/webtoapp/ui/shell/ShellActivity.kt")
        assertThat(shellLayout).contains("pageEdgeBands(")
        assertThat(readSource("com/webtoapp/ui/shell/ShellScreen.kt")).contains("StatusBarOverlay(appearance")
        assertThat(preview).contains("StatusBarOverlay(appearance")
        assertThat(preview).contains("pageEdgeBands(")
        assertThat(shellActivity).contains("applyPageEdgeNavigation(")
        assertThat(preview).contains("applyPageEdgeNavigation(")
        assertThat(shellActivity).contains("if (!enabled || !shouldHideNavBar) applyPageEdgeNavigation")
        assertThat(preview).contains("if (!enabled || !shouldHideNavBar) applyPageEdgeNavigation")
    }

    @Test
    fun `focus changes reuse the appearance used to draw the band`() {
        val shellActivity = readSource("com/webtoapp/ui/shell/ShellActivity.kt")
        val focusChanged = shellActivity
            .substringAfter("override fun onWindowFocusChanged")
            .substringBefore("override fun onSaveInstanceState")
        assertThat(focusChanged).contains("refreshStatusBarAppearance()")
        assertThat(shellActivity).contains("statusBarAppearance?.applyTo(this)")
        assertThat(shellActivity).contains("statusBarAppearance = statusBarAppearance")
    }

    private fun statusBar(
        mode: String = "TRANSPARENT",
        customColor: String? = null,
        backgroundAlpha: Float = 1f,
        darkIcons: Boolean? = null,
        pageTop: String? = null,
        topTabs: TabBarAppearance? = null,
        themeColor: Int = Color.WHITE,
        pageBehindBar: Boolean = false,
        browserToolbarVisible: Boolean = false,
        classicWindow: Boolean = false,
        pageForeground: String? = null,
        pageBottom: String? = null,
        bottomTabs: TabBarAppearance? = null,
        imageSamples: IntArray? = null
    ) = resolveStatusBarAppearance(
        mode, customColor, if (imageSamples == null) "COLOR" else "IMAGE", imageSamples, backgroundAlpha, darkIcons, pageTop, topTabs,
        themeColor, pageBehindBar, browserToolbarVisible, classicWindow, pageForeground, pageBottom, bottomTabs
    )

    private fun readSource(relativePath: String): String {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists)
            ?: error("Cannot locate java directory")
        val file = File(javaRoot, relativePath)
        assertThat(file.isFile).isTrue()
        return file.readText()
    }
}
