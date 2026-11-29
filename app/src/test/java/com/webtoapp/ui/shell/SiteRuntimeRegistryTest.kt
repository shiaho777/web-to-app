package com.webtoapp.ui.shell

import android.webkit.WebView
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.BrowserSurface
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SiteRuntimeRegistryTest {
    @Test
    fun retiredTabsCannotBePublishedAsCurrent() {
        val registry = SiteRuntimeRegistry()
        val first = WebView(RuntimeEnvironment.getApplication())
        val second = WebView(RuntimeEnvironment.getApplication())
        val firstSurface = BrowserSurface.fromWebView(first)
        val secondSurface = BrowserSurface.fromWebView(second)
        registry.webViews["first"] = first
        registry.surfaces["first"] = firstSurface
        registry.webViews["second"] = second
        registry.surfaces["second"] = secondSurface

        registry.removeWebView("first", first)
        val views = mutableListOf<WebView>()
        val surfaces = mutableListOf<BrowserSurface>()
        registry.pushCurrent("first", { views += it }, { surfaces += it })
        registry.pushCurrent("second", { views += it }, { surfaces += it })

        assertThat(views).containsExactly(second)
        assertThat(surfaces).containsExactly(secondSurface)
        registry.removeWebView("second", second)
        assertThat(registry.webViews).isEmpty()
        assertThat(registry.surfaces).isEmpty()
    }

    @Test
    fun delayedExitDoesNotRemoveTheReplacement() {
        val registry = SiteRuntimeRegistry()
        val retired = WebView(RuntimeEnvironment.getApplication())
        val replacement = WebView(RuntimeEnvironment.getApplication())
        val replacementSurface = BrowserSurface.fromWebView(replacement)
        registry.webViews["site"] = replacement
        registry.surfaces["site"] = replacementSurface

        registry.removeWebView("site", retired)

        assertThat(registry.webViews["site"]).isSameInstanceAs(replacement)
        assertThat(registry.surfaces["site"]).isSameInstanceAs(replacementSurface)
    }
}
