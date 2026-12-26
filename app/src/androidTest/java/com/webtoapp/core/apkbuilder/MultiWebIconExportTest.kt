package com.webtoapp.core.apkbuilder

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.MultiWebSiteArtwork
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.viewmodel.materializeArtwork
import com.webtoapp.util.FaviconFetcher
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MultiWebIconExportTest {
    @Test
    fun fetchedArtworkSurvivesOfflineExport() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        val projectId = UUID.randomUUID().toString()
        val root = File(context.filesDir, "html_projects/$projectId")
        val scratch = File(context.cacheDir, projectId)
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(10, 140, 170))
        val png = ByteArrayOutputStream().apply { bitmap.compress(Bitmap.CompressFormat.PNG, 100, this) }.toByteArray()
        bitmap.recycle()
        try {
            val icon = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 10000
                val serve = launch(Dispatchers.IO) {
                    repeat(4) {
                        server.accept().use { socket ->
                            val reader = socket.getInputStream().bufferedReader()
                            val path = reader.readLine().split(' ')[1]
                            while (!reader.readLine().isNullOrEmpty()) { }
                            val bytes = when (path) {
                                "/start" -> byteArrayOf()
                                "/app/index" -> "<link rel='manifest' href='../assets/app.json'>".toByteArray()
                                "/assets/app.json" -> """{"icons":[{"src":"logo.png","sizes":"256x256"}]}""".toByteArray()
                                "/assets/logo.png" -> png
                                else -> error(path)
                            }
                            val status = if (path == "/start") "302 Found\r\nLocation: /app/index" else "200 OK"
                            val out = socket.getOutputStream()
                            out.write("HTTP/1.1 $status\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(bytes)
                        }
                    }
                }
                val file = FaviconFetcher.fetch("http://127.0.0.1:${server.localPort}/start", scratch)
                serve.join()
                MultiWebPicture(pickedUri = Uri.fromFile(requireNotNull(file)).toString(), fetched = true)
            }
            val sites = listOf(
                MultiWebSite(id = "first", name = "Atlas", url = "https://example.org", artwork = MultiWebSiteArtwork(icon = icon)),
                MultiWebSite(id = "second", name = "Orion", url = "https://example.com")
            )
            val config = MultiWebConfig(
                sites = sites, displayMode = "DRAWER", projectId = projectId, appearance = MultiWebAppearance(),
                drawerColumns = args.getString("drawerColumns")?.toInt() ?: 1
            ).materializeArtwork(context, null, root)
            scratch.deleteRecursively()
            val saved = requireNotNull(config.sites.first().artwork?.icon)
            assertNull(saved.pickedUri)
            assertTrue(saved.fetched)
            val app = WebApp(
                name = "Drawer Icons", url = sites.first().url, appType = AppType.MULTI_WEB,
                multiWebConfig = config, apkExportConfig = ApkExportConfig(customPackageName = "org.example.wtadrawericons")
            )
            val result = ApkBuilder(context).buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { zip ->
                val json = zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use { it.readText() }
                val exported = JSONObject(json).getJSONObject("multiWebConfig").getJSONArray("sites").getJSONObject(0)
                val picture = exported.getJSONObject("artwork").getJSONObject("icon")
                assertEquals(saved.asset, picture.getString("asset"))
                assertTrue(picture.getBoolean("fetched"))
                assertFalse(picture.has("pickedUri"))
                val image = zip.getInputStream(zip.getEntry("assets/${saved.packagedPath()}")).use { BitmapFactory.decodeStream(it) }
                assertEquals(256, image.width)
                assertTrue(Color.blue(image.getPixel(128, 128)) > 150)
                image.recycle()
            }
            if (args.containsKey("exportFixture")) {
                result.apkFile.copyTo(File(context.cacheDir, "drawer-icons.apk"), overwrite = true)
            }
        } finally {
            root.deleteRecursively()
            scratch.deleteRecursively()
        }
    }
}
