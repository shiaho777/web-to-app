package com.webtoapp.core.webview

import android.app.Activity
import android.os.Looper
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.errorpage.ErrorPageConfig
import com.webtoapp.data.model.FailoverTriggers
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = WebViewUnitTestApplication::class)
class HttpLoginNavigationTest {
    private val errors = mutableListOf<Int>()
    private val callbacks = object : WebViewCallbacks by NoopWebViewCallbacks {
        override fun onError(errorCode: Int, description: String) {
            errors += errorCode
        }
    }

    private fun withPage(config: WebViewConfig = WebViewConfig(), verify: (WebView) -> Unit) {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            val activity = controller.get()
            val view = WebView(activity)
            val manager = WebViewManager(activity, AdBlocker())
            activity.setContentView(view)
            manager.configureWebView(view, config, callbacks, pluginsEnabled = false)
            try {
                verify(view)
            } finally {
                manager.destroyWebView(view)
            }
        }
    }

    private fun WebView.forbidden(url: String, method: String = "GET", headers: Map<String, String> = emptyMap()) {
        webViewClient.onReceivedHttpError(
            this,
            FakeWebResourceRequest(url, isMainFrame = true, methodValue = method),
            WebResourceResponse("text/html", "UTF-8", 403, "Forbidden", headers, null)
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun assertOriginalPage(view: WebView) {
        assertThat(shadowOf(view).lastLoadedUrl).isNull()
        assertThat(shadowOf(view).lastLoadDataWithBaseURL).isNull()
        assertThat(errors).isEmpty()
    }

    @Test
    fun loginTakesPriorityOverFailoverAndErrorPages() {
        val config = WebViewConfig(
            failoverEnabled = true,
            failoverUrls = listOf("https://backup.test/"),
            failoverTriggers = FailoverTriggers(http4xx = true)
        )
        withPage(config) { view ->
            view.forbidden("https://router.test:11111/cgi-bin/luci/admin/quickstart/")
            view.forbidden("https://router.test/proxy", "POST", mapOf("X-LuCI-Login-Required" to "yes"))
            assertOriginalPage(view)
            view.forbidden("https://router.test/private")
            assertThat(shadowOf(view).lastLoadedUrl).isEqualTo(config.failoverUrls.single())
        }
    }

    @Test
    fun disabledErrorUiLeavesTheFirstResponseAlone() {
        withPage(WebViewConfig(errorPageConfig = ErrorPageConfig(showHttp4xxErrorUi = false))) { view ->
            view.forbidden("https://example.test/private")
            assertOriginalPage(view)
        }
    }

    @Test
    fun loginDoesNotConsumeOrdinaryRetryForTheSameUrl() {
        withPage { view ->
            val url = "https://router.test/proxy"
            view.forbidden(url, headers = mapOf("X-LuCI-Login-Required" to "yes"))
            assertOriginalPage(view)
            view.forbidden(url)
            assertThat(shadowOf(view).lastLoadedUrl).isEqualTo(url)
            assertThat(errors).isEmpty()
            view.forbidden(url)
            assertThat(shadowOf(view).lastLoadDataWithBaseURL).isNotNull()
            assertThat(errors).containsExactly(403)
        }
    }
}
