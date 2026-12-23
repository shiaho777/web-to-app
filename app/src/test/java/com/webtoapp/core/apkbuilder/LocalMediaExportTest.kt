package com.webtoapp.core.apkbuilder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.playstore.aab.axml.AxmlToProtoXml
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ApkRuntimePermissions
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.ExportPermissionCatalog
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.NativeBridgeCapabilities
import com.webtoapp.data.model.PermissionFeatureDefaults
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.mediaReadKinds
import com.webtoapp.data.model.requestsAtRuntime
import com.webtoapp.data.model.withExportGrant
import com.webtoapp.data.model.exportGranted
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class LocalMediaExportTest {
    @Test
    fun selectsPermissionsByDeviceAndTargetWithoutEnablingUnselectedCollections() {
        val audio = ExportPermissionCatalog.byKey.getValue("READ_MEDIA_AUDIO")
        val legacy = ExportPermissionCatalog.byKey.getValue("READ_EXTERNAL_STORAGE")
        for (device in listOf(23, 32, 33, 35)) {
            for (target in listOf(28, 31, 33, 35)) {
                assertThat(audio.requestsAtRuntime(device, target)).isEqualTo(device >= 33 && target >= 33)
                assertThat(legacy.requestsAtRuntime(device, target)).isEqualTo(device < 33 || target < 33)
            }
        }
        val permissions = ApkRuntimePermissions(readMediaAudio = true)
        fun manifest(p: ApkRuntimePermissions) =
            ExportPermissionCatalog.manifestPermissions("org.example.media", p, PermissionFeatureDefaults(), false)
        assertThat(manifest(permissions)).containsAtLeast(audio.manifest, legacy.manifest)
        assertThat(permissions.exportGranted(legacy)).isTrue()
        val optedOut = permissions.withExportGrant(legacy.key, false)
        assertThat(manifest(optedOut)).doesNotContain(legacy.manifest)
        assertThat(manifest(optedOut.withExportGrant(legacy.key, true))).contains(legacy.manifest)
        assertThat(permissions.mediaReadKinds()).containsExactly("audio")
        assertThat(ApkRuntimePermissions().mediaReadKinds()).isEmpty()
        assertThat(manifest(ApkRuntimePermissions())).doesNotContain(legacy.manifest)
    }

    @Test
    fun exportedManifestPreservesTheStorageCapOnlyForModernTargets() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue(context.assets.list("template").orEmpty().contains("webview_shell.apk"))
        val page = File(context.cacheDir, "media.html").apply {
            writeText("""
                <!doctype html><meta name=viewport content="width=device-width">
                <button onclick="probe()">Scan</button>
                <button onclick="WtaDirectory.pick().then(probe)">Folder</button>
                <pre style="white-space:pre-wrap" id="out"></pre>
                <script>
                async function probe() {
                  const status = await WtaMedia.status();
                  out.textContent = JSON.stringify(status.media);
                  for (const kind of ['audio','video','images','folder']) {
                    const r = await WtaMedia.scan(kind);
                    out.textContent += '\n' + kind + ' ' + (r.error || r.entries.length);
                    for (const entry of r.entries || []) {
                      if (entry.name !== 'wta-media-probe.png') continue;
                      const f = await WtaMedia.openUrl(kind,{...entry,grantId:r.grantId});
                      if (!f.ok) { out.textContent += f.error; continue; }
                      const response = await fetch(f.url,{headers:{Range:'bytes=0-3'}});
                      out.textContent += ' ' + response.status + ' ' + (await response.arrayBuffer()).byteLength;
                      await WtaMedia.closeUrl(f.url);
                    }
                  }
                }
                window.onload = () => probe().catch(e => out.textContent=String(e));
                </script>
            """.trimIndent())
        }
        for (target in listOf(28, 35)) {
            val app = WebApp(
                name = "Local media test", url = "", appType = AppType.HTML,
                webViewConfig = WebViewConfig(enableNativeBridge = true,
                    nativeBridgeCapabilities = NativeBridgeCapabilities(directory = true)),
                htmlConfig = HtmlConfig(entryFile = page.name,
                    files = listOf(HtmlFile(page.name, page.absolutePath, HtmlFileType.HTML)), loadMode = HtmlLoadMode.LOCAL_HTTP),
                apkExportConfig = ApkExportConfig(
                    customPackageName = "org.example.wtamedia.t$target", targetSdk = target,
                    runtimePermissions = ApkRuntimePermissions(readMediaAudio = true, readMediaImages = true, readMediaVideo = true)
                )
            )
            val result = ApkBuilder(context).buildApk(app, forceFullRebuild = true) { _, _ -> }
            assertThat(result).isInstanceOf(BuildResult.Success::class.java)
            val apk = (result as BuildResult.Success).apkFile
            ZipFile(apk).use { zip ->
                val xml = AxmlToProtoXml.convert(zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes())
                val read = xml.element.childList.map { it.element }.single {
                    it.name == "uses-permission" && it.attributeList.any { attr -> attr.value == "android.permission.READ_EXTERNAL_STORAGE" }
                }
                val cap = read.attributeList.singleOrNull { it.name == "maxSdkVersion" }
                assertThat(cap?.compiledItem?.prim?.intDecimalValue).isEqualTo(if (target == 28) null else 32)
                val config = JSONObject(zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().readText())
                assertThat(config.getJSONArray("localMediaKinds").length()).isEqualTo(3)
            }
            val out = File(System.getProperty("wta.demoOutDir") ?: "build/outputs/demo").apply { mkdirs() }
            apk.copyTo(File(out, "LocalMedia-$target.apk"), overwrite = true)
        }
    }
}
