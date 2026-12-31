package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.webview.viewportDocumentScript
import com.webtoapp.core.kernel.pageScript
import android.content.Context
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.extension.ExtensionFileManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.PluginStore
import com.webtoapp.core.webview.ControllerScript
import org.json.JSONArray
import org.json.JSONObject

internal object DesktopFeatures {
    suspend fun install(context: Context, project: DesktopProject, config: JSONObject, bridgeAssets: Boolean) {
        val app = project.app
        val page = config.getJSONObject("page")
        if (app.adBlockEnabled) {
            val rules = linkedSetOf<String>()
            val compiler = AdBlocker()
            for (url in app.adBlockSubscriptions.distinct()) {
                val text = compiler.compileRulesText(context, listOf(url))
                require(text.isNotBlank()) { "${Strings.adBlockSubscriptions} · ${Strings.readFileFailed}" }
                text.lineSequence().filter { it.isNotBlank() }.forEach(rules::add)
            }
            rules.addAll(app.adBlockRules)
            if (rules.isEmpty()) {
                compiler.compileRulesText(context).lineSequence().filter { it.isNotBlank() }.forEach(rules::add)
            }
            page.put("filters", JSONArray(rules.toList()))
        }
        fun script(file: String) = context.assets.open("desktop/$file.js").bufferedReader().use { it.readText() }
        val browser = script("browser")
        val setup = buildString {
            append("function(settings){")
            append("const wtaTones=(").append(script("appearance")).append(")(settings.themeColors);")
            append("const wtaReady=(").append(script("ready")).append(");")
            fun installHook(name: String, argument: String = "settings", prelude: String = "") {
                append("try{").append(prelude).append("\n;(").append(script(name)).append(")(")
                    .append(argument).append(")}catch(error){console.error('WebToApp ")
                    .append(name).append("',error)};")
            }
            if (page.has("content") || page.has("player") || page.has("splash")) installHook("content")
            append(project.browser.pageScript(project.web, app.deviceDisguiseConfig))
            viewportDocumentScript(project.web, desktop = true)?.let { append(it).append("\n;") }
            if (page.has("environment")) installHook("environment")
            installHook("compatibility")
            if (page.has("offline")) installHook("offline", "settings.offline")
            if (page.has("recovery")) installHook("recovery", "settings.recovery")
            if (app.webViewConfig.virtualController.enabled) {
                installHook("controller", "settings.desktop.controller", ControllerScript.start(app.webViewConfig.virtualController))
            }
            append("(").append(browser).append(")(settings,")
        }
        val bridge = page.optJSONObject("desktop")?.optJSONObject("bridge")
        val services = buildString {
            append("function(settings,finder,persistent,session){")
            append("return (").append(script("services")).append(")(settings,finder,persistent,session,{")
            if (bridgeAssets && page.has("staticPack")) append("assets:").append(script("static-pack")).append(",")
            if (page.optJSONObject("desktop")?.has("inbox") == true) append("inbox:").append(script("inbox")).append(",")
            if (bridge?.optBoolean("directory") == true) append("directory:").append(script("directory")).append(",")
            if (bridge?.has("networkScope") == true) append("network:").append(script("bridge-network")).append(",")
            if (page.optJSONObject("desktop")?.has("smart") == true) {
                append("smart:").append(com.webtoapp.core.webview.SmartPageNotifications.script).append(",")
                if (bridge != null) append("reminders:").append(script("reminders"))
            }
            append("})}")
        }
        if (!app.pluginsEnabled || !app.webViewConfig.javaScriptEnabled) {
            config.put("bootstrap", "$setup[],$services)}")
            return
        }
        val store = PluginStore.getInstance(context)
        store.awaitLoaded()
        val files = ExtensionFileManager(context)
        val panelAssets = listOf("panel.css", "panel.js").associateWith { name ->
            val bytes = context.assets.open("plugin-ui/$name").use { it.readBytes() }
            val mime = if (name.endsWith(".js")) "text/javascript" else "text/css"
            "data:$mime;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
        val scripts = mutableListOf<String>()
        val modules = JSONArray()
        val ids = store.effectiveIds(true, app.pluginIds)
        require(ids.isNotEmpty()) { Strings.menuExtensionModules }
        for (id in ids) {
            val plugin = requireNotNull(store.getPlugin(id)) { "${Strings.menuExtensionModules} · $id" }
            val code = store.loadPackageCode(plugin)
            val required = plugin.requireUrls.map { url ->
                requireNotNull(files.getCachedRequire(url)) { "${Strings.readFileFailed} · ${plugin.name}" }
            }
            require(code.mainJs.isNotBlank() || code.css.isNotBlank() || code.panelHtml.isNotBlank()) {
                "${Strings.menuExtensionModules} · ${plugin.name} · ${Strings.readFileFailed}"
            }
            val resources = JSONObject()
            plugin.resources.forEach { (name, url) -> resources.put(name, files.getCachedResource(name, url) ?: url) }
            val matches = JSONArray(plugin.matches.map { match ->
                JSONObject().put("pattern", match.pattern).put("regex", match.isRegex).put("exclude", match.exclude)
            })
            modules.put(JSONObject().put("id", plugin.id).put("name", plugin.name)
                .put("kind", plugin.kind.name).put("runAt", plugin.runAt.name)
                .put("matches", matches).put("css", code.css).put("panel", panelAssets.entries.fold(code.panelHtml) { html, (name, data) ->
                    html.replace("../../plugin-ui/$name", data)
                })
                .put("resources", resources).put("grants", JSONArray(plugin.gmGrants))
                .put("permissions", JSONArray(plugin.permissions.map { it.name }))
                .put("toolbar", plugin.showInToolbar))
            val main = if (id == "builtin-media-downloader" || id == "builtin-find-in-page") {
                code.mainJs.replace("window.NativeBridge", "NativeBridge")
            } else code.mainJs
            val body = (required + main).joinToString("\n;\n")
            scripts.add("function(hcj,GM_getValue,GM_setValue,GM_deleteValue,GM_listValues,GM_addStyle,GM_getResourceURL,GM_getResourceText,GM_registerMenuCommand,GM,unsafeWindow,GM_info,GM_unregisterMenuCommand,GM_addValueChangeListener,GM_removeValueChangeListener,GM_setClipboard,GM_openInTab,GM_notification,NativeBridge){\n$body\n}")
        }
        page.put("modules", modules)
        page.put("modulesTitle", Strings.menuExtensionModules)
        config.put("bootstrap", "$setup[${scripts.joinToString(",")}],$services)}")
    }
}
