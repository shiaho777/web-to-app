package com.webtoapp.core.webview

import android.app.Activity
import android.net.Uri
import android.webkit.WebView
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.DnsConfig
import com.webtoapp.data.model.HostMappingEntry
import com.webtoapp.data.model.WebViewConfig
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = WebViewUnitTestApplication::class)
class LocalProxyHostsTest {
    private val mapping = LocalHttpHostMappingBridge
    private val socks = LocalHttpToSocksBridge

    @After
    fun stop() {
        mapping.stop()
        socks.stop()
        LegacyProxyFetchBridge.clear()
        TlsMitmBridge.setHostAllowlistEnforcement(true)
    }

    @Test
    fun dohRegistersWebViewRequestsWithoutTlsAndRevokesClosedTabs() {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            val activity = controller.get()
            val manager = WebViewManager(activity, null)
            val config = WebViewConfig(
                dnsMode = "DOH",
                dnsConfig = DnsConfig(provider = "custom", customDohUrl = "https://resolver.test/dns-query")
            )
            fun tab() = WebView(activity).also {
                manager.configureWebView(it, config, NoopWebViewCallbacks, pluginsEnabled = false)
                LegacyProxyFetchBridge.clear()
            }
            try {
                val one = tab()
                val port = mapping.getListenPort()
                assertThat(port).isGreaterThan(0)
                assertThat(TlsMitmBridge.isRunning()).isFalse()
                one.webViewClient.shouldInterceptRequest(one, FakeWebResourceRequest("https://CDN.example.test/app.js"))
                assertThat(mapping.requestedHosts.allows("cdn.example.test")).isTrue()
                assertThat(mapping.requestedHosts.allows("example.test")).isFalse()
                val two = tab()
                assertThat(mapping.getListenPort()).isEqualTo(port)
                val redirect = FakeWebResourceRequest("https://login.test/", isMainFrame = true, redirect = true)
                assertThat(two.webViewClient.shouldOverrideUrlLoading(two, redirect)).isFalse()
                assertThat(mapping.requestedHosts.allows("login.test")).isTrue()
                assertThat(mapping.requestedHosts.allows("cdn.example.test")).isTrue()
                manager.destroyWebView(one)
                assertThat(mapping.requestedHosts.allows("cdn.example.test")).isFalse()
                assertThat(mapping.requestedHosts.allows("login.test")).isTrue()
            } finally {
                manager.destroyAll()
            }
        }
    }

    @Test
    fun onlyLiveHttpRequestsGrantAccessToTheirOwnBridge() {
        val clients = LocalProxyHosts()
        val one = WebViewProxyRequests(clients.attach(), false)
        val two = WebViewProxyRequests(clients.attach(), false)
        one.record(Uri.parse("file://files.test/a"))
        one.record(Uri.parse("data:text/plain,hi"))
        one.record(Uri.parse("http://[::1]:8080/"))
        assertThat(clients.allows("files.test")).isFalse()
        assertThat(clients.allows("::1")).isTrue()
        assertThat(socks.requestedHosts.allows("::1")).isFalse()
        two.record(Uri.parse("https://[::1]/"))
        one.close()
        assertThat(clients.allows("[::1]")).isTrue()
        clients.clear()
        two.record(Uri.parse("https://late.test/"))
        assertThat(clients.allows("::1")).isFalse()
        assertThat(clients.allows("late.test")).isFalse()
    }

    @Test
    fun explicitMappingsAndObservedUnmappedHostsCanConnectButUnknownHostsCannot() {
        val config = LocalHttpHostMappingBridge.Config(listOf(HostMappingEntry("mapped.test", "127.0.0.1")))
        val port = mapping.start(config, null)
        val requests = WebViewProxyRequests(mapping.requestedHosts.attach(), false)
        TlsMitmBridge.setHostAllowlistEnforcement(false)
        ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { destination ->
            val target = "127.0.0.1:${destination.localPort}"
            assertThat(status(port, "CONNECT mapped.test:${destination.localPort}")).isEqualTo(200)
            assertThat(status(port, "CONNECT $target")).isEqualTo(403)
            assertThat(status(port, "GET http://$target/index.js")).isEqualTo(403)
            requests.record(Uri.parse("https://$target/"))
            assertThat(status(port, "CONNECT $target")).isEqualTo(200)
            mapping.stop()
            val restarted = mapping.start(config, null)
            requests.record(Uri.parse("https://$target/"))
            assertThat(status(restarted, "CONNECT $target")).isEqualTo(403)
        }
    }

    @Test
    fun socksForwardsOnlyObservedHostsIncludingRemoteDnsNames() {
        val upstream = MockSocks5Server(MockSocks5Server.AuthMode.NONE, 0)
        upstream.start()
        try {
            val port = socks.start(LocalHttpToSocksBridge.Upstream("127.0.0.1", upstream.port))
            val requests = WebViewProxyRequests(socks.requestedHosts.attach(), false)
            assertThat(status(port, "CONNECT cdn.test:443")).isEqualTo(403)
            assertThat(status(port, "GET http://cdn.test/app.js")).isEqualTo(403)
            requests.record(Uri.parse("https://cdn.test/app.js"))
            assertThat(status(port, "CONNECT cdn.test:443")).isEqualTo(200)
            assertThat(upstream.awaitCapture()?.targetHost).isEqualTo("cdn.test")
            requests.close()
            assertThat(status(port, "CONNECT cdn.test:443")).isEqualTo(403)
        } finally {
            upstream.stop()
        }
    }

    private fun status(port: Int, request: String): Int =
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 4000
            socket.getOutputStream().write("$request HTTP/1.1\r\n\r\n".toByteArray())
            socket.getInputStream().bufferedReader().readLine().split(' ')[1].toInt()
        }
}
