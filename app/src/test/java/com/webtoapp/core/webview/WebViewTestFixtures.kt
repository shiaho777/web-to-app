package com.webtoapp.core.webview

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.File

internal class WebViewUnitTestApplication : Application()

internal class FakeWebResourceRequest(
    private val rawUrl: String,
    private val isMainFrame: Boolean = false,
    private val methodValue: String = "GET",
    private val headers: Map<String, String> = emptyMap(),
    private val hasUserGesture: Boolean = true,
    private val redirect: Boolean = false
) : WebResourceRequest {
    override fun getUrl(): Uri = Uri.parse(rawUrl)

    override fun isForMainFrame(): Boolean = isMainFrame

    override fun isRedirect(): Boolean = redirect

    override fun hasGesture(): Boolean = hasUserGesture

    override fun getMethod(): String = methodValue

    override fun getRequestHeaders(): MutableMap<String, String> = headers.toMutableMap()
}

internal fun WebResourceResponse.readBodyText(): String {
    return data?.bufferedReader()?.use { it.readText() }.orEmpty()
}

internal fun File.asLocalhostResourceUrl(): String {
    return "https://localhost/__local__/${absolutePath.replace('\\', '/')}"
}

internal object NoopWebViewCallbacks : WebViewCallbacks {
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
    ): Boolean = false

    override fun onDownloadStart(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        contentLength: Long,
        referrer: String?
    ) {}
}
