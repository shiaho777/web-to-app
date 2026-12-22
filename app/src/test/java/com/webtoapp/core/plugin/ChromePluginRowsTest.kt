package com.webtoapp.core.plugin

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.webtoapp.core.extension.ExtensionModule
import com.webtoapp.core.extension.ModuleSourceType
import com.webtoapp.core.extension.ModuleVersion
import com.webtoapp.core.extension.UrlMatchRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ChromePluginRowsTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun resetStore() {
        PluginStore.release()
        File(context.filesDir, PluginStore.STATE_FILE).delete()
        File(context.filesDir, PluginStore.PLUGINS_DIR).deleteRecursively()
        File(context.filesDir, "extensions").deleteRecursively()
        File(context.filesDir, "extension_modules").deleteRecursively()
    }

    @After
    fun releaseStore() {
        PluginStore.release()
    }

    @Test
    fun `one extension with several content scripts is one plugin row`() = runBlocking<Unit> {
        val store = PluginStore.getInstance(context)
        store.awaitLoaded()
        val result = PluginImporter(context).installChromeRecords(
            listOf(
                chromeModule("e_cs_0", "Dark Reader [1]", popup = "popup.html", background = "bg.js"),
                chromeModule("e_cs_1", "Dark Reader [2]"),
                chromeModule("e_cs_2", "Dark Reader [3]")
            )
        )
        assertThat(result).isInstanceOf(PluginImporter.ImportResult.Success::class.java)
        val chrome = store.plugins.value.filter { it.kind == PluginKind.CHROME_EXTENSION }
        assertThat(chrome).hasSize(1)
        assertThat(chrome.single().id).isEqualTo("e_cs_0")
        assertThat(chrome.single().name).isEqualTo("Dark Reader")
        assertThat(chrome.single().chromeExtId).isEqualTo("ext")
        assertThat(chrome.single().popupPath).isEqualTo("popup.html")
        assertThat(chrome.single().backgroundScript).isEqualTo("bg.js")
        assertThat(chrome.single().manifestJson).contains("Dark Reader")
        assertThat(chrome.single().matches.map { it.pattern })
            .containsExactly("https://example.com/*")
        assertThat(store.effectiveIds(true, emptyList())).contains("e_cs_0")
    }

    @Test
    fun `a second copy of another directory stays its own row`() = runBlocking<Unit> {
        val store = PluginStore.getInstance(context)
        store.awaitLoaded()
        PluginImporter(context).installChromeRecords(
            listOf(chromeModule("e_cs_0", "Dark Reader", extId = "ext-a"))
        )
        PluginImporter(context).installChromeRecords(
            listOf(
                chromeModule("f_cs_0", "Dark Reader [1]", extId = "ext-b"),
                chromeModule("f_cs_1", "Dark Reader [2]", extId = "ext-b")
            )
        )
        val ids = store.plugins.value
            .filter { it.kind == PluginKind.CHROME_EXTENSION }
            .map { it.chromeExtId }
        assertThat(ids).containsExactly("ext-a", "ext-b")
    }

    @Test
    fun `load folds sibling rows and reads popup from the unpacked extension`() = runBlocking<Unit> {
        File(context.filesDir, "extensions/ext").mkdirs()
        File(context.filesDir, "extensions/ext/manifest.json").writeText(
            """
            {"name":"Dark Reader","version":"1.0",
             "action":{"default_popup":"popup.html"},
             "background":{"service_worker":"bg.js"},
             "options_ui":{"page":"options.html"}}
            """.trimIndent()
        )
        writeChromeState(
            listOf(
                chromePlugin("ext_cs_0", "Dark Reader [1]"),
                chromePlugin("ext_cs_1", "Dark Reader [2]"),
                chromePlugin("ext_cs_2", "Dark Reader [3]")
            ),
            enabled = listOf("ext_cs_2")
        )
        val store = PluginStore.getInstance(context)
        store.awaitLoaded()
        val chrome = store.plugins.value.filter { it.kind == PluginKind.CHROME_EXTENSION }
        assertThat(chrome.map { it.id }).containsExactly("ext_cs_0")
        assertThat(chrome.single().name).isEqualTo("Dark Reader")
        assertThat(chrome.single().popupPath).isEqualTo("popup.html")
        assertThat(chrome.single().backgroundScript).isEqualTo("bg.js")
        assertThat(chrome.single().optionsPagePath).isEqualTo("options.html")
        assertThat(chrome.single().manifestJson).contains("default_popup")
        val builtIns = store.builtInPlugins.value.map { it.id }
        assertThat(builtIns).contains("builtin-dark-mode")
        assertThat(store.effectiveIds(true, emptyList()))
            .containsExactlyElementsIn(builtIns + "ext_cs_0").inOrder()
        assertThat(store.getPlugin("ext_cs_2")?.id).isEqualTo("ext_cs_0")
        assertThat(store.getPluginsByIds(listOf("ext_cs_1", "ext_cs_0")).map { it.id })
            .containsExactly("ext_cs_0")
        assertThat(store.effectiveIds(true, listOf("ext_cs_1", "ext_cs_2")))
            .containsExactly("ext_cs_0")
    }

    @Test
    fun `deleting one sibling removes the extension and its files`() = runBlocking<Unit> {
        val extDir = File(context.filesDir, "extensions/ext")
        extDir.mkdirs()
        File(extDir, "manifest.json").writeText("""{"name":"Dark Reader","version":"1"}""")
        writeChromeState(
            listOf(
                chromePlugin("ext_cs_0", "Dark Reader [1]"),
                chromePlugin("ext_cs_1", "Dark Reader [2]")
            ),
            enabled = listOf("ext_cs_0", "ext_cs_1")
        )
        val store = PluginStore.getInstance(context)
        store.awaitLoaded()
        assertThat(store.removePlugin("ext_cs_1")).isTrue()
        assertThat(store.plugins.value.filter { it.kind == PluginKind.CHROME_EXTENSION }).isEmpty()
        assertThat(store.getPlugin("ext_cs_0")).isNull()
        assertThat(extDir.exists()).isFalse()
        assertThat(store.effectiveIds(true, emptyList())).doesNotContain("ext_cs_0")
        assertThat(store.effectiveIds(true, emptyList())).doesNotContain("ext_cs_1")
    }

    @Test
    fun `collapse keeps the first row and maps the others onto it`() {
        val rows = listOf(
            chromePlugin("ext_cs_0", "Dark Reader [1]"),
            chromePlugin("ext_cs_1", "Dark Reader [2]", popup = "popup.html"),
            Plugin(id = "script", name = "Script", kind = PluginKind.USERSCRIPT)
        )
        val collapsed = collapseChromePlugins(rows)
        assertThat(collapsed.plugins.map { it.id }).containsExactly("ext_cs_0", "script").inOrder()
        assertThat(collapsed.plugins.first().name).isEqualTo("Dark Reader")
        assertThat(collapsed.plugins.first().popupPath).isEqualTo("popup.html")
        assertThat(collapsed.aliases).containsEntry("ext_cs_1", "ext_cs_0")
        assertThat(collapsed.changed).isTrue()
        val again = collapseChromePlugins(
            collapsed.plugins, collapsed.aliases
        )
        assertThat(again.changed).isFalse()
    }

    @Test
    fun `working copy drops a deleted row during a drag and keeps the drag order`() {
        val a = Plugin(id = "a", name = "A")
        val b = Plugin(id = "b", name = "B")
        val c = Plugin(id = "c", name = "C")
        assertThat(
            syncPluginWorkingCopy(listOf(c, a, b), listOf(a, c), holdWorkingOrder = true).map { it.id }
        ).containsExactly("c", "a").inOrder()
        assertThat(releasePluginOrderHold(listOf("b", "a"), listOf("a", "b"), dragging = false))
            .containsExactly("b", "a").inOrder()
        assertThat(releasePluginOrderHold(listOf("b", "a"), listOf("b", "a"), dragging = false)).isNull()
        assertThat(releasePluginOrderHold(listOf("b", "a"), listOf("a"), dragging = false)).isNull()
        assertThat(releasePluginOrderHold(listOf("b", "a"), listOf("a", "b"), dragging = true))
            .containsExactly("b", "a").inOrder()
        assertThat(
            syncPluginWorkingCopy(listOf(b, a), listOf(a, b), holdWorkingOrder = true).map { it.id }
        ).containsExactly("b", "a").inOrder()
        assertThat(
            syncPluginWorkingCopy(listOf(b, a), listOf(a, b), holdWorkingOrder = false).map { it.id }
        ).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `load repairs a legacy store install whose directory name differs`() = runBlocking<Unit> {
        val legacyDir = File(context.filesDir, "extensions/legacy-store-dir").apply { mkdirs() }
        File(legacyDir, "manifest.json").writeText(
            """
            {
              "manifest_version": 3,
              "name": "Keyed Extension",
              "version": "1.0",
              "key": "$FIXTURE_KEY",
              "action": {"default_popup": "popup.html"},
              "options_ui": {"page": "options.html"},
              "background": {"service_worker": "background.js"},
              "content_scripts": [{"matches": ["https://www.example.com/*"], "js": ["content.js"]}]
            }
            """.trimIndent()
        )
        File(legacyDir, "content.js").writeText("console.log('x')")
        writeChromeState(
            listOf(
                Plugin(
                    id = "legacy_cs_0",
                    name = "Keyed Extension",
                    kind = PluginKind.CHROME_EXTENSION,
                    chromeExtId = FIXTURE_ID
                )
            ),
            enabled = listOf("legacy_cs_0")
        )

        val store = PluginStore.getInstance(context)
        store.awaitLoaded()

        val chrome = store.plugins.value.single { it.kind == PluginKind.CHROME_EXTENSION }
        assertThat(chrome.manifestJson).contains("Keyed Extension")
        assertThat(chrome.popupPath).isEqualTo("popup.html")
        assertThat(chrome.optionsPagePath).isEqualTo("options.html")
        assertThat(chrome.backgroundScript).isEqualTo("background.js")
        assertThat(chrome.matches.map { it.pattern }).containsExactly("https://www.example.com/*")
    }

    private fun chromeModule(
        id: String,
        name: String,
        extId: String = "ext",
        popup: String = "",
        background: String = ""
    ) = ExtensionModule(
        id = id,
        name = name,
        sourceType = ModuleSourceType.CHROME_EXTENSION,
        chromeExtId = extId,
        popupPath = popup,
        backgroundScript = background,
        manifestJson = """{"name":"Dark Reader"}""",
        urlMatches = listOf(UrlMatchRule(pattern = "https://example.com/*")),
        version = ModuleVersion(name = "4.9")
    )

    private fun writeChromeState(records: List<Plugin>, enabled: List<String>) {
        val gson = Gson()
        val root = JsonObject()
        val order = JsonArray()
        val enabledJson = JsonArray()
        val chrome = JsonArray()
        records.forEach {
            order.add(it.id)
            chrome.add(gson.toJsonTree(it))
        }
        enabled.forEach { enabledJson.add(it) }
        root.add("order", order)
        root.add("enabled", enabledJson)
        root.add("chromeRecords", chrome)
        File(context.filesDir, PluginStore.STATE_FILE).writeText(gson.toJson(root))
    }

    private fun chromePlugin(id: String, name: String, popup: String = "") = Plugin(
        id = id,
        name = name,
        kind = PluginKind.CHROME_EXTENSION,
        chromeExtId = "ext",
        popupPath = popup
    )

    private companion object {
        const val FIXTURE_KEY =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAu4wD92pRNqYR4URtq7XxAnR9bWB7" +
                "YqY3uGP64eYFqVgX0yY5Ge+oJZ6y5c4wvepijnQZe37sYPWWXXtcSm0L/ry2Rn5LOLRbi2W" +
                "YrXHgR8SzxrwQsHu88ruM7y0OhvgN7UpH+nDfeNDk1GQmyZ8zXGCw/NzL503FiI3k5ZiK+3A" +
                "xrUjlrZnSmALbOm6GCTwSZm9UY5Wuc+WaubuhrrW82qi3oPnEFiMy4VMSsosInkskbs0A5hz" +
                "5s+tIzcqZn2YZF47krHBopbgl1Y0EShXe/GsXRBsIy00I0H+8Hry4+d2eI+g1ootX0H0/NWo" +
                "PWJglDn+z1Dwtsl//RdOS+6UxDwIDAQAB"
        const val FIXTURE_ID = "gooibnpodkckifdenemmdmpfjhcbidib"
    }
}
