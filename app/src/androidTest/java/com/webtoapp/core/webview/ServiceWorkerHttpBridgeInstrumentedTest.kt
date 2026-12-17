package com.webtoapp.core.webview

import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ServiceWorkerHttpBridgeInstrumentedTest {
    @Test
    fun workerControllingAllLocalReadsCannotReplaceFetchOrXhrBodies() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val site = LocalHttpServer(context)
        val directory = File(context.cacheDir, "bridge-${UUID.randomUUID()}")
        val scope = CoroutineScope(Dispatchers.Main)
        var view: WebView? = null
        val completed = CountDownLatch(1)
        var outcome = ""
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { api ->
            try {
                assertTrue(directory.mkdir())
                File(directory, "sw.js").writeText(WORKER)
                File(directory, "index.html").writeText(page(api.localPort))
                val origin = site.start(directory)
                instrumentation.runOnMainSync {
                    val browser = WebView(context)
                    view = browser
                    browser.settings.javaScriptEnabled = true
                    browser.settings.domStorageEnabled = true
                    browser.addJavascriptInterface(
                        PrivateNetworkNativeBridgeAdapter(context, scope, { browser }, corsBypass = true),
                        "NativeBridge"
                    )
                    browser.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            WebViewStreamRoutes.onPageStarted(view, url)
                        }

                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                            WebViewStreamRoutes.intercept(view, request)
                    }
                    browser.webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                            if (!message.message().startsWith("bridge-result=")) return false
                            outcome = message.message().substringAfter('=')
                            completed.countDown()
                            return true
                        }
                    }
                    browser.loadUrl("$origin/index.html")
                }
                api.soTimeout = 15000
                for (path in listOf("fetch", "xhr")) {
                    api.accept().use { client ->
                        client.soTimeout = 5000
                        val request = client.getInputStream().bufferedReader()
                        assertEquals("POST /$path HTTP/1.1", request.readLine())
                        val headers = generateSequence { request.readLine()?.takeIf(String::isNotEmpty) }.toList()
                        assertTrue(headers.any { it.equals("X-WebToApp-Private-Network-Bridge: 1", ignoreCase = true) })
                        val reply = """{"reply":"$path"}"""
                        client.getOutputStream().write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                                "Content-Length: ${reply.length}\r\nConnection: close\r\n\r\n$reply").toByteArray()
                        )
                    }
                }
                assertTrue("No response from WebView", completed.await(15, TimeUnit.SECONDS))
                assertEquals("offline,fetch,xhr", outcome)
            } finally {
                instrumentation.runOnMainSync {
                    view?.let {
                        WebViewStreamRoutes.destroy(it)
                        it.destroy()
                    }
                    scope.cancel()
                }
                site.stop()
                directory.deleteRecursively()
            }
        }
    }

    private fun page(port: Int) = """
        <!doctype html><script>
        window.__wta_private_network_scope__ = 'CORS_BYPASS';
        ${PrivateNetworkApiBridgeScriptHolder.SCRIPT}
        (async function() {
            const registration = await navigator.serviceWorker.register('/sw.js');
            try {
                await navigator.serviceWorker.ready;
                if (!navigator.serviceWorker.controller) {
                    await new Promise(resolve => navigator.serviceWorker.addEventListener('controllerchange', resolve, {once:true}));
                }
                const offline = await (await fetch('/probe')).text();
                const url = 'http://127.0.0.1:$port/';
                const first = await fetch(url+'fetch', {method:'POST'});
                const second = await new Promise((resolve,reject) => {
                    const xhr = new XMLHttpRequest();
                    xhr.open('POST', url+'xhr');
                    xhr.responseType = 'json';
                    xhr.onload = () => resolve(xhr.response);
                    xhr.onerror = reject;
                    xhr.send();
                });
                return [offline, (await first.json()).reply, second.reply].join(',');
            } finally {
                await registration.unregister();
            }
        })().then(result => console.log('bridge-result='+result), error => console.log('bridge-result='+error));
        </script>
    """

    private companion object {
        const val WORKER = """
            self.addEventListener('activate', event => event.waitUntil(self.clients.claim()));
            self.addEventListener('fetch', event => {
                if (event.request.method === 'GET' && new URL(event.request.url).origin === location.origin) {
                    event.respondWith(new Response('offline'));
                }
            });
        """
    }
}
