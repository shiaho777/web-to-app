package com.webtoapp.core.apkbuilder

import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.engine.download.EngineFileManager
import com.webtoapp.core.engine.download.GeckoEngineDownloader
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.model.ApkArchitecture
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.DownloadLocationMode
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.webview.WebViewActivity
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BrowserDownloadExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val args = InstrumentationRegistry.getArguments()

    private fun project(kind: String, ask: Boolean, gecko: Boolean): WebApp {
        val id = kind + (if (gecko) "gecko" else "system") + (if (ask) "ask" else "public")
        val url = "http://127.0.0.1:18215/page/$id"
        return WebApp(
            name = id, url = url,
            appType = if (ask) AppType.MULTI_WEB else AppType.WEB,
            multiWebConfig = if (ask) MultiWebConfig(sites = listOf(
                MultiWebSite("a", "First", url), MultiWebSite("b", "Second", "$url/other")
            )) else null,
            webViewConfig = WebViewConfig(
                downloadLocationMode = if (ask) DownloadLocationMode.ASK else DownloadLocationMode.SYSTEM_DOWNLOAD,
                enableBlobDownloadInterception = false
            ),
            apkExportConfig = ApkExportConfig(
                customPackageName = "org.example.$id",
                architecture = ApkArchitecture.ARM64,
                engineType = if (gecko) "GECKOVIEW" else "SYSTEM_WEBVIEW"
            )
        )
    }

    @Test
    fun exportDownloadFixtures() = runBlocking {
        assumeTrue(args.containsKey("downloadFixture"))
        val gecko = args.getString("downloadFixture") == "gecko"
        if (gecko) {
            val downloader = GeckoEngineDownloader(context, EngineFileManager(context))
            for (abi in ApkArchitecture.ARM64.abiFilters) {
                val archive = File(context.cacheDir, "$abi.aar")
                if (archive.isFile) downloader.installArchive(archive, abi, GeckoEngineDownloader.DEFAULT_VERSION)
            }
        }
        val builder = ApkBuilder(context)
        for (ask in listOf(false, true)) {
            val app = project("export", ask, gecko)
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            result.apkFile.copyTo(File(context.cacheDir, "${app.name}.apk"), overwrite = true)
        }
    }

    @Test
    fun previewDownloadFixture() {
        assumeTrue(args.containsKey("downloadFixture"))
        val app = project("preview", args.containsKey("ask"), args.getString("downloadFixture") == "gecko")
        val stop = File(context.cacheDir, "download-test-complete")
        stop.delete()
        context.startActivity(Intent(context, WebViewActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
            .putExtra("preview_app_json", Converters.gson.toJson(app)))
        val deadline = SystemClock.uptimeMillis() + 60000
        while (!stop.exists() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(200)
        check(stop.delete()) { "Download not verified" }
    }
}
