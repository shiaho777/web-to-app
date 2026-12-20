package com.webtoapp.core.apkbuilder

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.withExportGrant
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.AutoStartConfig
import com.webtoapp.data.model.FloatingWindowConfig
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.NativeBridgeCapabilities
import com.webtoapp.data.model.NodeJsConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.core.playstore.aab.axml.AxmlToProtoXml
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExportSecurityRegressionTest {

    @Rule @JvmField
    val koinRule = com.webtoapp.util.KoinCleanupRule()

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `default generated launcher icon uses black background and white first character`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "generateDefaultIcon",
            String::class.java,
            String::class.java,
            BuildLogger::class.java
        ).apply { isAccessible = true }

        val bitmap = method.invoke(builder, "首页", "LAVENDER", BuildLogger(context)) as Bitmap

        assertThat(bitmap.getPixel(bitmap.width / 2, 20)).isEqualTo(0xFF000000.toInt())
        assertThat(hasWhiteIconPixel(bitmap)).isTrue()

        bitmap.recycle()
    }

    @Test
    fun `default generated launcher icon initial keeps first unicode character`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "getDefaultIconInitial",
            String::class.java
        ).apply { isAccessible = true }

        assertThat(method.invoke(builder, "首页")).isEqualTo("首")
        assertThat(method.invoke(builder, " web")).isEqualTo("W")
        assertThat(method.invoke(builder, "")).isEqualTo("A")
    }

    @Test
    fun `plain web export prefers dedicated shell template`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val provider = CompositeTemplateProvider.default(context)
        val config = WebApp(
            name = "Zenbox",
            url = "https://example.com",
            appType = AppType.WEB
        ).toApkConfig("com.example.zenbox", context)

        val template = provider.getTemplateFor(config)

        assertThat(template).isNotNull()
        assertThat(template!!.name).isEqualTo("shell.apk")
        assertThat(template.absolutePath).contains("shell_templates")
    }

    @Test
    fun `a truncated cached shell is restored from the template asset`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val provider = AssetTemplateProvider(context)
        val cached = checkNotNull(provider.getTemplate())
        val expected = ApkBuildCache(context).shellTemplateId(cached)
        cached.writeText("incomplete")
        val restored = checkNotNull(AssetTemplateProvider(context).getTemplate())
        assertThat(ApkBuildCache(context).shellTemplateId(restored)).isEqualTo(expected)
        assertThat(AssetTemplateProvider(context, "template/absent.apk").getTemplate()).isNull()
        assertThat(ApkBuildCache(context).shellTemplateId(restored)).isEqualTo(expected)
    }

    @Test
    fun `asset template provider does not silently fall back for plain web exports`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val provider = AssetTemplateProvider(context)
        val config = WebApp(
            name = "Zenbox",
            url = "https://example.com",
            appType = AppType.WEB
        ).toApkConfig("com.example.zenbox", context)

        assertThat(provider.supports(config)).isTrue()
        assertThat(provider.allowFallbackOnMissing).isFalse()
    }

    @Test
    fun `default download does not inject write storage or notifications`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Downloader",
            url = "https://example.com",
            appType = AppType.WEB,
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.downloader", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(permissions).doesNotContain("android.permission.POST_NOTIFICATIONS")
        assertThat(permissions).doesNotContain("android.permission.WRITE_EXTERNAL_STORAGE")
        assertThat(permissions).doesNotContain("android.permission.CAMERA")
        assertThat(permissions).contains("android.permission.DOWNLOAD_WITHOUT_NOTIFICATION")
    }

    @Test
    fun `background run syncs permissions into visible runtime config before export`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "BgApp",
            url = "https://example.com",
            appType = AppType.WEB,
            webViewConfig = WebViewConfig(downloadEnabled = false),
            apkExportConfig = ApkExportConfig(backgroundRunEnabled = true)
        ).toApkConfig("com.example.bgapp", context)

        assertThat(config.runtimePermissions.notifications).isTrue()
        assertThat(config.runtimePermissions.foregroundService).isTrue()

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>
        assertThat(permissions).contains("android.permission.POST_NOTIFICATIONS")
        assertThat(permissions).contains("android.permission.FOREGROUND_SERVICE")
        assertThat(permissions).contains("android.permission.FOREGROUND_SERVICE_SPECIAL_USE")
        assertThat(permissions).doesNotContain("android.permission.FOREGROUND_SERVICE_DATA_SYNC")
        assertThat(permissions).contains("android.permission.WAKE_LOCK")
        assertThat(permissions).contains("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")
    }

    @Test
        fun `plain web export injects network and default media session permissions`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Zenbox",
            url = "https://example.com",
            appType = AppType.WEB,
            webViewConfig = WebViewConfig(downloadEnabled = false),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.zenbox", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(permissions).containsExactly(
            "com.example.zenbox.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_LOCAL_NETWORK",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.WAKE_LOCK"
        ).inOrder()
    }

    @Test
    fun `media session disabled keeps permissions to network baseline`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Zenbox",
            url = "https://example.com",
            appType = AppType.WEB,
            webViewConfig = WebViewConfig(
                downloadEnabled = false,
                enableMediaSession = false
            ),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.zenbox", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(permissions).containsExactly(
            "com.example.zenbox.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_LOCAL_NETWORK"
        ).inOrder()
    }

    private fun hasWhiteIconPixel(bitmap: Bitmap): Boolean {
        val min = bitmap.width / 4
        val max = bitmap.width * 3 / 4
        for (y in min until max) {
            for (x in min until max) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = pixel ushr 24 and 0xFF
                val red = pixel ushr 16 and 0xFF
                val green = pixel ushr 8 and 0xFF
                val blue = pixel and 0xFF
                if (alpha > 200 && red > 220 && green > 220 && blue > 220) {
                    return true
                }
            }
        }
        return false
    }

    @Test
    fun `runtime permissions are only injected when explicitly enabled`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Recorder",
            url = "https://example.com",
            appType = AppType.WEB,
            webViewConfig = WebViewConfig(downloadEnabled = false),
            apkExportConfig = ApkExportConfig(
                runtimePermissions = com.webtoapp.data.model.ApkRuntimePermissions(
                    camera = true,
                    microphone = true,
                    location = true,
                    notifications = true
                )
            )
        ).toApkConfig("com.example.recorder", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(permissions).containsExactly(
            "com.example.recorder.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_LOCAL_NETWORK",
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.MODIFY_AUDIO_SETTINGS",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.WAKE_LOCK",
            "android.permission.FOREGROUND_SERVICE_LOCATION",
            "android.permission.FOREGROUND_SERVICE_CAMERA",
            "android.permission.FOREGROUND_SERVICE_MICROPHONE"
        ).inOrder()
    }

    @Test
    fun `plain web export only keeps baseline runtime components`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredComponents",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Zenbox",
            url = "https://example.com",
            appType = AppType.WEB,
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.zenbox", context)

        @Suppress("UNCHECKED_CAST")
        val components = method.invoke(builder, config) as Set<String>

        assertThat(components).containsExactly(
            "com.webtoapp.WebToAppApplication",
            "com.webtoapp.ui.MainActivity",
            "com.webtoapp.ui.shell.ShellActivity",
            "androidx.core.content.FileProvider",
            "com.webtoapp.core.notification.BridgeAlarmReceiver",
            "com.webtoapp.core.webview.WebMediaPlaybackService"
        ).inOrder()
    }

    @Test
    fun `media session disabled drops the playback service component`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredComponents",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Zenbox",
            url = "https://example.com",
            appType = AppType.WEB,
            webViewConfig = WebViewConfig(enableMediaSession = false),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.zenbox", context)

        @Suppress("UNCHECKED_CAST")
        val components = method.invoke(builder, config) as Set<String>

        assertThat(components).doesNotContain("com.webtoapp.core.webview.WebMediaPlaybackService")
    }

    @Test
    fun `runtime components are only kept when explicitly enabled`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredComponents",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Runtime",
            url = "",
            appType = AppType.NODEJS_APP,
            nodejsConfig = NodeJsConfig(projectId = "node", projectName = "Node"),
            webViewConfig = WebViewConfig(
                floatingWindowConfig = FloatingWindowConfig(enabled = true),
                enableNativeBridge = true,
                nativeBridgeCapabilities = NativeBridgeCapabilities(notification = true)
            ),
            apkExportConfig = ApkExportConfig(
                backgroundRunEnabled = true,
                notificationEnabled = true
            ),
            autoStartConfig = AutoStartConfig(
                bootStartEnabled = true,
                scheduledStartEnabled = true
            )
        ).toApkConfig("com.example.runtime", context)

        @Suppress("UNCHECKED_CAST")
        val components = method.invoke(builder, config) as Set<String>

        assertThat(components).containsAtLeast(
            "com.webtoapp.core.nodejs.NodeService",
            "com.webtoapp.core.background.BackgroundRunService",
            "com.webtoapp.core.notification.NotificationPollingService",
            "com.webtoapp.core.notification.BridgeAlarmReceiver",
            "com.webtoapp.core.floatingwindow.FloatingWindowService",
            "com.webtoapp.core.autostart.BootReceiver",
            "com.webtoapp.core.autostart.ScheduledStartReceiver",
            "com.webtoapp.core.port.PortQueryReceiver",
            "com.webtoapp.core.port.PortReleaseReceiver"
        )
    }

    @Test
    fun `geckoview export keeps gecko process components`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredComponents",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Firefox",
            url = "https://example.com",
            appType = AppType.WEB,
            apkExportConfig = ApkExportConfig(engineType = "GECKOVIEW")
        ).toApkConfig("com.example.firefox", context)

        @Suppress("UNCHECKED_CAST")
        val components = method.invoke(builder, config) as Set<String>

        assertThat(components).contains("org.mozilla.gecko.media.MediaManager")
        assertThat(components).contains("org.mozilla.gecko.process.GeckoChildProcessServices\$tab0")
        assertThat(components).contains("org.mozilla.gecko.process.GeckoChildProcessServices\$tab39")
    }

    @Test
    fun `plain web manifest prunes unused sensitive runtime components`() {
        val template = File("src/main/assets/template/webview_shell.apk")
        assumeTrue(
            "shell template not built - run ':app:syncShellTemplateApk' first",
            template.exists()
        )

        val axmlBytes = ZipFile(template).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml")
                ?: error("AndroidManifest.xml missing from shell template")
            zip.getInputStream(entry).readBytes()
        }

        val modified = AxmlRebuilder().expandAndModifyFull(
            axmlData = axmlBytes,
            originalPackage = "com.webtoapp",
            newPackage = "com.example.zenbox",
            versionCode = 1,
            versionName = "1.0",
            permissions = listOf(
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE"
            ),
            requiredComponents = setOf(
                "com.webtoapp.WebToAppApplication",
                "com.webtoapp.ui.MainActivity",
                "com.webtoapp.ui.shell.ShellActivity",
                "androidx.core.content.FileProvider"
            )
        )

        val application = AxmlToProtoXml.convert(modified)
            .element
            .childList
            .filter { it.hasElement() }
            .map { it.element }
            .single { it.name == "application" }
        val componentNames = application.childList
            .filter { it.hasElement() }
            .map { it.element }
            .filter { it.name in setOf("service", "receiver", "provider") }
            .mapNotNull { element ->
                element.attributeList.firstOrNull { it.name == "name" }?.value
            }

        assertThat(componentNames).contains("androidx.core.content.FileProvider")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.background.BackgroundRunService")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.notification.NotificationPollingService")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.notification.BridgeAlarmReceiver")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.floatingwindow.FloatingWindowService")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.webview.WebMediaPlaybackService")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.nodejs.NodeService")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.autostart.BootReceiver")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.autostart.ScheduledStartReceiver")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.port.PortQueryReceiver")
        assertThat(componentNames).doesNotContain("com.webtoapp.core.port.PortReleaseReceiver")
        assertThat(componentNames).doesNotContain("org.mozilla.gecko.media.MediaManager")
        assertThat(componentNames).doesNotContain("org.mozilla.gecko.process.GeckoChildProcessServices\$tab0")
    }

    @Test
    fun `html export keeps local server network permissions`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }
        val projectDir = temp.newFolder("plain-html")
        File(projectDir, "index.html").writeText("<html><body>Offline</body></html>")

        val config = WebApp(
            name = "Offline",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                projectDir = projectDir.absolutePath,
                entryFile = "index.html",
                loadMode = HtmlLoadMode.LOCAL_HTTP
            ),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.offline", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(config.htmlUsesFileScheme).isFalse()
        assertThat(permissions).contains("android.permission.INTERNET")
        assertThat(permissions).contains("android.permission.ACCESS_NETWORK_STATE")
    }

    @Test
    fun `local http html export keeps network permissions`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }

        val config = WebApp(
            name = "Game",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                entryFile = "index.html",
                loadMode = HtmlLoadMode.LOCAL_HTTP
            ),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.game", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(config.htmlUsesFileScheme).isFalse()
        assertThat(permissions).contains("android.permission.INTERNET")
        assertThat(permissions).contains("android.permission.ACCESS_NETWORK_STATE")
    }

    @Test
    fun `html with remote announcement link keeps network permissions`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }
        val projectDir = temp.newFolder("announcement-html")
        File(projectDir, "index.html").writeText("<html><body>Offline</body></html>")

        val config = WebApp(
            name = "Offline",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                projectDir = projectDir.absolutePath,
                entryFile = "index.html",
                loadMode = HtmlLoadMode.LOCAL_HTTP
            ),
            announcementEnabled = true,
            announcement = Announcement(
                title = "Update",
                linkUrl = "https://example.com/update"
            ),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.announcement", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(config.htmlUsesFileScheme).isFalse()
        assertThat(permissions).contains("android.permission.INTERNET")
        assertThat(permissions).contains("android.permission.ACCESS_NETWORK_STATE")
    }

    @Test
    fun inAppLoginsOnlyAddModernBiometricPermissionWhenEnabled() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val base = WebApp(name = "Logins", url = "https://example.org")
            .toApkConfig("com.example.logins", context)
        val config = base.copy(meta = base.meta.copy(engineType = "GECKOVIEW"))
        val defaults = builder.permissionsForExport(config)
        assertThat(defaults).doesNotContain("android.permission.USE_BIOMETRIC")
        val webView = base.copy(webView = base.webView.copy(webViewLoginsEnabled = true))
        assertThat(builder.permissionsForExport(webView))
            .containsExactlyElementsIn(builder.permissionsForExport(base) + "android.permission.USE_BIOMETRIC")
        val enabled = config.copy(webView = config.webView.copy(geckoLoginsEnabled = true))
        assertThat(builder.permissionsForExport(enabled))
            .containsExactlyElementsIn(defaults + "android.permission.USE_BIOMETRIC")
        val denied = enabled.runtimePermissions.withExportGrant(
            "USE_BIOMETRIC", false, com.webtoapp.data.model.PermissionFeatureDefaults(savedLogins = true)
        )
        assertThat(builder.permissionsForExport(enabled.copy(meta = enabled.meta.copy(runtimePermissions = denied))))
            .containsExactlyElementsIn(defaults)
    }

    @Test
    fun `file scheme html export only adds network state for gecko`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val projectDir = temp.newFolder("file-html")
        File(projectDir, "index.html").writeText(
            "<html><script>localStorage.setItem('k','v');fetch('data.json')</script></html>"
        )

        val config = WebApp(
            name = "Offline",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                projectDir = projectDir.absolutePath,
                entryFile = "index.html",
                loadMode = HtmlLoadMode.FILE
            ),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.fileoffline", context)

        assertThat(config.htmlUsesFileScheme).isTrue()
        val permissions = builder.permissionsForExport(config)
        assertThat(permissions).doesNotContain("android.permission.INTERNET")
        assertThat(permissions).doesNotContain("android.permission.ACCESS_NETWORK_STATE")
        assertThat(permissions).doesNotContain("android.permission.ACCESS_LOCAL_NETWORK")

        val geckoConfig = config.copy(meta = config.meta.copy(engineType = "GECKOVIEW"))
        assertThat(builder.permissionsForExport(geckoConfig))
            .containsExactlyElementsIn(permissions + "android.permission.ACCESS_NETWORK_STATE")
    }

    @Test
    fun `encrypted file scheme html keeps the loopback server permission`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }
        val projectDir = temp.newFolder("encrypted-file-html")
        File(projectDir, "index.html").writeText("<html><body>Offline</body></html>")

        val config = WebApp(
            name = "Offline",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                projectDir = projectDir.absolutePath,
                entryFile = "index.html",
                loadMode = HtmlLoadMode.FILE
            ),
            apkExportConfig = ApkExportConfig(
                encryptionConfig = ApkEncryptionConfig(enabled = true)
            )
        ).toApkConfig("com.example.encryptedfile", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(config.htmlUsesFileScheme).isFalse()
        assertThat(permissions).contains("android.permission.INTERNET")
        assertThat(permissions).contains("android.permission.ACCESS_NETWORK_STATE")
    }

    @Test
    fun `file mode promoted to a real origin keeps internet permission`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val builder = ApkBuilder(context)
        val method = ApkBuilder::class.java.getDeclaredMethod(
            "buildRequiredPermissions",
            ApkConfig::class.java
        ).apply { isAccessible = true }
        val projectDir = temp.newFolder("cdn-html")
        File(projectDir, "index.html").writeText(
            """<html><script type="module" src="https://unpkg.com/mdui@2/mdui.esm.js"></script></html>"""
        )

        val config = WebApp(
            name = "Cdn",
            url = "",
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                projectDir = projectDir.absolutePath,
                entryFile = "index.html",
                loadMode = HtmlLoadMode.FILE
            ),
            apkExportConfig = ApkExportConfig()
        ).toApkConfig("com.example.cdnhtml", context)

        @Suppress("UNCHECKED_CAST")
        val permissions = method.invoke(builder, config) as List<String>

        assertThat(config.htmlUsesFileScheme).isFalse()
        assertThat(permissions).contains("android.permission.INTERNET")
    }
}
