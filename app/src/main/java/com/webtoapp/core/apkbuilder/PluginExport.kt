package com.webtoapp.core.apkbuilder

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.plugin.PluginStore
import com.webtoapp.core.plugin.hasPanelMarkup
import com.webtoapp.data.model.WebApp

internal fun <T> embedPlugins(
    ids: List<String>,
    resolve: (String) -> T?,
): List<T> {
    val out = ArrayList<T>(ids.size)
    for (id in ids) {
        try {
            val item = resolve(id)
            if (item == null) {
                AppLogger.w("ApkBuilder", "Plugin $id is not installed; omitted from the APK")
            } else {
                out.add(item)
            }
        } catch (e: Exception) {
            AppLogger.e("ApkBuilder", "Failed to embed plugin $id", e)
        }
    }
    return out
}

private fun embedOnePlugin(
    plugin: com.webtoapp.core.plugin.Plugin,
    pluginStore: PluginStore,
    extensionFileManager: com.webtoapp.core.extension.ExtensionFileManager,
): EmbeddedPlugin {
    val code = pluginStore.loadPackageCode(plugin)
    val resolvedRequireContents = linkedMapOf<String, String>()
    plugin.requireUrls.forEach { url ->
        extensionFileManager.getCachedRequire(url)?.let { resolvedRequireContents[url] = it }
    }
    val resolvedResources = linkedMapOf<String, String>()
    plugin.resources.forEach { (name, url) ->
        resolvedResources[name] = extensionFileManager.getCachedResource(name, url) ?: url
    }
    return EmbeddedPlugin(
        id = plugin.id,
        name = plugin.name,
        kind = plugin.kind.name,
        description = plugin.description,
        icon = plugin.icon,
        versionName = plugin.versionName,
        authorName = plugin.authorName,
        matches = plugin.matches.map { rule ->
            EmbeddedMatchPattern(
                pattern = rule.pattern,
                regex = rule.isRegex,
                exclude = rule.exclude
            )
        },
        runAt = plugin.runAt.name,
        permissions = plugin.permissions.map { it.name },
        toolbar = plugin.showInToolbar,
        hasPanel = hasPanelMarkup(code.panelHtml),
        entryStyle = plugin.entryStyle.name,
        panelStyle = plugin.panelStyle.name,
        mainJs = code.mainJs,
        css = code.css,
        panelHtml = code.panelHtml,
        gmGrants = plugin.gmGrants,
        requireUrls = plugin.requireUrls,
        requireContents = resolvedRequireContents,
        resources = resolvedResources,
        chromeExtId = plugin.chromeExtId,
        manifestJson = plugin.manifestJson,
        backgroundScript = plugin.backgroundScript,
        popupPath = plugin.popupPath,
        optionsPagePath = plugin.optionsPagePath,
        legacyCompat = plugin.legacyCompat
    )
}

fun WebApp.toApkConfigWithModules(packageName: String, context: Context): ApkConfig {
    val baseConfig = toApkConfig(packageName, context)
    val configured = if (pluginsEnabled) embedConfiguredPlugins(baseConfig, context) else baseConfig
    if (!configured.meta.androidTvMode) return configured
    if (configured.embeddedPlugins.any { it.id == TvApkExport.CURSOR_ID }) return configured
    return configured.copy(plugin = configured.plugin.copy(tvCursor = TvApkExport.cursor(context)))
}

private fun WebApp.embedConfiguredPlugins(baseConfig: ApkConfig, context: Context): ApkConfig {

    val resolved = try {
        val pluginStore = PluginStore.getInstance(context)
        kotlinx.coroutines.runBlocking { pluginStore.awaitLoaded() }
        val ids = pluginStore.effectiveIds(pluginsEnabled, pluginIds)
        val extensionFileManager = com.webtoapp.core.extension.ExtensionFileManager(context)
        val embedded = embedPlugins(ids) { id ->
            val plugin = pluginStore.getPlugin(id) ?: return@embedPlugins null
            embedOnePlugin(plugin, pluginStore, extensionFileManager)
        }
        ids to embedded
    } catch (e: Exception) {
        AppLogger.e("ApkBuilder", "Failed to resolve plugin data", e)
        return baseConfig
    }

    return baseConfig.copy(
        plugin = baseConfig.plugin.copy(
            pluginIds = resolved.first,
            embeddedPlugins = resolved.second
        )
    )
}
