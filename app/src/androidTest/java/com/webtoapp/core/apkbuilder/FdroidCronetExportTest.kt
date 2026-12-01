package com.webtoapp.core.apkbuilder

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.BuildConfig
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.webview.CronetDependencyManager
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class FdroidCronetExportTest {
    @Test
    fun bundlesCronetForEveryAbiOnlyWhenRequested() = runBlocking {
        assumeTrue(BuildConfig.FDROID)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(CronetDependencyManager.isCronetReady(context))
        val builder = ApkBuilder(context)
        val project = WebApp(
            name = "F-Droid Cronet test",
            url = "https://example.org",
            apkExportConfig = ApkExportConfig(
                customPackageName = "org.example.wtafdroidtest",
                engineType = EngineType.GECKOVIEW.name
            )
        )
        val expectedAbis = setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        for (forceHttp3 in listOf(false, true)) {
            val result = builder.buildApk(project.copy(webViewConfig = WebViewConfig(forceHttp3 = forceHttp3)))
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { apk ->
                val abis = apk.entries().asSequence().map { it.name }
                    .filter { it.startsWith("lib/") && it.endsWith("/${CronetDependencyManager.LIB_FILE_NAME}") }
                    .map { it.split('/')[1] }
                    .toSet()
                assertEquals(if (forceHttp3) expectedAbis else emptySet<String>(), abis)
                val config = JSONObject(
                    apk.getInputStream(apk.getEntry("assets/app_config.json")).bufferedReader().use { it.readText() }
                )
                assertEquals(EngineType.SYSTEM_WEBVIEW.name, config.getString("engineType"))
            }
        }
    }
}
