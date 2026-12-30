package com.webtoapp.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test

class BrowserToolbarToggleTest {

    @Test
    fun `enabling an empty toolbar restores all controls`() {
        val config = WebViewConfig(
            toolbarShowTitle = false, toolbarShowUrl = false, toolbarShowBack = false,
            toolbarShowForward = false, toolbarShowRefresh = false, toolbarShowConsole = false,
            toolbarShowFind = false, showFloatingBackButton = false
        )
        val result = config.withBrowserToolbarEnabled(true)

        assertThat(result.browserToolbarEnabled).isTrue()
        assertThat(result.toolbarShowTitle).isTrue()
        assertThat(result.toolbarShowUrl).isTrue()
        assertThat(result.toolbarShowBack).isTrue()
        assertThat(result.toolbarShowForward).isTrue()
        assertThat(result.toolbarShowRefresh).isTrue()
        assertThat(result.toolbarShowConsole).isTrue()
        assertThat(result.toolbarShowFind).isTrue()
    }

    @Test
    fun `disabling and reopening the toolbar preserves individual choices`() {
        val config = WebViewConfig(browserToolbarEnabled = true, toolbarShowFind = false, toolbarShowUrl = true,
            toolbarShowBack = false, showFloatingBackButton = true)
        val hidden = config.withBrowserToolbarEnabled(false)
        assertThat(hidden).isEqualTo(config.copy(browserToolbarEnabled = false))
        assertThat(hidden.withBrowserToolbarEnabled(true)).isEqualTo(config)
    }
}
