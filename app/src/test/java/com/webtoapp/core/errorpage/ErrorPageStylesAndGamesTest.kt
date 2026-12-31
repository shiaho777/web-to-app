package com.webtoapp.core.errorpage

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ErrorPageStylesAndGamesTest {

    @Test
    fun `every built in style returns css and body with title subtitle`() {
        ErrorPageStyle.entries.forEach { style ->
            val config = ErrorPageConfig(
                mode = ErrorPageMode.BUILTIN_STYLE,
                builtInStyle = style,
                language = "CHINESE"
            )
            val page = checkNotNull(ErrorPageManager(config).generateErrorPage(-1, "Unknown", null))
            val css = ErrorPageStyles.layout(style)
            assertThat(css).isNotEmpty()
            assertThat(page).contains(css)
            assertThat(page).contains("<h1>无法访问此网站</h1>")
            assertThat(page).contains("<p class=\"subtitle\">请检查网络连接后重试</p>")
        }
    }

    @Test
    fun `style specific css markers are present`() {
        assertThat(ErrorPageStyles.layout(ErrorPageStyle.MATERIAL)).contains(".retry-btn{min-width:45%}")
        assertThat(ErrorPageStyles.layout(ErrorPageStyle.SATELLITE)).contains(".retry-btn{border-radius:16px}")
        assertThat(ErrorPageStyles.layout(ErrorPageStyle.OCEAN)).contains("main{background:var(--page);border-radius:28px")
        assertThat(ErrorPageStyles.layout(ErrorPageStyle.FOREST)).contains("h1{font:600 29px/1.4 serif}")
        assertThat(ErrorPageStyles.layout(ErrorPageStyle.MINIMAL)).contains("h1{font-size:21px}")
        assertThat(ErrorPageStyles.layout(ErrorPageStyle.NEON)).contains("h1{font-weight:750;font-size:30px}")
    }

    @Test
    fun `every mini game returns executable js`() {
        MiniGameType.entries.forEach { type ->
            val js = ErrorPageGames.getGameJs(type)
            assertThat(js).contains("gameCanvas")
            assertThat(js).contains("(function()")
        }
    }

    @Test
    fun `mini game scripts include expected mechanics markers`() {
        assertThat(ErrorPageGames.getGameJs(MiniGameType.BREAKOUT)).contains("bricks")
        assertThat(ErrorPageGames.getGameJs(MiniGameType.MAZE)).contains("trail")
        assertThat(ErrorPageGames.getGameJs(MiniGameType.STAR_CATCH)).contains("stars")
        assertThat(ErrorPageGames.getGameJs(MiniGameType.INK_ZEN)).contains("inkDrops")
    }
}
