package com.webtoapp.core.engine

import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

internal object GeckoTextZoomExtension {

    private const val LOCATION = "resource://android/assets/web_extensions/wta_text_zoom/"
    private const val ID = "wta-text-zoom@webtoapp"
    private const val NATIVE_APP = "wta_text_zoom"

    fun prepare(
        runtime: GeckoRuntime,
        session: GeckoSession,
        percent: Int,
        isCurrentSession: () -> Boolean
    ): GeckoResult<Boolean> =
        runtime.webExtensionController.ensureBuiltIn(LOCATION, ID).map { extension ->
            if (extension == null || !isCurrentSession()) return@map false
            val messages = object : WebExtension.MessageDelegate {
                override fun onMessage(
                    nativeApp: String,
                    message: Any,
                    sender: WebExtension.MessageSender
                ): GeckoResult<Any> {
                    val allowed = sender.session === session && sender.isTopLevel() &&
                        message == "get" && isCurrentSession()
                    return GeckoResult.fromValue(if (allowed) percent else false)
                }
            }
            session.webExtensionController.setMessageDelegate(extension, messages, NATIVE_APP)
            true
        }
}
