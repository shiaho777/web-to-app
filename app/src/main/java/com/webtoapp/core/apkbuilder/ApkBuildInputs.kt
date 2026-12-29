package com.webtoapp.core.apkbuilder

import com.webtoapp.core.kernel.browserIdentity
import com.webtoapp.core.kernel.projectUserAgent
import android.content.Context
import com.webtoapp.core.golang.GoRuntime
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.nodejs.NodeRuntime
import com.webtoapp.core.php.PhpAppRuntime
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.python.PythonRuntime
import com.webtoapp.core.sample.SampleColors
import com.webtoapp.core.scraper.StaticAssetScraper
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.core.wordpress.WordPressManager
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import kotlinx.coroutines.CancellationException

internal class ApkBuildInputs(private val context: Context, private val app: WebApp) {
    private val type = app.appType
    private val playlist = if (app.bgmEnabled) app.orderedBgmTracks() else emptyList()
    val bgmPlaylistPaths = playlist.map { it.path }
    val bgmCoverPaths = playlist.map { it.coverPath }
    val bgmLrcDataList = playlist.map { it.lrcData }
    val splashMediaPath = app.getSplashMediaPath()
    val errorPageMediaPath = app.webViewConfig.errorPageConfig.customMediaPath
    val announcementIconPath = app.announcement?.customIconPath
        ?.takeIf { it.isNotBlank() && !it.startsWith("data:") && !it.startsWith("http") && !it.startsWith("file://") }
    val mediaContentPath = when (type) {
        AppType.IMAGE, AppType.VIDEO -> app.mediaConfig?.mediaPath?.takeIf { it.isNotBlank() } ?: app.url
        else -> null
    }
    val htmlFiles = when (type) {
        AppType.HTML, AppType.FRONTEND -> app.htmlConfig?.files.orEmpty()
        else -> emptyList()
    }
    private val deviceGallery = type == AppType.GALLERY && app.galleryConfig?.useDeviceFolder == true
    val galleryItems = if (type == AppType.GALLERY && !deviceGallery) app.galleryConfig?.getSortedItems().orEmpty() else emptyList()
    val siteMedia by lazy { resolveMultiWebSiteMediaInputs(app) }
    private val sites = if (type == AppType.MULTI_WEB) app.multiWebConfig?.sites.orEmpty() else emptyList()
    val multiWebProjectDir = if (type == AppType.MULTI_WEB) htmlProject(app.multiWebConfig?.projectId) else null
    val multiWebSiteSourceDirs = sites.mapNotNull { site ->
        if (!site.isWebProject()) return@mapNotNull null
        htmlProject(site.sourceProjectId)?.takeIf { it.isDirectory }?.let { site.id to it }
    }.toMap()

    val projectDir = when (type) {
        AppType.HTML, AppType.FRONTEND -> htmlProject(app.htmlConfig?.projectId)
        AppType.WORDPRESS -> app.wordpressConfig?.projectId?.takeIf { it.isNotBlank() }
            ?.let { WordPressManager.getProjectDir(context, it) }
        AppType.NODEJS_APP -> app.nodejsConfig?.projectId?.takeIf { it.isNotBlank() }
            ?.let { NodeRuntime(context).getProjectDir(it) }
        AppType.PHP_APP -> app.phpAppConfig?.projectId?.takeIf { it.isNotBlank() }
            ?.let { PhpAppRuntime(context).getProjectDir(it) }
        AppType.PYTHON_APP -> app.pythonAppConfig?.projectId?.takeIf { it.isNotBlank() }
            ?.let { PythonRuntime(context).getProjectDir(it) }
        AppType.GO_APP -> app.goAppConfig?.projectId?.takeIf { it.isNotBlank() }
            ?.let { GoRuntime(context).getProjectDir(it) }
        else -> null
    }

    private fun htmlProject(id: String?) = id?.takeIf { it.isNotBlank() }?.let { File(context.filesDir, "html_projects/$it") }

    fun cacheDirectories(staticPackDir: File?): List<File> =
        (listOfNotNull(projectDir, multiWebProjectDir, staticPackDir) + multiWebSiteSourceDirs.values).distinct()

    suspend fun prepareProjects() {
        syncNodeSource()
        projectDir?.let { SampleColors.refresh(context, it) }
        multiWebSiteSourceDirs.values.distinct().forEach { SampleColors.refresh(context, it) }
    }

    private suspend fun syncNodeSource() {
        if (type != AppType.NODEJS_APP || projectDir == null) return
        val config = app.nodejsConfig ?: return
        val runtime = NodeRuntime(context)
        val source = runtime.resolveSourceProjectDir(config.sourceProjectPath) ?: return
        if (source.canonicalFile != projectDir.canonicalFile) runtime.syncProjectFromSource(config.projectId, source)
    }

    fun preflight() = BuildInputPreflightRequest(
        appType = type.name,
        htmlEntryFile = app.htmlConfig?.getValidEntryFile() ?: "index.html",
        mediaContentPath = mediaContentPath,
        htmlFiles = htmlFiles,
        galleryItems = galleryItems,
        galleryUsesDeviceFolder = deviceGallery,
        multiWebSites = sites,
        wordPressProjectDir = projectDir.takeIf { type == AppType.WORDPRESS },
        nodejsProjectDir = projectDir.takeIf { type == AppType.NODEJS_APP },
        phpAppProjectDir = projectDir.takeIf { type == AppType.PHP_APP },
        pythonAppProjectDir = projectDir.takeIf { type == AppType.PYTHON_APP },
        goAppProjectDir = projectDir.takeIf { type == AppType.GO_APP },
        frontendProjectDir = projectDir.takeIf { type == AppType.FRONTEND },
        multiWebProjectDir = multiWebProjectDir,
        multiWebSiteSourceDirs = multiWebSiteSourceDirs,
        networkTrustConfig = app.apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig(),
        phpBinaryPath = if (type == AppType.PHP_APP || type == AppType.WORDPRESS) WordPressDependencyManager.getPhpExecutablePath(context) else null,
        nodeBinaryPath = if (type == AppType.NODEJS_APP) NodeDependencyManager.getNodeLibraryPath(context) else null,
        pythonBinaryPath = if (type == AppType.PYTHON_APP) PythonDependencyManager.getPythonExecutablePath(context) else null,
        muslLinkerPath = if (type == AppType.PYTHON_APP) resolvePythonExportMuslLinker(context)?.absolutePath else null,
        builderMuslLinkerPath = if (type == AppType.PYTHON_APP) PythonDependencyManager.getBuilderMuslLinkerPath(context) else null
    )

    fun verification(apkFile: File, config: ApkConfig, encrypted: Boolean) = ApkArtifactVerificationRequest(
        apkFile = apkFile,
        config = config,
        encryptionEnabled = encrypted,
        htmlFiles = htmlFiles,
        galleryItems = galleryItems,
        multiWebSites = sites,
        wordPressProjectDir = projectDir.takeIf { type == AppType.WORDPRESS },
        nodejsProjectDir = projectDir.takeIf { type == AppType.NODEJS_APP },
        phpAppProjectDir = projectDir.takeIf { type == AppType.PHP_APP },
        pythonAppProjectDir = projectDir.takeIf { type == AppType.PYTHON_APP },
        goAppProjectDir = projectDir.takeIf { type == AppType.GO_APP },
        frontendProjectDir = projectDir.takeIf { type == AppType.FRONTEND },
        multiWebProjectDir = multiWebProjectDir,
        multiWebSiteSourceDirs = multiWebSiteSourceDirs
    )
}

internal fun MultiWebSite.isWebProject() = appType.equals("HTML", true) || appType.equals("FRONTEND", true)

internal fun MultiWebSite.entryInSource(): String =
    localFilePath.trim().replace('\\', '/').trimStart('/').removePrefix("${id.ifBlank { "site" }}/")

internal fun resolvePythonExportMuslLinker(context: Context): File? {
    val manager = PythonDependencyManager
    val linkerName = manager.getMuslLinkerName(manager.getDeviceAbi())
    return File(manager.getPythonDir(context), "lib/$linkerName")
        .takeIf { it.isFile && it.canRead() && it.length() > 1024 }
        ?: manager.getMuslLinkerPath(context)?.let(::File)?.takeIf { it.canRead() }
}

internal suspend fun prepareStaticPack(context: Context, webApp: WebApp, config: ApkConfig): File? =
    if (webApp.appType == AppType.WEB && config.webView.staticAssetPackEnabled) {
        try {
            val targetUrl = webApp.url
            val agent = webApp.webViewConfig.browserIdentity(
                webApp.deviceDisguiseConfig, webApp.apkExportConfig?.isolationConfig.projectUserAgent()
            ).identity.userAgent
            val outDir = File(
                context.cacheDir,
                "static_pack_build/${targetUrl.hashCode().toUInt()}"
            )
            val scraper = StaticAssetScraper()
            val packConfig = StaticAssetScraper.Config(
                url = targetUrl,
                outputDir = outDir,
                includeImages = config.webView.staticAssetPackIncludeImages,
                includeCdn = config.webView.staticAssetPackIncludeCdn,
                maxTotalSize = config.webView.staticAssetPackMaxTotalSizeMb.toLong() * 1024L * 1024L
            )
            when (val result = scraper.scrape(if (agent == null) packConfig else packConfig.copy(userAgent = agent))) {
                is StaticAssetScraper.Result.Success -> {
                    AppLogger.d(
                        "ApkBuilder",
                        "Static asset pack scraped: ${result.fileCount} files, ${result.totalBytes / 1024} KB"
                    )
                    result.outputDir
                }
                is StaticAssetScraper.Result.Error -> {
                    AppLogger.w(
                        "ApkBuilder",
                        "Static asset pack skipped: ${result.message}"
                    )
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(
                "ApkBuilder",
                "Static asset pack scrape failed; continuing without it",
                e
            )
            null
        }
    } else null
