package com.webtoapp.core.apkbuilder

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.webview.WebViewActivity
import com.webtoapp.util.HtmlProjectHelper
import com.webtoapp.util.HtmlStorage
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HtmlAssetsExportTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun externalResourcesSurvivePreviewAndExport() = runBlocking {
        val source = File(context.cacheDir, HtmlStorage.generateProjectId()).apply { mkdirs() }
        val project = HtmlStorage.generateProjectId()
        try {
            val builder = ApkBuilder(context)
            val files = mapOf(
                "index.html" to """<!doctype html><html><head><link href="quiz.css" rel="stylesheet"><script src="start.js"></script></head><body><main>pending</main><script defer src="quiz.js?v=1"></script></body></html>""",
                "quiz.js" to """
                    /* </script> */
                    const endTag = "</ScRiPt >";
                    window.runs = (window.runs || 0) + 1;
                    document.querySelector("main").textContent =
                      ["WTA", started(), window.runs, getComputedStyle(document.body).color].join("-");
                """.trimIndent(),
                "start.js" to """function started(){return "ordered"}""",
                "quiz.css" to """body { color:rgb(31, 41, 59); --end:"</style>"; }"""
            ).map { (name, sourceText) ->
                val file = File(source, name).apply { writeText(sourceText) }
                HtmlFile(name, file.path, HtmlProjectHelper.detectFileType(name))
            }
            val saved = HtmlProjectHelper.processAndSaveFiles(context, files, project)
            val app = WebApp(
                name = "HTML fixture", url = "", appType = AppType.HTML,
                htmlConfig = HtmlConfig(projectId = project, files = saved, loadMode = HtmlLoadMode.FILE)
            )
            verifyPreview(app, "WTA-ordered-1-rgb(31, 41, 59)")
            for (variant in listOf("project", "fallback", "encrypted")) {
                val encrypted = variant == "encrypted"
                val input = app.copy(
                    htmlConfig = if (variant == "fallback") HtmlConfig(files = files, loadMode = HtmlLoadMode.FILE) else app.htmlConfig,
                    apkExportConfig = ApkExportConfig(
                        customPackageName = "org.example.wtahtml.$variant",
                        encryptionConfig = ApkEncryptionConfig(enabled = encrypted, keyMode = "EMBEDDED")
                    )
                )
                val result = builder.buildApk(input)
                check(result is BuildResult.Success) { result.toString() }
                ZipFile(result.apkFile).use { zip ->
                    for (item in saved) {
                        val path = "assets/html/${item.name}"
                        if (encrypted) {
                            assertTrue(zip.getEntry("$path.enc") != null)
                            assertFalse(zip.getEntry(path) != null)
                        } else {
                            val actual = zip.getInputStream(checkNotNull(zip.getEntry(path))).bufferedReader().use { it.readText() }
                            assertEquals(File(item.path).readText(), actual)
                        }
                    }
                }
                if (InstrumentationRegistry.getArguments().containsKey("exportFixture")) {
                    result.apkFile.copyTo(File(context.cacheDir, "$variant.apk"), overwrite = true)
                }
            }
        } finally {
            source.deleteRecursively()
            HtmlStorage.deleteProject(context, project)
        }
    }

    private fun verifyPreview(app: WebApp, expected: String) {
        val automation = instrumentation.uiAutomation
        context.startActivity(Intent(context, WebViewActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("preview_app_json", Converters.gson.toJson(app)))
        try {
            val deadline = SystemClock.uptimeMillis() + 30000
            while (SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(250)
                val root = automation.rootInActiveWindow ?: continue
                if (root.packageName?.toString()?.endsWith("permissioncontroller") == true) {
                    automation.performGlobalAction(GLOBAL_ACTION_BACK)
                    continue
                }
                if (root.packageName == context.packageName && root.shows(expected)) return
            }
            error("Missing preview result $expected")
        } finally {
            if (automation.rootInActiveWindow?.packageName == context.packageName) automation.performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun AccessibilityNodeInfo.shows(expected: String): Boolean =
        text?.contains(expected) == true || (0 until childCount).any { getChild(it)?.shows(expected) == true }
}
