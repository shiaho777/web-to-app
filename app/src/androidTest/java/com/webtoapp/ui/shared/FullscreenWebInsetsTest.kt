package com.webtoapp.ui.shared

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.BuildResult
import com.webtoapp.core.webview.LocalHttpServer
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.StatusBarColorMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.webview.WebViewActivity
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullscreenWebInsetsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val config = WebViewConfig(hideToolbar = true, showStatusBarInFullscreen = false)
    private val page = """
        <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
        <style>
        body { margin:0; padding-top:env(safe-area-inset-top,0px); background:white }
        header { height:48px; background:#104a94; color:white; line-height:48px }
        output { display:block; margin-top:40px }
        </style>
        <header id="bar">Projects</header><output id="result"></output><input placeholder="Keyboard">
        <script>
        function report(){
          result.textContent = 'top=' + bar.getBoundingClientRect().top +
            ' cutout=' + getComputedStyle(document.documentElement).getPropertyValue('--wta-safe-area-inset-top') +
            ' height=' + innerHeight;
        }
        setInterval(report,200);
        </script>
    """.trimIndent()

    @Test
    fun immersivePreviewStartsAtWindowTop() = verifyPreview(0)

    @Test
    fun immersivePreviewRetainsExplicitPadding() = verifyPreview(12)

    @Test
    fun persistentStatusBarKeepsItsConfiguredHeight() = verifyPreview(8, 56)

    private fun verifyPreview(paddingDp: Int, statusHeightDp: Int = 0) {
        val root = context.cacheDir.resolve("insets-preview").apply { mkdirs() }
        root.resolve("index.html").writeText(page)
        val server = LocalHttpServer(context)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            val barMode = if (statusHeightDp > 0) StatusBarColorMode.THEME else config.statusBarColorMode
            val app = WebApp(
                name = "Insets preview",
                url = server.start(root) + "/index.html",
                webViewConfig = config.copy(
                    fullscreenContentPaddingTopDp = paddingDp,
                    showStatusBarInFullscreen = statusHeightDp > 0,
                    statusBarColorMode = barMode,
                    statusBarColorModeDark = barMode,
                    statusBarHeightDp = if (statusHeightDp > 0) statusHeightDp else -1
                )
            )
            context.startActivity(Intent(context, WebViewActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("preview_app_json", Converters.gson.toJson(app)))
            val deadline = SystemClock.uptimeMillis() + 20000
            while (SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(250)
                val window = automation.rootInActiveWindow ?: continue
                if (Build.VERSION.SDK_INT >= 33 && window.packageName?.toString()?.endsWith("permissioncontroller") == true) {
                    automation.performGlobalAction(GLOBAL_ACTION_BACK)
                    continue
                }
                if (window.packageName != context.packageName) continue
                val nodes = window.nodes().toList()
                val view = nodes.firstOrNull { it.className == "android.webkit.WebView" } ?: continue
                val report = nodes.firstOrNull { it.text?.startsWith("top=") == true }?.text ?: continue
                val bounds = Rect().also(view::getBoundsInScreen)
                android.util.Log.i("InsetsFixture", "native=$bounds css=$report")
                val expectedTop = ((paddingDp + statusHeightDp) * context.resources.displayMetrics.density).roundToInt()
                assertEquals(expectedTop, bounds.top)
                if (statusHeightDp == 0) assertEquals("0", report.toString().substringAfter("top=").substringBefore(" "))
                return
            }
            error("Fullscreen page never reported its bounds")
        } finally {
            if (automation.rootInActiveWindow?.packageName == context.packageName) automation.performGlobalAction(GLOBAL_ACTION_BACK)
            server.stop()
            root.deleteRecursively()
        }
    }

    private fun AccessibilityNodeInfo.nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@nodes)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.nodes()) }
    }

    @Test
    fun exportFullscreenFixture() = runBlocking {
        val file = context.cacheDir.resolve("insets.html").apply { writeText(page) }
        val app = WebApp(
            name = "Insets fixture",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(files = listOf(HtmlFile("index.html", file.path, HtmlFileType.HTML)), loadMode = HtmlLoadMode.FILE),
            webViewConfig = config,
            apkExportConfig = ApkExportConfig(
                customPackageName = "org.example.wtainsets",
                targetSdk = InstrumentationRegistry.getArguments().getString("fixtureTarget")?.toInt()
            )
        )
        val result = ApkBuilder(context).buildApk(app)
        check(result is BuildResult.Success) { result.toString() }
        ZipFile(result.apkFile).use { zip ->
            val json = zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use { it.readText() }
            val web = JSONObject(json).getJSONObject("webViewConfig")
            assertEquals(true, web.getBoolean("hideToolbar"))
            assertEquals(false, web.getBoolean("showStatusBarInFullscreen"))
            assertEquals("SHORT_EDGES", web.getString("displayCutoutMode"))
        }
        if (InstrumentationRegistry.getArguments().containsKey("exportFixture")) {
            result.apkFile.copyTo(File(context.cacheDir, "insets.apk"), overwrite = true)
        }
        file.delete()
        Unit
    }
}
