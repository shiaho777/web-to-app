package com.webtoapp.ui.screens

import android.content.Context
import android.net.Uri
import com.webtoapp.core.golang.GoRuntime
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.nodejs.NodeRuntime
import com.webtoapp.core.php.PhpAppRuntime
import com.webtoapp.core.python.PythonRuntime
import com.webtoapp.core.wordpress.WordPressManager
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import java.io.File

internal data class AppPreviewSpec(
    val previewFilePath: String? = null,
    val captureUrl: String? = null,
    val liveServerAppType: AppType? = null,
    val details: List<Pair<String, String>> = emptyList()
) {
    val captureKey: String? get() = captureUrl ?: liveServerAppType?.name
}

internal fun resolveAppPreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    return when (app.appType) {
        AppType.WEB -> AppPreviewSpec(captureUrl = app.url.takeIf { it.startsWith("http") })
        AppType.IMAGE -> AppPreviewSpec(previewFilePath = existingFile(app.mediaConfig?.mediaPath)?.absolutePath ?: existingFile(app.url)?.absolutePath)
        AppType.VIDEO -> AppPreviewSpec(previewFilePath = existingFile(app.mediaConfig?.mediaPath)?.absolutePath ?: existingFile(app.url)?.absolutePath)
        AppType.GALLERY -> {
            val firstItem = app.galleryConfig?.getSortedItems()?.firstOrNull()
            val previewFile = existingFile(firstItem?.thumbnailPath) ?: existingFile(firstItem?.path)
            AppPreviewSpec(previewFilePath = previewFile?.absolutePath)
        }
        AppType.HTML,
        AppType.FRONTEND -> resolveHtmlPreviewSpec(context, app)
        AppType.WORDPRESS -> resolveWordPressPreviewSpec(context, app)
        AppType.NODEJS_APP -> resolveNodePreviewSpec(context, app)
        AppType.PHP_APP -> resolvePhpPreviewSpec(context, app)
        AppType.PYTHON_APP -> resolvePythonPreviewSpec(context, app)
        AppType.GO_APP -> resolveGoPreviewSpec(context, app)
        AppType.MULTI_WEB -> resolveMultiWebPreviewSpec(app)
    }
}

internal suspend fun captureAppThumbnail(
    context: Context,
    screenshotService: com.webtoapp.core.stats.WebsiteScreenshotService,
    app: WebApp,
    spec: AppPreviewSpec,
): String? {
    val liveType = spec.liveServerAppType
    if (liveType != null && com.webtoapp.core.stats.LivePreviewServerLauncher.supports(liveType)) {
        var capturedPath: String? = null
        val started = com.webtoapp.core.stats.LivePreviewServerLauncher.withLiveServer(context, app) { liveUrl ->
            capturedPath = screenshotService.captureScreenshot(app.id, liveUrl, app)
        }
        if (started && capturedPath != null) return capturedPath
    }
    return spec.captureUrl?.let { screenshotService.captureScreenshot(app.id, it, app) }
}

private fun resolveHtmlPreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    val config = app.htmlConfig
    val entryFile = config?.getValidEntryFile() ?: "index.html"
    val storedProjectDir = config?.projectId
        ?.takeIf { it.isNotBlank() }
        ?.let { File(context.filesDir, "html_projects/$it") }
        ?.takeIf { it.exists() && it.isDirectory }
    val importedProjectDir = config?.projectDir
        ?.takeIf { it.isNotBlank() }
        ?.let(::File)
        ?.takeIf { it.exists() && it.isDirectory }
    val rootDir = storedProjectDir ?: importedProjectDir
    if (rootDir == null) {
        com.webtoapp.core.logging.AppLogger.w(
            "AppPreviewResolver",
            "HTML preview has no project dir: appId=${app.id}, projectId='${config?.projectId}', projectDir='${config?.projectDir}'"
        )
        return AppPreviewSpec()
    }

    val entry = File(rootDir, entryFile).takeIf { it.exists() && it.isFile }
        ?: findStaticHtmlEntry(rootDir, listOf(""))
        ?: File(rootDir, entryFile)
    return AppPreviewSpec(captureUrl = entry.toFileUrl())
}

private fun resolveWordPressPreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    val config = app.wordpressConfig ?: return AppPreviewSpec()
    val projectId = config.projectId.takeIf { it.isNotBlank() }
    val projectDir = projectId?.let { WordPressManager.getProjectDir(context, it) }?.takeIf { it.exists() }
    val themeScreenshot = projectDir?.let { findWordPressThemeScreenshot(context, it, config.themeName, projectId) }
    val pluginCount = when {
        projectId != null -> WordPressManager.getInstalledPlugins(context, projectId).size
        else -> config.plugins.size
    }
    return AppPreviewSpec(
        previewFilePath = themeScreenshot?.absolutePath,
        liveServerAppType = AppType.WORDPRESS.takeIf { projectDir != null },
        details = listOf(
            Strings.previewLabelTheme to config.themeName.ifBlank { Strings.previewValueDefault },
            Strings.previewLabelPlugins to pluginCount.toString(),
            Strings.previewLabelAdmin to config.adminUser.ifBlank { "admin" }
        )
    )
}

private fun resolveNodePreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    val config = app.nodejsConfig ?: return AppPreviewSpec()
    val runtime = NodeRuntime(context)
    val sourceProjectDir = runtime.resolveSourceProjectDir(config.sourceProjectPath)
    val storedProjectDir = config.projectId.takeIf { it.isNotBlank() }?.let(runtime::getProjectDir)?.takeIf { it.exists() }
    val projectDir = sourceProjectDir ?: storedProjectDir
    val staticEntry = projectDir?.let { findStaticHtmlEntry(it, listOf("dist", "build", "public", "static", "www", "")) }
    if (staticEntry != null) {
        return AppPreviewSpec(captureUrl = staticEntry.toFileUrl())
    }
    return AppPreviewSpec(
        liveServerAppType = AppType.NODEJS_APP.takeIf { projectDir != null },
        details = listOf(
            Strings.previewLabelFramework to config.framework.ifBlank { Strings.previewValueUnknown },
            Strings.previewLabelEntry to config.entryFile.ifBlank { "index.js" }
        )
    )
}

private fun resolvePhpPreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    val config = app.phpAppConfig ?: return AppPreviewSpec()
    val runtime = PhpAppRuntime(context)
    val projectDir = config.projectId.takeIf { it.isNotBlank() }?.let(runtime::getProjectDir)?.takeIf { it.exists() }
    val staticEntry = projectDir?.let { findStaticHtmlEntry(it, listOf("public", "dist", "build", "static", "www", "")) }
    if (staticEntry != null) {
        return AppPreviewSpec(captureUrl = staticEntry.toFileUrl())
    }
    val framework = if (projectDir != null) runtime.detectFramework(projectDir) else config.framework
    val documentRoot = if (projectDir != null) runtime.detectDocumentRoot(projectDir, framework) else config.documentRoot
    val entryFile = if (projectDir != null) runtime.detectEntryFile(projectDir, documentRoot) else config.entryFile.ifBlank { "index.php" }
    return AppPreviewSpec(
        liveServerAppType = AppType.PHP_APP.takeIf { projectDir != null },
        details = listOf(
            Strings.previewLabelFramework to framework.ifBlank { "raw" },
            Strings.previewLabelDocumentRoot to documentRoot.ifBlank { "/" },
            Strings.previewLabelEntry to entryFile
        )
    )
}

private fun resolvePythonPreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    val config = app.pythonAppConfig ?: return AppPreviewSpec()
    val runtime = PythonRuntime(context)
    var projectDir = config.projectId.takeIf { it.isNotBlank() }?.let(runtime::getProjectDir)?.takeIf { it.exists() }

    var entryFile = config.entryFile.ifBlank { "app.py" }
    var framework = config.framework.ifBlank { "raw" }
    if (projectDir != null && !File(projectDir, entryFile).exists()) {

        val detectedFramework = runtime.detectFramework(projectDir)
        val detectedEntry = runtime.detectEntryFile(projectDir, detectedFramework)
        if (File(projectDir, detectedEntry).exists()) {
            framework = detectedFramework
            entryFile = detectedEntry
        } else {

            val pySubDir = projectDir.listFiles()
                ?.filter { it.isDirectory && it.name != "__MACOSX" && it.name != "__pycache__" && !it.name.startsWith("._") && it.name != "venv" && it.name != ".venv" && it.name != ".git" }
                ?.firstOrNull { sub -> sub.listFiles()?.any { it.isFile && it.extension == "py" } == true }
            if (pySubDir != null) {
                projectDir = pySubDir
                framework = runtime.detectFramework(pySubDir)
                entryFile = runtime.detectEntryFile(pySubDir, framework)
            }
        }
    }

    val staticEntry = projectDir?.let { findStaticHtmlEntry(it, listOf("dist", "build", "public", "static", "www", "templates", "")) }
    if (staticEntry != null) {
        return AppPreviewSpec(captureUrl = staticEntry.toFileUrl())
    }
    return AppPreviewSpec(
        liveServerAppType = AppType.PYTHON_APP.takeIf { projectDir != null },
        details = listOf(
            Strings.previewLabelFramework to framework.ifBlank { "raw" },
            Strings.previewLabelEntry to entryFile.ifBlank { "app.py" }
        )
    )
}

private fun resolveGoPreviewSpec(context: Context, app: WebApp): AppPreviewSpec {
    val config = app.goAppConfig ?: return AppPreviewSpec()
    val runtime = GoRuntime(context)
    val projectDir = config.projectId.takeIf { it.isNotBlank() }?.let(runtime::getProjectDir)?.takeIf { it.exists() }
    val staticEntry = projectDir?.let { findStaticHtmlEntry(it, listOf("dist", "build", "public", "static", "web", "www", "")) }
    if (staticEntry != null) {
        return AppPreviewSpec(captureUrl = staticEntry.toFileUrl())
    }
    return AppPreviewSpec(
        liveServerAppType = AppType.GO_APP.takeIf { projectDir != null },
        details = listOf(
            Strings.previewLabelFramework to config.framework.ifBlank { "raw" },
            Strings.previewLabelBinary to config.binaryName.ifBlank { "main" }
        )
    )
}

private fun findStaticHtmlEntry(projectDir: File, preferredDirs: List<String>): File? {
    preferredDirs.forEach { relativeDir ->
        val candidateDir = if (relativeDir.isBlank()) projectDir else File(projectDir, relativeDir)
        if (!candidateDir.exists() || !candidateDir.isDirectory) {
            return@forEach
        }
        val indexFile = File(candidateDir, "index.html")
        if (indexFile.exists() && indexFile.isFile) {
            return indexFile
        }
        val firstHtml = candidateDir.walkTopDown().firstOrNull {
            it.isFile &&
                it.name != "_preview_.html" &&
                (it.extension.equals("html", ignoreCase = true) || it.extension.equals("htm", ignoreCase = true))
        }
        if (firstHtml != null) {
            return firstHtml
        }
    }
    return null
}

private fun findWordPressThemeScreenshot(
    context: Context,
    projectDir: File,
    themeName: String,
    projectId: String?
): File? {
    val themeNames = buildList {
        if (themeName.isNotBlank()) {
            add(themeName)
        }
        if (projectId != null) {
            addAll(WordPressManager.getInstalledThemes(context, projectId))
        }
    }.distinct()
    themeNames.forEach { name ->
        val themeDir = File(projectDir, "wp-content/themes/$name")
        val screenshot = listOf("png", "jpg", "jpeg", "webp")
            .map { ext -> File(themeDir, "screenshot.$ext") }
            .firstOrNull { it.exists() && it.isFile }
        if (screenshot != null) {
            return screenshot
        }
    }
    return null
}

private fun existingFile(path: String?): File? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    return file.takeIf { it.exists() && it.isFile }
}

private fun File.toFileUrl(): String = Uri.fromFile(this).toString()

private fun resolveMultiWebPreviewSpec(app: WebApp): AppPreviewSpec {

    val firstSite = app.multiWebConfig?.sites?.firstOrNull { it.enabled && it.url.isNotBlank() }
    val previewUrl = firstSite?.url?.takeIf { it.startsWith("http") }
    return AppPreviewSpec(captureUrl = previewUrl)
}
