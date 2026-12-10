package com.webtoapp.core.engine

import android.content.Context
import com.webtoapp.core.webview.BrowserLinkHandoff
import com.webtoapp.core.webview.OAuthProviderHosts
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

internal object GeckoTappedLinkExtension {

    private const val LOCATION = "resource://android/assets/web_extensions/wta_tapped_links/"
    private const val ID = "wta-tapped-links@webtoapp"
    private const val NATIVE_APP = "wta_tapped_links"

    fun prepare(
        runtime: GeckoRuntime,
        session: GeckoSession,
        context: Context,
        allowNewWindow: Boolean,
        allowScriptTabs: Boolean,
        isCurrentSession: () -> Boolean
    ): GeckoResult<Boolean> {
        return runtime.webExtensionController.ensureBuiltIn(LOCATION, ID).map { extension ->
            if (extension == null || !isCurrentSession()) return@map false
            val browserContext = context.applicationContext
            val pageConfig = JSONObject()
                .put("newWindow", allowNewWindow)
                .put("scriptTabSchemes", JSONArray(if (allowScriptTabs) BrowserLinkHandoff.availableSchemes(browserContext) else emptyList()))
                .put("oauthHosts", JSONArray(OAuthProviderHosts.HOST_SUFFIXES))
                .toString()
            val messages = object : WebExtension.MessageDelegate {
                override fun onMessage(
                    nativeApp: String,
                    message: Any,
                    sender: WebExtension.MessageSender
                ): GeckoResult<Any> {
                    if (sender.session !== session || !sender.isTopLevel() || !isCurrentSession()) {
                        return GeckoResult.fromValue(false)
                    }
                    if (message == "config") return GeckoResult.fromValue(pageConfig)
                    val opened = message is String && BrowserLinkHandoff.canOpen(message, sender.url) &&
                        BrowserLinkHandoff.open(browserContext, message)
                    return GeckoResult.fromValue(opened)
                }
            }
            session.webExtensionController.setMessageDelegate(extension, messages, NATIVE_APP)
            true
        }
    }
}
