package com.webtoapp.ui.shared

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

class TopTabChromeTest {

    @Test
    fun `page sample wins over the stored theme color`() {
        val colors = TopTabColors()
        assertThat(colors.siteAppearance("site", "#abcdef")?.background).isEqualTo("#ABCDEF")
        colors.recordSample("site", "#abc")
        assertThat(colors.siteAppearance("site", "#112233")?.background).isEqualTo("#AABBCC")
        assertThat(colors.siteAppearance("other", "abc")).isNull()
    }

    @Test
    fun `switching tabs keeps a displayed color until the destination has its own`() {
        val colors = TopTabColors()
        assertThat(colors.displayed(null, false).background).isEqualTo(TopTabChrome.LIGHT_BG)
        assertThat(colors.displayed(null, true).background).isEqualTo(TopTabChrome.DARK_BG)

        colors.recordSample("first", "#112233")
        colors.rememberDisplayedColor(colors.siteAppearance("first", null))
        assertThat(colors.displayed(colors.siteAppearance("second", null), false).background).isEqualTo("#112233")
        assertThat(colors.displayed(colors.siteAppearance("second", "#FEDCBA"), false).background).isEqualTo("#FEDCBA")

        colors.recordSample("second", "#FFFFFF")
        colors.recordSample("second", null)
        colors.recordSample("second", "invalid")
        colors.rememberDisplayedColor(colors.siteAppearance("second", null))
        assertThat(colors.displayed(colors.siteAppearance("second", null), false).background).isEqualTo("#FFFFFF")
        assertThat(colors.displayed(colors.siteAppearance("first", null), false).background).isEqualTo("#112233")
    }

    @Test
    fun `text contrast follows the bar luminance`() {
        assertThat(TopTabChrome.textIsLightOn("#112233")).isTrue()
        assertThat(TopTabChrome.textIsLightOn("#F5F5F5")).isFalse()
        assertThat(TopTabChrome.isLight("#FFFFFF")).isTrue()
        assertThat(TopTabChrome.isLight("#000000")).isFalse()
    }

    @Test
    fun `top tabs reuse the visited-tab session and accept a sideways swipe`() {
        val shell = readSource("com/webtoapp/ui/shell/MultiWebShellMode.kt")
        val browser = readSource("com/webtoapp/ui/shell/ShellBrowserView.kt")
        val topBranch = shell.substringAfter("\"TOP_TABS\"").substringBefore("\"CARDS\"")
        assertWithMessage("TOP_TABS must keep the TABS session and onCovered contract")
            .that(topBranch).contains("TabBarPlacement.TOP")
        assertThat(topBranch).contains("TabsMode(")
        assertThat(shell).contains("SiteTabSwipe.handler")
        assertThat(shell).contains("TopTabPager.translationX")
        assertThat(shell).contains("surface.onCovered()")
        assertThat(browser).contains("SiteTabSwipe.handler")
        assertThat(browser).contains("handler.onMove(")
        val editor = readSource("com/webtoapp/ui/screens/CreateMultiWebAppScreen.kt")
        assertThat(editor).contains("\"TOP_TABS\"")
        assertThat(editor).contains("WtaToggleRow(Strings.multiWebShowSiteIcons, showSiteIcons")
        assertThat(editor).contains("MultiWebTabBehavior(")
        val controls = readSource("com/webtoapp/ui/screens/MultiWebControls.kt")
        assertThat(controls).contains("style.copy(swipeEnabled = it)")
        assertThat(controls).contains("style.copy(tabBackground = it")
    }

    private fun readSource(relativePath: String): String {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists)
            ?: error("Cannot locate java directory")
        return File(javaRoot, relativePath).readText()
    }
}
