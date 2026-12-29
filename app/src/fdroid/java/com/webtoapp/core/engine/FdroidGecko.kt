package com.webtoapp.core.engine

import android.content.Context
import com.webtoapp.core.plugin.PluginSession
import com.webtoapp.data.model.DnsConfig

abstract class GeckoViewEngine : BrowserEngine {
    internal var projectIdentity: com.webtoapp.core.kernel.ProjectBrowserIdentity? = null
    internal var identityDevice: com.webtoapp.core.appearance.DeviceDisguiseConfig? = null
    internal var offlineOwner: String = "default"
    internal var loginScope: LoginScope? = null
    abstract var appOriginUrl: String

    abstract fun setDisplayVisible(visible: Boolean, collapseSurface: Boolean = false)

    abstract fun setPluginPayloads(
        payloads: List<PluginSession.Resolved>,
        enabled: Boolean,
        allowEmpty: Boolean = false
    )

    abstract fun findInPage(text: String, forward: Boolean?, onResult: (Int, Int) -> Unit)

    abstract fun clearFindMatches()

    companion object {
        fun hasLiveRuntime(): Boolean = false
        fun clearStoredDataHoldingNavigation() = Unit
        fun setTlsMitmActive(active: Boolean) = Unit
        fun applyAntiCapture(active: Boolean) = Unit
        fun applyAutoplayPolicy(allowed: Boolean) = Unit
        fun applyOverscrollEffect(enabled: Boolean) = Unit
        fun applyEnterpriseRootsEnabled(enabled: Boolean) = Unit
        fun applyDnsConfig(config: DnsConfig) = Unit
        fun applyProxyConfig(config: ProxyConfig) = Unit
    }
}

class GeckoMediaSessionAdapter(context: Context, engine: GeckoViewEngine) {
    init {
        error("GeckoView is unavailable in this distribution")
    }

    fun setPlaybackActiveListener(listener: ((Boolean) -> Unit)?) = Unit

    fun release() = Unit
}

internal fun createGeckoEngine(context: Context): BrowserEngine =
    error("GeckoView is unavailable in this distribution")
