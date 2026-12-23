package com.webtoapp.core.apkbuilder

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.NotificationExportConfig
import com.webtoapp.data.model.NotificationType
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class NotificationExportTest {
    @Test
    fun exportPushNavigationFixtures() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        val origin = args.getString("pushOrigin") ?: "https://example.org"
        val builder = ApkBuilder(context)
        val floating = args.containsKey("pushFloating")
        for (type in listOf(NotificationType.POLLING, NotificationType.WEBSOCKET)) {
            val fresh = type == NotificationType.WEBSOCKET
            val app = WebApp(
                name = "Push ${type.key}",
                url = "$origin/home?source=launcher",
                webViewConfig = WebViewConfig(
                    clearBrowsingDataOnLaunch = fresh,
                    resumeLastPageOnLaunch = !fresh,
                    floatingWindowConfig = com.webtoapp.data.model.FloatingWindowConfig(enabled = floating)
                ),
                apkExportConfig = ApkExportConfig(
                    customPackageName = "org.example.wtapush.${type.key}",
                    deepLinkEnabled = true,
                    notificationEnabled = true,
                    notificationConfig = NotificationExportConfig(
                        type = type,
                        pollUrl = "$origin/messages",
                        wsUrl = origin.replaceFirst("http", "ws") + "/stream",
                        clickUrl = "/default"
                    )
                )
            )
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { zip ->
                val config = JSONObject(zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use { it.readText() })
                assertEquals(type.key, config.getJSONObject("notificationConfig").getString("type"))
                assertEquals("/default", config.getJSONObject("notificationConfig").getString("clickUrl"))
                assertEquals(fresh, config.getJSONObject("webViewConfig").getBoolean("clearBrowsingDataOnLaunch"))
            }
            if (args.containsKey("pushOrigin")) {
                result.apkFile.copyTo(File(context.cacheDir, "push-${type.key}.apk"), overwrite = true)
            }
        }
    }
}
