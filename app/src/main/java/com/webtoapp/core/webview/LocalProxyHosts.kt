package com.webtoapp.core.webview

import android.net.Uri
import com.webtoapp.core.logging.AppLogger
import java.net.Socket
import java.util.Locale
import java.util.WeakHashMap

internal class LocalProxyHosts {
    private val clients = WeakHashMap<Client, MutableSet<String>>()

    inner class Client internal constructor() {
        fun record(host: String) {
            synchronized(clients) {
                clients[this]?.add(normalize(host))
            }
        }

        fun close() {
            synchronized(clients) {
                clients.remove(this)
            }
        }
    }

    fun attach(): Client = synchronized(clients) {
        Client().also { clients[it] = mutableSetOf() }
    }

    fun allows(host: String): Boolean {
        val name = normalize(host)
        return name.isNotEmpty() && synchronized(clients) { clients.values.any { name in it } }
    }

    fun allowsConnection(host: String, socket: Socket): Boolean {
        if (allows(host)) return true
        if (host.isBlank() || synchronized(clients) { clients.isEmpty() }) return false
        return LocalProxyPeer.owns(socket)
    }

    fun clear() = synchronized(clients) { clients.clear() }

    private fun normalize(host: String) = host.trim().removeSurrounding("[", "]").lowercase(Locale.ROOT)
}

internal class WebViewProxyRequests(
    private val client: LocalProxyHosts.Client?,
    private val tls: Boolean
) {
    fun record(uri: Uri?) {
        if (client == null && !tls) return
        if (uri == null || !(uri.scheme.equals("http", true) || uri.scheme.equals("https", true))) return
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return
        client?.record(host)
        if (tls && TlsMitmBridge.isRunning()) TlsMitmBridge.allowHost(host)
    }

    fun close() {
        client?.close()
    }
}

private object LocalProxyPeer {
    private val available = try {
        System.loadLibrary("sys_optimizer")
        true
    } catch (error: UnsatisfiedLinkError) {
        AppLogger.w("LocalProxyPeer", "Cannot verify in-process redirects: ${error.message}")
        false
    }

    fun owns(socket: Socket): Boolean =
        available && socket.inetAddress.hostAddress == "127.0.0.1" &&
            socket.localAddress.hostAddress == "127.0.0.1" &&
            ownsConnection(socket.port, socket.localPort)

    private external fun ownsConnection(clientPort: Int, proxyPort: Int): Boolean
}
