package com.webtoapp.core.apkbuilder

import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.playstore.aab.axml.AxmlReader
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.OrientationMode
import com.webtoapp.data.model.UserScript
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class AndroidTvExportTest {
    @Test
    fun exportsMultiSiteWithTvCursor() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val args = InstrumentationRegistry.getArguments()
        val origin = args.getString("tvFixtureOrigin") ?: "https://example.org"
        val sites = listOf(
            MultiWebSite(id = "first", name = "First site", url = "$origin/first.html"),
            MultiWebSite(id = "second", name = "Second site", url = "$origin/second.html")
        )
        val app = WebApp(
            name = "TV Multi Site",
            url = sites.first().url,
            appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = sites, displayMode = args.getString("tvFixtureMode") ?: "TABS"),
            webViewConfig = WebViewConfig(backButtonBehavior = WebViewConfig.BACK_JS),
            apkExportConfig = ApkExportConfig(customPackageName = "org.example.wtatvmulti", androidTvMode = true)
        )
        val result = ApkBuilder(context).buildApk(app)
        check(result is BuildResult.Success) { result.toString() }
        ZipFile(result.apkFile).use { zip ->
            val config = JSONObject(zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use { it.readText() })
            assertTrue(config.getBoolean("androidTvMode"))
            val exportedSites = config.getJSONObject("multiWebConfig").getJSONArray("sites")
            assertEquals(sites.map { it.url }, (0 until exportedSites.length()).map { exportedSites.getJSONObject(it).getString("url") })
            val cursor = config.getJSONObject("tvCursor").getString("mainJs")
            assertTrue(cursor.contains("wta:tv-cursor-back"))
            assertTrue(cursor.contains("wta:tv-site-picker"))
        }
        if (args.containsKey("tvFixtureOrigin")) {
            result.apkFile.copyTo(File(context.cacheDir, "tv-multisite.apk"), overwrite = true)
        }
    }

    @Test
    fun mobileThenTvWithTheSameIdentity() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val page = File(context.cacheDir, "tv-export-index.html")
        page.writeText("""<meta name="viewport" content="width=device-width, initial-scale=1"><div id="widget"></div><script>widget.attachShadow({mode:'open'}).innerHTML='<button style="width:100%;height:95vh" onclick="this.textContent=Number(this.textContent)+1">0</button>'</script>""")
        val icon = File(context.cacheDir, "tv-export-icon.png")
        val source = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
        icon.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
        source.recycle()
        val base = WebApp(
            name = "TV export test",
            url = "",
            iconPath = icon.path,
            appType = AppType.HTML,
            adBlockEnabled = true,
            adBlockRules = listOf("||ads.example^"),
            htmlConfig = HtmlConfig(files = listOf(HtmlFile("index.html", page.path, HtmlFileType.HTML)), loadMode = HtmlLoadMode.FILE),
            webViewConfig = WebViewConfig(
                orientationMode = OrientationMode.PORTRAIT,
                fullscreenEnabled = false,
                showFloatingBackButton = true,
                injectScripts = listOf(UserScript("existing", "window.testInjection = true"))
            ),
            apkExportConfig = ApkExportConfig(customPackageName = "org.example.wtatvtest")
        )
        val builder = ApkBuilder(context)
        for (tv in listOf(false, true)) {
            val project = base.copy(apkExportConfig = base.apkExportConfig!!.copy(androidTvMode = tv))
            val result = builder.buildApk(project)
            check(result is BuildResult.Success) { result.toString() }
            val info = checkNotNull(context.packageManager.getPackageArchiveInfo(result.apkFile.path,
                PackageManager.GET_ACTIVITIES or PackageManager.GET_CONFIGURATIONS))
            assertEquals("org.example.wtatvtest", info.packageName)
            val alias = info.activities.orEmpty().singleOrNull { it.targetActivity == "com.webtoapp.ui.shell.ShellActivity" }
            assertEquals(tv, alias != null)
            for (name in listOf("android.hardware.touchscreen", "android.software.leanback")) {
                val feature = info.reqFeatures.orEmpty().singleOrNull { it.name == name }
                assertEquals(tv, feature != null)
                if (feature != null) assertEquals(0, feature.flags and FeatureInfo.FLAG_REQUIRED)
            }
            ZipFile(result.apkFile).use { zip ->
                val manifest = AxmlReader(zip.getInputStream(zip.getEntry("AndroidManifest.xml")).use { it.readBytes() })
                val app = manifest.readDocument().children.filterIsInstance<AxmlReader.Element>().single { it.name == "application" }
                val launchers = app.children.filterIsInstance<AxmlReader.Element>().flatMap { activity ->
                    activity.children.filterIsInstance<AxmlReader.Element>().filter { it.name == "intent-filter" }
                }.map { filter ->
                    filter.children.filterIsInstance<AxmlReader.Element>().associate { child ->
                        child.name to child.attributes.firstOrNull { it.name == "name" }?.let { manifest.stringAt(it.typedValueData) }
                    }
                }.filter { it["action"] == "android.intent.action.MAIN" }
                assertTrue(launchers.any { it["category"] == "android.intent.category.LAUNCHER" })
                assertEquals(tv, launchers.any { it["category"] == "android.intent.category.LEANBACK_LAUNCHER" })
                val config = JSONObject(zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use { it.readText() })
                val web = config.getJSONObject("webViewConfig")
                assertTrue(config.getBoolean("adBlockEnabled"))
                assertTrue(config.getJSONArray("adBlockRules").toString().contains("ads.example"))
                assertEquals(tv, config.getBoolean("androidTvMode"))
                assertFalse(web.getBoolean("fullscreenEnabled"))
                assertTrue(web.getBoolean("showFloatingBackButton"))
                assertEquals("PORTRAIT", web.getString("orientationMode"))
                assertTrue(web.getJSONArray("injectScripts").toString().contains("window.testInjection"))
                val plugins = config.getJSONArray("embeddedPlugins")
                assertEquals(0, plugins.length())
                assertFalse(config.getBoolean("pluginsEnabled"))
                assertEquals(tv, !config.isNull("tvCursor"))
                if (tv) {
                    assertEquals("SYSTEM_WEBVIEW", config.getString("engineType"))
                    val cursor = config.getJSONObject("tvCursor")
                    assertEquals("wta-tv-dpad-cursor", cursor.getString("id"))
                    assertTrue(cursor.getString("mainJs").contains("function cursorLoop()"))
                    assertTrue(cursor.getString("css").contains("#wta-tv-cursor"))
                    val path = TvApkExport.bannerPath(context, result.apkFile)
                    val image = zip.getInputStream(zip.getEntry(path)).use { BitmapFactory.decodeStream(it) }
                    assertEquals(320, image.width)
                    assertEquals(180, image.height)
                    assertEquals(Color.CYAN, image.getPixel(160, 68))
                    assertTrue((16..304).any { x -> (125..165).any { y -> image.getPixel(x, y) == Color.WHITE } })
                }
            }
        }
    }
}
