package com.webtoapp.core.webview

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import java.net.URISyntaxException

internal object ExternalAppNavigation {
    private const val TAG = "ExternalAppNavigation"
    private val blockedSchemes = setOf("javascript", "data", "file", "content", "about")
    private val webSchemes = blockedSchemes + setOf("http", "https", "blob")
    private val paymentSchemes = setOf(
        "alipay", "alipays", "weixin", "wechat", "mqq", "mqqapi", "mqqwpa",
        "taobao", "tmall", "jd", "openapp.jdmobile", "pinduoduo", "meituan",
        "imeituan", "eleme", "dianping", "sinaweibo", "weibo", "bilibili",
        "douyin", "snssdk", "bytedance", "upi", "super"
    )

    fun isAppLink(url: String): Boolean =
        Uri.parse(url).scheme?.lowercase()?.let { it !in webSchemes } == true

    fun isPaymentOrIntentLink(url: String): Boolean {
        val scheme = Uri.parse(url).scheme?.lowercase() ?: return false
        return scheme == "intent" || scheme in paymentSchemes
    }

    fun dispatch(
        context: Context,
        url: String,
        paymentSchemesEnabled: Boolean,
        allowLocalFileNavigation: Boolean = false,
        onLaunch: () -> Unit,
        onFallback: (String) -> Unit,
        onPaymentLinkHandled: () -> Unit = {}
    ): Boolean {
        val uri = Uri.parse(url).normalizeScheme()
        val scheme = uri.scheme ?: return false
        if (scheme == "http" || scheme == "https" || (scheme == "file" && allowLocalFileNavigation)) {
            return false
        }
        if (scheme in blockedSchemes) return true

        val intent = if (scheme == "intent") {
            try {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                    data?.let { setDataAndType(it.normalizeScheme(), type) }
                    hardenIntentSchemeIntent(this)
                }
            } catch (error: URISyntaxException) {
                AppLogger.w(TAG, "Invalid external intent URI")
                return true
            }
        } else {
            Intent(Intent.ACTION_VIEW, uri)
        }
        val targetScheme = intent.data?.scheme
        val isPayment = targetScheme in paymentSchemes
        if (targetScheme in blockedSchemes || (isPayment && !paymentSchemesEnabled)) return true

        val fallbackUrl = intent.getStringExtra("browser_fallback_url")
            ?.trim()
            ?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            AppLogger.w(TAG, "No activity handles external link scheme: $targetScheme")
            handleUnavailable(context, isPayment, fallbackUrl, onFallback, onPaymentLinkHandled)
            return true
        } catch (error: SecurityException) {
            AppLogger.w(TAG, "External activity denied the link scheme: $targetScheme")
            handleUnavailable(context, isPayment, fallbackUrl, onFallback, onPaymentLinkHandled)
            return true
        }
        if (scheme == "intent" || isPayment) onLaunch()
        if (isPayment) onPaymentLinkHandled()
        return true
    }

    fun hardenIntentSchemeIntent(intent: Intent) {
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
    }

    private fun handleUnavailable(
        context: Context,
        isPayment: Boolean,
        fallbackUrl: String?,
        onFallback: (String) -> Unit,
        onPaymentLinkHandled: () -> Unit
    ) {
        if (fallbackUrl != null) {
            onFallback(fallbackUrl)
        } else if (isPayment) {
            Toast.makeText(context, Strings.cannotOpenLink, Toast.LENGTH_SHORT).show()
            onPaymentLinkHandled()
        }
    }
}
