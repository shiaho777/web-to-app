package com.webtoapp.core.apkbuilder

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsSession
import androidx.browser.customtabs.TrustedWebUtils
import androidx.browser.trusted.ScreenOrientation
import androidx.browser.trusted.TrustedWebActivityDisplayMode
import androidx.browser.trusted.TrustedWebActivityIntentBuilder
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.trustedIntent
import com.webtoapp.core.playstore.aab.AabExportCoordinator
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.util.GsonProvider
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class BrowserExportTest {
    @Test
    fun trustedLaunchUsesTheBoundBrowserAndSendsOnlyAdditionalOrigins() {
        val session = CustomTabsSession.createMockSessionForTesting(ComponentName("org.test.browser", "Tabs"))
        val config = BrowserLaunchConfig(mode = "TWA", additionalOrigins = "https://login.example.org", immersive = true)
        val url = "https://example.org/path?q=1"
        val intent = trustedIntent(
            session, config, Uri.parse(url), requireNotNull(config.origins(url)),
            CustomTabColorSchemeParams.Builder().build(), "LANDSCAPE"
        ).intent
        assertThat(intent.`package`).isEqualTo("org.test.browser")
        assertThat(intent.dataString).isEqualTo(url)
        assertThat(intent.getBooleanExtra(TrustedWebUtils.EXTRA_LAUNCH_AS_TRUSTED_WEB_ACTIVITY, false)).isTrue()
        assertThat(intent.getStringArrayListExtra(TrustedWebActivityIntentBuilder.EXTRA_ADDITIONAL_TRUSTED_ORIGINS))
            .containsExactly("https://login.example.org")
        assertThat(intent.getIntExtra(TrustedWebActivityIntentBuilder.EXTRA_SCREEN_ORIENTATION, -1))
            .isEqualTo(ScreenOrientation.LANDSCAPE_PRIMARY)
        val display = requireNotNull(intent.getBundleExtra(TrustedWebActivityIntentBuilder.EXTRA_DISPLAY_MODE))
        assertThat(TrustedWebActivityDisplayMode.fromBundle(display))
            .isInstanceOf(TrustedWebActivityDisplayMode.ImmersiveMode::class.java)
    }

    @Test
    fun signedPackagesContainTheSelectedModeAndInstalledCertificate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue(context.assets.list("template").orEmpty().contains("webview_shell.apk"))
        val builder = ApkBuilder(context)
        for ((name, mode) in listOf("tabs" to "CUSTOM_TABS", "twa" to "TWA", "strict" to "TWA")) {
            val config = BrowserLaunchConfig(
                mode = mode, additionalOrigins = "https://www.example.org", toolbarColor = "#1967D2",
                fallback = if (name == "strict") "ERROR" else "CUSTOM_TABS"
            )
            val app = WebApp(
                name = "Browser $name", url = "https://example.org/",
                webViewConfig = WebViewConfig(browserLaunch = config),
                apkExportConfig = ApkExportConfig(customPackageName = "org.example.demo.$name")
            )
            val result = builder.buildApk(app) { _, _ -> }
            check(result is BuildResult.Success) { result.toString() }
            assertConfig(result.apkFile, "", config)
            val association = SiteAssociation.resolve(context, app)
            val verified = com.android.apksig.ApkVerifier.Builder(result.apkFile).build().verify()
            assertThat(verified.isVerified).isTrue()
            val hash = JarSigner.signatureHashOf(verified.signerCertificates.first()).joinToString(":") { "%02X".format(it) }
            assertThat(association.fingerprints).containsExactly(hash)
            assertThat(association.packageName).isEqualTo(result.packageName)
            val directory = File("build/outputs/browser-test").apply { mkdirs() }
            result.apkFile.copyTo(File(directory, "$name.apk"), overwrite = true)
            if (name == "twa") {
                val bundle = AabExportCoordinator(context).export(app)
                assertConfig(bundle.signedAab, "base/", config)
            }
        }
    }

    private fun assertConfig(file: File, prefix: String, expected: BrowserLaunchConfig) {
        ZipFile(file).use { zip ->
            val json = zip.getInputStream(zip.getEntry(prefix + "assets/app_config.json")).bufferedReader().use { it.readText() }
            val shell = GsonProvider.gson.fromJson(json, ShellConfig::class.java)
            assertThat(shell.webViewConfig.browserLaunch).isEqualTo(expected)
        }
    }
}
