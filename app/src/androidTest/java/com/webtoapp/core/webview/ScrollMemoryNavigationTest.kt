package com.webtoapp.core.webview

import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrollMemoryNavigationTest {
    @Test
    fun sameTabCallbackKeepsItsStateAndCompletesReplacementWithoutInterference() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val completed = CountDownLatch(1)
        var result = ""
        var browser: WebView? = null
        try {
            instrumentation.runOnMainSync {
                val view = WebView(instrumentation.targetContext)
                browser = view
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                view.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                        val html = when (request.url.path) {
                            "/start" -> """
                                sessionStorage.setItem("flow", "started");
                                location.assign("https://auth.example.test:22222/login");
                            """
                            "/login" -> """location.replace("https://dashboard.example.test:11111/callback?code=test&state=state");"""
                            "/callback" -> """
                                history.replaceState({route:"callback"}, "");
                                ${ScrollMemoryScript.INSTALL}
                                if (window.navigation) {
                                    navigation.addEventListener("navigate", function(event) {
                                        if (!event.destination.sameDocument) {
                                            event.signal.addEventListener("abort", function() {
                                                sessionStorage.setItem("flow", "aborted");
                                            });
                                        }
                                    });
                                }
                                document.dispatchEvent(new Event("click"));
                                window.dispatchEvent(new Event("scroll"));
                                if (Object.keys(history.state).join() !== "route") sessionStorage.setItem("flow", "changed");
                                setTimeout(function(){ location.replace("/done"); }, 10);
                            """
                            "/done" -> """
                                var leaked = Object.keys(sessionStorage).some(function(key){ return key.includes("code=test"); });
                                console.log("navigation-result=" + sessionStorage.getItem("flow") + "," + leaked);
                            """
                            else -> ""
                        }
                        return WebResourceResponse("text/html", "UTF-8", "<!doctype html><script>$html</script>".byteInputStream())
                    }
                }
                view.webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        if (!message.message().startsWith("navigation-result=")) return false
                        result = message.message().substringAfter('=')
                        completed.countDown()
                        return true
                    }
                }
                view.loadUrl("https://dashboard.example.test:11111/start")
            }
            assertTrue("Callback did not reach its destination", completed.await(15, TimeUnit.SECONDS))
            assertEquals("started,false", result)
        } finally {
            instrumentation.runOnMainSync { browser?.destroy() }
        }
    }
}
