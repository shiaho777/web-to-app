package com.webtoapp.core.apkbuilder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.aapt.Resources
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.playstore.aab.ApkToAabAssembler
import com.webtoapp.core.playstore.aab.axml.AxmlReader
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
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
class CleartextExportTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun project(mode: CleartextMode, url: String, hosts: String = "") = WebApp(
        name = "HTTP Policy", url = url,
        apkExportConfig = ApkExportConfig(
            customPackageName = "org.example.wtatraffic",
            networkTrustConfig = NetworkTrustConfig(cleartextMode = mode, cleartextHosts = hosts)
        )
    )

    @Test
    fun preflightExplainsUnsafeAndIncompatibleCombinations() {
        fun report(app: WebApp) = ApkExportPreflight.check(context, app)
        val http = "http://one.test/"
        assertThat(report(project(CleartextMode.AUTO, http)).warnings.map { it.key }).contains("network.http")
        assertThat(report(project(CleartextMode.BLOCK, http)).warnings.map { it.key }).contains("network.blocked")
        assertThat(report(project(CleartextMode.ALLOW_ALL, http)).warnings.map { it.key }).contains("network.cleartext")
        assertThat(report(project(CleartextMode.CUSTOM, http, "*")).errors.map { it.key }).contains("network.cleartextHosts")
        val mixed = project(CleartextMode.AUTO, "https://one.test").copy(webViewConfig = WebViewConfig(allowMixedContent = true))
        assertThat(report(mixed).warnings.map { it.key }).contains("network.mixed")
    }

    @Test
    fun signedApksAndBundlesMatchAfterPolicyAndEntryChanges() = runBlocking {
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val builder = ApkBuilder(context)
        val http = "http://127.0.0.1:18707/"
        val cases = listOf(
            "secure" to project(CleartextMode.AUTO, "https://example.org"),
            "auto" to project(CleartextMode.AUTO, http),
            "custom" to project(CleartextMode.CUSTOM, http, "127.0.0.1\nexample.org"),
            "all" to project(CleartextMode.ALLOW_ALL, http),
            "block" to project(CleartextMode.BLOCK, http)
        )
        for ((name, app) in cases) {
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            val apk = result.apkFile
            val trust = requireNotNull(app.apkExportConfig).networkTrustConfig
            val policy = app.toApkConfig("org.example.wtatraffic", context).cleartextPolicy
            val path = ZipFile(apk).use { zip ->
                fun root(path: String) = AxmlReader(zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }).readDocument()
                val application = root("AndroidManifest.xml").children.filterIsInstance<AxmlReader.Element>().single { it.name == "application" }
                val flag = application.attributes.single { it.name == "usesCleartextTraffic" }
                assertThat(flag.typedValueData != 0).isEqualTo(policy.allowAll)
                val xml = ApkNetworkSecurityConfig.replacements(zip, trust, policy, false, AxmlRebuilder()).keys.single()
                val configs = root(xml).children.filterIsInstance<AxmlReader.Element>()
                assertThat(configs.single { it.name == "base-config" }.attributes.single().typedValueData != 0).isEqualTo(policy.allowAll)
                val hosts = configs.filter { it.name == "domain-config" }.flatMap { it.children }
                    .filterIsInstance<AxmlReader.Element>().map { (it.children.single() as AxmlReader.TextNode).text }
                assertThat(hosts).containsExactlyElementsIn(policy.hosts)
                xml
            }
            val bundle = File(context.cacheDir, "policy.aab")
            ApkToAabAssembler().assemble(apk, bundle, 36)
            ZipFile(bundle).use { zip ->
                fun element(entry: String) = zip.getInputStream(zip.getEntry("base/$entry")).use {
                    Resources.XmlNode.parseFrom(it).element
                }
                val application = element("manifest/AndroidManifest.xml").childList.single { it.element.name == "application" }.element
                val flag = application.attributeList.single { it.name == "usesCleartextTraffic" }
                assertThat(flag.compiledItem.prim.booleanValue).isEqualTo(policy.allowAll)
                val configs = element(path).childList.map { it.element }
                assertThat(configs.single { it.name == "base-config" }.attributeList.single().compiledItem.prim.booleanValue)
                    .isEqualTo(policy.allowAll)
                val hosts = configs.filter { it.name == "domain-config" }.flatMap { it.childList }
                    .map { it.element.childList.single().text }
                assertThat(hosts).containsExactlyElementsIn(policy.hosts)
            }
            bundle.delete()
            val output = File(System.getProperty("wta.demoOutDir") ?: "build/outputs/demo")
            output.mkdirs()
            apk.copyTo(File(output, "Cleartext-$name.apk"), overwrite = true)
        }
    }
}
