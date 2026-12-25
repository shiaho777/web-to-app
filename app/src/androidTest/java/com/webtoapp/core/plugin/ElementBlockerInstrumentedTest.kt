package com.webtoapp.core.plugin

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ElementBlockerInstrumentedTest {
    @Test
    fun pickerRecoversOnTheSameTrustedTypesPageAndBlocksOnlyTheSelectedElement() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val script = context.assets.open("plugins/builtin-element-blocker/plugin.html")
            .bufferedReader().use { extractPageJs(it.readText()) }
        val loaded = CountDownLatch(1)
        val result = ArrayBlockingQueue<String>(1)
        lateinit var page: WebView
        instrumentation.runOnMainSync {
            page = WebView(context)
            page.settings.javaScriptEnabled = true
            page.settings.domStorageEnabled = true
            page.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) = loaded.countDown()
            }
            page.loadDataWithBaseURL(
                "https://picker.invalid/",
                """
                    <!doctype html>
                    <meta http-equiv="Content-Security-Policy" content="require-trusted-types-for 'script'">
                    <style>button { display:none!important }</style>
                    <body style="cursor:help"><div id="target">Hide</div><div id="other">Keep</div></body>
                """.trimIndent(),
                "text/html", "UTF-8", null
            )
        }
        try {
            assertTrue(loaded.await(10, TimeUnit.SECONDS))
            val probe = """
                (() => {
                  const storageKey = 'wta_blocked_elements'
                  localStorage.removeItem(storageKey)
                  let receive, notice, attempts = 0
                  const hcj = {
                    lang: 'en', toast() {},
                    panel: {
                      onMessage(fn) { receive = fn },
                      send(m) { notice = m.notice },
                      close() { if (++attempts === 1) throw Error('interrupted') }
                    }
                  }
                  const pick = () => receive({cmd: 'pick', arg: {confirmBlock: 'Block'}})
                  const host = () => document.getElementById('wta-picker-host')
                  try {
                    $script
                    try { pick() } catch (e) { if (e.message !== 'interrupted') throw e }
                    if (notice !== 'failed' || host() || document.body.style.cursor !== 'help') return 'rollback'
                    pick()
                    const root = host().shadowRoot
                    const block = root.getElementById('wta-picker-block')
                    if (!block.disabled || getComputedStyle(block).display === 'none') return 'toolbar'
                    root.getElementById('wta-picker-min').click()
                    if (!block.disabled) return 'picked toolbar'
                    root.getElementById('wta-picker-chip').click()
                    const target = document.getElementById('target')
                    target.click()
                    if (block.disabled || root.getElementById('wta-picker-info').textContent !== '#target') return 'selection'
                    block.click()
                    if (getComputedStyle(target).display !== 'none') return 'block'
                    if (getComputedStyle(document.getElementById('other')).display === 'none') return 'other'
                    if (localStorage.getItem(storageKey) !== '["#target"]') return 'persistence'
                    if (host() || document.body.style.cursor !== 'help') return 'cleanup'
                    return 'ok'
                  } catch (e) {
                    return String(e)
                  } finally {
                    localStorage.removeItem(storageKey)
                  }
                })()
            """.trimIndent()
            instrumentation.runOnMainSync { page.evaluateJavascript(probe) { result.offer(it) } }
            assertEquals("\"ok\"", result.poll(10, TimeUnit.SECONDS))
        } finally {
            instrumentation.runOnMainSync { page.destroy() }
        }
    }
}
