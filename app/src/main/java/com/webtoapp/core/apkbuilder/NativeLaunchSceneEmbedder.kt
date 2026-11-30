package com.webtoapp.core.apkbuilder

import com.webtoapp.core.shell.NativeLaunchScenes
import java.util.zip.ZipOutputStream

internal fun embedNativeLaunchScenes(zip: ZipOutputStream, config: ApkConfig) {
    val document = config.meta.nativeLaunchSceneJson ?: return
    val entries = when (config.appType) {
        "WEB" -> mapOf("" to config.targetUrl)
        "MULTI_WEB" -> config.multiWeb.sites.filter { it.enabled && it.appType == "WEB" }
            .associate { it.id to it.url }
        else -> return
    }
    val written = mutableSetOf<String>()
    for (source in NativeLaunchScenes.parse(document)) {
        val siteId = if (config.appType == "MULTI_WEB" && source.siteId.isBlank()) {
            entries.filterValues { NativeLaunchScenes.keyUrl(it) == source.entry }.keys.singleOrNull()
                ?: continue
        } else source.siteId
        if (NativeLaunchScenes.keyUrl(entries[siteId]) != source.entry) continue
        val scene = source.copy(siteId = siteId)
        val path = NativeLaunchScenes.assetPath(siteId, scene.entry)
        if (written.add(path)) {
            ZipUtils.writeEntryDeflated(zip, "assets/$path", NativeLaunchScenes.encode(scene))
        }
    }
}
