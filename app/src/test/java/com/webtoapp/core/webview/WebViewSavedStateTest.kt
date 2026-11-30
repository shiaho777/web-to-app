package com.webtoapp.core.webview

import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.WebBackForwardList
import android.webkit.WebHistoryItem
import android.webkit.WebView
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WebViewSavedStateTest {
    @Test
    fun restoresSmallHistoryAndAcceptsLegacyActivityBundles() {
        val view = StateWebView(2048)
        val saved = checkNotNull(WebViewRestoreGuard.captureState(view))
        val activityState = Bundle().apply {
            putBundle(WebViewRestoreGuard.ACTIVITY_STATE_KEY, saved)
        }

        assertThat(WebViewRestoreGuard.readActivityState(activityState)).isSameInstanceAs(saved)
        assertThat(WebViewRestoreGuard.readActivityState(saved)).isSameInstanceAs(saved)
        assertThat(WebViewRestoreGuard.restoreHistory(view, saved)?.currentItem?.url)
            .isEqualTo("https://example.com/article")
    }

    @Test
    fun restoresOnlyTheCurrentUrlWhenHistoryWouldExceedTheBinderBudget() {
        val view = StateWebView(1_500_000)
        val saved = checkNotNull(WebViewRestoreGuard.captureState(view))

        assertThat(saved.containsKey("history")).isFalse()
        assertThat(WebViewRestoreGuard.restoreHistory(view, saved)).isNull()
        assertThat(WebViewRestoreGuard.fallbackUrl(saved)).isEqualTo("https://example.com/article")
    }

    @Test
    fun leavesNoOversizedOrInvalidFallback() {
        val view = StateWebView(1_500_000, "about:blank")
        assertThat(WebViewRestoreGuard.captureState(view)).isNull()
    }

    private class StateWebView(private val bytes: Int, private val savedUrl: String = "https://example.com/article") :
        WebView(RuntimeEnvironment.getApplication()) {
        private val entry = object : WebHistoryItem() {
            override fun getUrl(): String = savedUrl
            override fun getOriginalUrl(): String = savedUrl
            override fun getTitle(): String = "Article"
            override fun getFavicon(): Bitmap? = null
            override fun clone(): WebHistoryItem = this
        }
        private val history = object : WebBackForwardList() {
            override fun getCurrentIndex(): Int = 0
            override fun getCurrentItem(): WebHistoryItem = entry
            override fun getItemAtIndex(index: Int): WebHistoryItem = entry
            override fun getSize(): Int = 1
            override fun clone(): WebBackForwardList = this
        }

        override fun saveState(outState: Bundle): WebBackForwardList {
            outState.putByteArray("history", ByteArray(bytes))
            return history
        }

        override fun restoreState(inState: Bundle): WebBackForwardList? =
            if (inState.containsKey("history")) history else null
    }
}
