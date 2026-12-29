package com.webtoapp.core.engine

import com.webtoapp.core.webview.LocalHttpToSocksBridge
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.resolvedNetworkSettings

data class ProxyConfig(
    val mode: String = "NONE",
    val host: String = "",
    val port: Int = 0,
    val type: String = "HTTP",
    val pacUrl: String = "",
    val username: String = "",
    val password: String = "",
    val bypassRules: List<String> = emptyList()
) {
    override fun toString() = "ProxyConfig(mode=$mode, type=$type)"

    fun forBrowser(): ProxyConfig {
        if (mode != "STATIC" || type == "HTTP" && username.isBlank()) {
            LocalHttpToSocksBridge.stop()
            return this
        }
        val port = LocalHttpToSocksBridge.start(
            LocalHttpToSocksBridge.Upstream(host, this.port, username, password, type)
        )
        check(port > 0) { "Could not bind local project proxy" }
        return ProxyConfig(mode = "STATIC", host = "127.0.0.1", port = port, bypassRules = bypassRules)
    }

    companion object {
        fun from(web: WebViewConfig): ProxyConfig {
            val config = web.resolvedNetworkSettings()
            return ProxyConfig(
                mode = config.proxyMode,
                host = config.proxyHost,
                port = config.proxyPort,
                type = config.proxyType,
                pacUrl = config.pacUrl,
                username = config.proxyUsername,
                password = config.proxyPassword,
                bypassRules = config.proxyBypassRules
            )
        }
    }
}
