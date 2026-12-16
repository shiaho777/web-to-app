package com.webtoapp.core.apkbuilder

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.WebApp

internal fun WebApp.buildMultiWebBlock(
    context: Context?,
    packageName: String,
    isPreview: Boolean = false
): MultiWebBlock {
    val repo = context?.let {
        try {
            org.koin.java.KoinJavaComponent.get<com.webtoapp.data.repository.WebAppRepository>(
                com.webtoapp.data.repository.WebAppRepository::class.java
            )
        } catch (_: Exception) { null }
    }
    val sites = multiWebConfig?.sites?.map { site ->
        val siteShellConfig = if (repo != null && site.sourceAppId > 0) {
            kotlinx.coroutines.runBlocking { repo.getWebApp(site.sourceAppId) }?.let { sourceApp ->
                val resolved = resolveMultiWebSiteSource(sourceApp, parentAppId = this.id, siteName = site.name)
                resolved?.let {
                    runCatching {
                        buildSiteShellConfig(it, packageName, site.id, context, isPreview)
                    }.getOrElse { e ->
                        AppLogger.w("ApkBuilder", "MultiWeb site \"${site.name}\" config skipped (${e.message}), using its URL")
                        null
                    }
                }
            }
        } else null
        val siteAppType = when {
            siteShellConfig != null -> site.appType
            site.appType == "MULTI_WEB" -> "WEB"
            com.webtoapp.data.model.AppType.fromPersistedName(site.appType)?.requiresProcessExec == true -> "WEB"
            else -> site.appType
        }
        com.webtoapp.core.shell.MultiWebSiteShellConfig(
            id = site.id,
            name = site.name,
            url = site.url,
            type = site.type,
            localFilePath = site.localFilePath,
            iconEmoji = site.iconEmoji,
            category = site.category,
            cssSelector = site.cssSelector,
            linkSelector = site.linkSelector,
            enabled = site.enabled,
            sourceAppId = site.sourceAppId,
            sourceProjectId = site.sourceProjectId,
            artwork = site.artwork,
            faviconUrl = site.faviconUrl,
            themeColor = site.themeColor,
            sortIndex = site.sortIndex,
            appType = siteAppType,
            siteProjectId = site.siteProjectId,
            siteShellConfig = siteShellConfig
        )
    } ?: emptyList()
    return MultiWebBlock(
        sites = sites,
        displayMode = multiWebConfig?.displayMode ?: "TABS",
        refreshInterval = multiWebConfig?.refreshInterval ?: 30,
        showSiteIcons = multiWebConfig?.showSiteIcons ?: true,
        cardColumns = com.webtoapp.ui.shell.resolvedGridColumns(
            multiWebConfig?.cardColumns ?: com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_CARD_COLUMNS,
            com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_CARD_COLUMNS,
            com.webtoapp.ui.shell.MULTI_WEB_MAX_CARD_COLUMNS
        ),
        drawerColumns = com.webtoapp.ui.shell.resolvedGridColumns(
            multiWebConfig?.drawerColumns ?: com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_DRAWER_COLUMNS,
            com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_DRAWER_COLUMNS,
            com.webtoapp.ui.shell.MULTI_WEB_MAX_DRAWER_COLUMNS
        ),
        drawerEntry = multiWebConfig?.drawerEntry ?: "FLOATING",
        drawerFabAnchor = multiWebConfig?.drawerFabAnchor ?: "TOP_END",
        cardAspectRatio = com.webtoapp.ui.shell.resolvedCardAspect(multiWebConfig?.cardAspectRatio ?: 0f),
        sitesUseOwnConfig = multiWebConfig?.sitesUseOwnConfig ?: false,
        projectId = multiWebConfig?.projectId ?: "",
        startTab = multiWebConfig?.startTab ?: "LAST",
        startSiteId = multiWebConfig?.startSiteId ?: "",
        appearance = multiWebConfig?.appearance,
        independentSessions = multiWebConfig?.independentSessions ?: false
    )
}

internal data class MultiWebSiteMediaInputs(
    val galleryItems: Map<String, List<com.webtoapp.data.model.GalleryItem>> = emptyMap(),
    val mediaPaths: Map<String, String> = emptyMap()
)

internal fun resolveMultiWebSiteMediaInputs(webApp: WebApp): MultiWebSiteMediaInputs {
    if (webApp.appType != com.webtoapp.data.model.AppType.MULTI_WEB) return MultiWebSiteMediaInputs()
    val sites = webApp.multiWebConfig?.sites.orEmpty().filter { it.enabled && it.sourceAppId > 0 }
    if (sites.isEmpty()) return MultiWebSiteMediaInputs()
    val repo = try {
        org.koin.java.KoinJavaComponent.get<com.webtoapp.data.repository.WebAppRepository>(
            com.webtoapp.data.repository.WebAppRepository::class.java
        )
    } catch (_: Exception) {
        return MultiWebSiteMediaInputs()
    }
    val gallery = mutableMapOf<String, List<com.webtoapp.data.model.GalleryItem>>()
    val media = mutableMapOf<String, String>()
    for (site in sites) {
        val source = try {
            kotlinx.coroutines.runBlocking { repo.getWebApp(site.sourceAppId) }
        } catch (_: Exception) {
            null
        } ?: continue
        when (source.appType) {
            com.webtoapp.data.model.AppType.GALLERY -> {
                source.galleryConfig?.takeUnless { it.useDeviceFolder }?.getSortedItems()?.takeIf { it.isNotEmpty() }?.let {
                    gallery[site.id] = it
                }
            }
            com.webtoapp.data.model.AppType.IMAGE,
            com.webtoapp.data.model.AppType.VIDEO -> {
                val raw = source.mediaConfig?.mediaPath?.takeIf { it.isNotBlank() }
                    ?: source.url.takeIf { it.isNotBlank() }
                    ?: continue
                if (raw.startsWith("http://") || raw.startsWith("https://") ||
                    raw.startsWith("asset://")
                ) {
                    continue
                }
                val file = java.io.File(raw)
                if (file.isFile && file.canRead()) media[site.id] = file.absolutePath
            }
            else -> {}
        }
    }
    return MultiWebSiteMediaInputs(gallery, media)
}

internal fun resolveMultiWebSiteSource(
    sourceApp: WebApp?,
    parentAppId: Long,
    siteName: String
): WebApp? {
    if (sourceApp == null) return null
    if (sourceApp.appType == com.webtoapp.data.model.AppType.MULTI_WEB) {
        AppLogger.w(
            "ApkBuilder",
            "MultiWeb site \"$siteName\" points at another multi-web app " +
                "(id=${sourceApp.id}); nesting is not supported, embedding its URL instead"
        )
        return null
    }
    if (sourceApp.appType.requiresProcessExec) {
        AppLogger.w(
            "ApkBuilder",
            "MultiWeb site \"$siteName\" sources a ${sourceApp.appType.name} app; " +
                "server-runtime sites are not embeddable in multi-web exports, " +
                "embedding its URL instead"
        )
        return null
    }
    if (parentAppId > 0 && sourceApp.id == parentAppId) {
        AppLogger.w(
            "ApkBuilder",
            "MultiWeb site \"$siteName\" points at its own app; self-nesting is not " +
                "supported, embedding its URL instead"
        )
        return null
    }
    return sourceApp
}

internal fun buildSiteShellConfig(
    sourceWebApp: WebApp,
    parentPkg: String,
    siteId: String,
    context: Context?,
    isPreview: Boolean = false
): com.webtoapp.core.shell.ShellConfig {
    require(sourceWebApp.appType != com.webtoapp.data.model.AppType.MULTI_WEB) { "MultiWeb site source cannot be MULTI_WEB" }
    val sitePkg = "${parentPkg}_site_$siteId"
    val apkConfig = sourceWebApp.toApkConfigWithModules(sitePkg, context!!)
    val json = ApkConfigJsonFactory.toShellConfigJson(apkConfig)
    val shell = com.webtoapp.util.GsonProvider.gson.fromJson(json, com.webtoapp.core.shell.ShellConfig::class.java)
    val assetBase = when (sourceWebApp.appType) {
        com.webtoapp.data.model.AppType.HTML, com.webtoapp.data.model.AppType.FRONTEND -> "html"
        com.webtoapp.data.model.AppType.NODEJS_APP -> "nodejs_app"
        com.webtoapp.data.model.AppType.PHP_APP -> "php_app"
        com.webtoapp.data.model.AppType.PYTHON_APP -> "python_app"
        com.webtoapp.data.model.AppType.GO_APP -> "go_app"
        com.webtoapp.data.model.AppType.WORDPRESS -> "wordpress"
        else -> ""
    }
    val siteDirName = if (isPreview) {
        "html_projects/${sourceWebApp.htmlConfig?.projectId ?: siteId}"
    } else {
        "multiweb_$siteId"
    }
    var out = shell.copy(
        siteId = siteId,
        siteDirName = siteDirName,
        siteAssetBase = assetBase,
        packageName = sitePkg,
        multiWebConfig = com.webtoapp.core.shell.MultiWebShellConfig()
    )
    if (sourceWebApp.appType == com.webtoapp.data.model.AppType.GALLERY) {
        out = if (isPreview) {
            out.copy(
                galleryConfig = out.galleryConfig.copy(
                    items = previewGallerySiteItems(sourceWebApp)
                )
            )
        } else {
            out.copy(
                galleryConfig = out.galleryConfig.copy(
                    items = rewriteMultiWebGallerySitePaths(out.galleryConfig.items, siteId)
                )
            )
        }
    }
    if (isPreview && (
        sourceWebApp.appType == com.webtoapp.data.model.AppType.IMAGE ||
            sourceWebApp.appType == com.webtoapp.data.model.AppType.VIDEO
        )
    ) {
        out = out.copy(previewMediaPath = multiWebSitePreviewMediaPath(sourceWebApp))
    }
    return out
}

internal fun multiWebSiteGalleryAssetPrefix(siteId: String) = "multiweb_sites/$siteId/gallery"

internal fun rewriteMultiWebGallerySitePaths(
    items: List<com.webtoapp.core.shell.GalleryShellItem>,
    siteId: String
): List<com.webtoapp.core.shell.GalleryShellItem> {
    val prefix = multiWebSiteGalleryAssetPrefix(siteId)
    return items.mapIndexed { index, item ->
        val ext = if (item.type == "VIDEO") "mp4" else "png"
        item.copy(
            assetPath = "$prefix/item_$index.$ext",
            thumbnailPath = item.thumbnailPath?.let { "$prefix/thumb_$index.jpg" }
        )
    }
}

internal fun previewGallerySiteItems(
    sourceWebApp: WebApp
): List<com.webtoapp.core.shell.GalleryShellItem> {
    val config = sourceWebApp.galleryConfig?.takeUnless { it.useDeviceFolder } ?: return emptyList()
    return config.getSortedItems().map { item ->
        com.webtoapp.core.shell.GalleryShellItem(
            id = item.id,
            assetPath = item.path,
            type = item.type.name,
            name = item.name,
            duration = item.duration,
            thumbnailPath = item.thumbnailPath,
            sortIndex = item.sortIndex,
            createdAt = item.createdAt,
            categoryId = item.categoryId
        )
    }
}

internal fun multiWebSitePreviewMediaPath(sourceWebApp: WebApp): String? {
    if (sourceWebApp.appType != com.webtoapp.data.model.AppType.IMAGE &&
        sourceWebApp.appType != com.webtoapp.data.model.AppType.VIDEO
    ) {
        return null
    }
    val raw = sourceWebApp.mediaConfig?.mediaPath?.takeIf { it.isNotBlank() }
        ?: sourceWebApp.url.takeIf { it.isNotBlank() }
        ?: return null
    if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("asset://")) {
        return null
    }
    val file = java.io.File(raw)
    return if (file.isFile && file.canRead()) file.absolutePath else null
}
