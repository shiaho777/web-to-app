package com.webtoapp.core.webview

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WebViewPaymentNavigationTest {
    private val context = RecordingContext(ApplicationProvider.getApplicationContext())
    private val reportedLaunches = mutableListOf<Pair<String, String?>>()
    private val callbacks = object : WebViewCallbacks {
        override fun onPageStarted(url: String?) {}
        override fun onPageFinished(url: String?) {}
        override fun onProgressChanged(progress: Int) {}
        override fun onTitleChanged(title: String?) {}
        override fun onIconReceived(icon: Bitmap?) {}
        override fun onError(errorCode: Int, description: String) {}
        override fun onSslError(error: String) {}
        override fun onExternalLink(url: String) {}
        override fun onShowCustomView(view: android.view.View?, callback: WebChromeClient.CustomViewCallback?) {}
        override fun onHideCustomView() {}
        override fun onGeolocationPermission(origin: String?, callback: GeolocationPermissions.Callback?) {}
        override fun onPermissionRequest(request: PermissionRequest?) {}
        override fun onShowFileChooser(
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: WebChromeClient.FileChooserParams?
        ) = false
        override fun onDownloadStart(
            url: String, userAgent: String, contentDisposition: String, mimeType: String,
            contentLength: Long, referrer: String?
        ) {}
        override fun onExternalAppLaunch(url: String, sourceUrl: String?) {
            reportedLaunches += url to sourceUrl
        }
    }

    @Test
    fun `same window hands the original UPI link to Android`() {
        withWebView { webView ->
            val url = "upi://pay?pa=example%40bank&tn=test%20checkout"
            assertThat(webView.webViewClient.shouldOverrideUrlLoading(webView, request(url))).isTrue()
            assertThat(context.started.single().action).isEqualTo(Intent.ACTION_VIEW)
            assertThat(context.started.single().dataString).isEqualTo(url)
            assertThat(reportedLaunches).containsExactly(url to checkoutUrl)
        }
    }

    @Test
    fun `new window hands Super Money to Android and preserves checkout`() {
        withWebView { opener ->
            val url = "super://pay?pa=example%40bank&tn=test%20checkout"
            val popup = openNewWindow(opener)

            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(url))).isTrue()
            assertThat(context.started.single().dataString).isEqualTo(url)
            assertThat(opener.url).isEqualTo(checkoutUrl)
            assertThat(reportedLaunches).containsExactly(url to checkoutUrl)
        }
    }

    @Test
    fun `new window with no payment app keeps checkout and reports the failure`() {
        context.hasHandler = false
        withWebView { opener ->
            val popup = openNewWindow(opener)
            val url = "super://pay?pa=example%40bank"

            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(url))).isTrue()
            assertThat(context.started.single().dataString).isEqualTo(url)
            assertThat(opener.url).isEqualTo(checkoutUrl)
            assertThat(reportedLaunches).isEmpty()
            assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(Strings.cannotOpenLink)
        }
    }

    @Test
    fun `the payment switch blocks direct and intent wrapped payments`() {
        withWebView(WebViewConfig(enablePaymentSchemes = false)) { opener ->
            val direct = "upi://pay?pa=example%40bank"
            assertThat(opener.webViewClient.shouldOverrideUrlLoading(opener, request(direct))).isTrue()
            val popup = openNewWindow(opener)
            val wrapped = "intent://pay?pa=example%40bank#Intent;scheme=super;end"
            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(wrapped))).isTrue()
            assertThat(context.started).isEmpty()
            assertThat(reportedLaunches).isEmpty()
            assertThat(opener.url).isEqualTo(checkoutUrl)
        }
    }

    @Test
    fun `an unavailable payment intent uses its web fallback`() {
        context.hasHandler = false
        withWebView { opener ->
            val popup = openNewWindow(opener)
            val url = "intent://pay#Intent;scheme=super;S.browser_fallback_url=https%3A%2F%2Fexample.test%2Ffallback;end"

            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(url))).isTrue()
            assertThat(context.started.single().dataString).isEqualTo("super://pay")
            assertThat(opener.url).isEqualTo("https://example.test/fallback")
            assertThat(reportedLaunches).isEmpty()
        }
    }

    @Test
    fun `script popup closes after sending payment to Android`() {
        withScriptPopup { opener, popup, dialog, activityContext ->
            val url = "super://pay?pa=example%40bank"
            popup.loadUrl(url)
            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(url))).isTrue()
            assertThat(activityContext.started.single().dataString).isEqualTo(url)
            assertThat(dialog.isShowing).isFalse()
            assertThat(opener.url).isEqualTo(checkoutUrl)
            assertThat(reportedLaunches).containsExactly(url to checkoutUrl)
        }
    }

    @Test
    fun `script popup closes with an error when no payment app is available`() {
        withScriptPopup { opener, popup, dialog, activityContext ->
            activityContext.hasHandler = false
            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request("upi://pay"))).isTrue()
            assertThat(dialog.isShowing).isFalse()
            assertThat(opener.url).isEqualTo(checkoutUrl)
            assertThat(reportedLaunches).isEmpty()
            assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(Strings.cannotOpenLink)
        }
    }

    @Test
    fun `script popup keeps its loaded page when launching a payment app`() {
        withScriptPopup { _, popup, dialog, activityContext ->
            popup.loadUrl(checkoutUrl)
            popup.webViewClient.onPageCommitVisible(popup, checkoutUrl)
            val url = "upi://pay"
            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(url))).isTrue()
            assertThat(activityContext.started.single().dataString).isEqualTo(url)
            assertThat(dialog.isShowing).isTrue()
            assertThat(popup.url).isEqualTo(checkoutUrl)
        }
    }

    @Test
    fun `script popup stays open for the web fallback`() {
        withScriptPopup { _, popup, dialog, activityContext ->
            activityContext.hasHandler = false
            val url = "intent://pay#Intent;scheme=super;S.browser_fallback_url=https%3A%2F%2Fexample.test%2Ffallback;end"
            assertThat(popup.webViewClient.shouldOverrideUrlLoading(popup, request(url))).isTrue()
            assertThat(dialog.isShowing).isTrue()
            assertThat(popup.url).isEqualTo("https://example.test/fallback")
        }
    }

    private fun withScriptPopup(check: (WebView, WebView, Dialog, RecordingContext) -> Unit) {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activityContext = RecordingContext(controller.get())
        try {
            withWebView(webViewContext = activityContext) { opener ->
                val popup = openNewWindow(opener)
                val dialog = checkNotNull(ShadowDialog.getLatestDialog())
                try {
                    assertThat(dialog.isShowing).isTrue()
                    check(opener, popup, dialog, activityContext)
                } finally {
                    dialog.dismiss()
                }
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun withWebView(
        config: WebViewConfig = WebViewConfig(),
        webViewContext: Context = context,
        check: (WebView) -> Unit
    ) {
        val manager = WebViewManager(webViewContext, AdBlocker())
        val webView = WebView(webViewContext)
        manager.configureWebView(webView, config, callbacks, pluginsEnabled = false)
        webView.loadUrl(checkoutUrl)
        try {
            check(webView)
        } finally {
            manager.destroyWebView(webView)
        }
    }

    private fun openNewWindow(opener: WebView): WebView {
        val transport = opener.WebViewTransport()
        val message = Handler(Looper.getMainLooper()).obtainMessage(0, transport)
        assertThat(opener.webChromeClient?.onCreateWindow(opener, false, true, message)).isTrue()
        return checkNotNull(transport.webView)
    }

    private fun request(url: String) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = true
        override fun isRedirect() = false
        override fun hasGesture() = true
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    private class RecordingContext(base: Context) : ContextWrapper(base) {
        val started = mutableListOf<Intent>()
        var hasHandler = true

        override fun startActivity(intent: Intent) {
            started += intent
            if (!hasHandler) throw ActivityNotFoundException()
        }
    }

    private companion object {
        const val checkoutUrl = "https://example.test/checkout"
    }
}
