package com.webtoapp.core.backup

import android.content.Context
import com.webtoapp.core.app.projectDirectory
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val BACKUP_SCRIPTS = "resources/scripts/"

private fun WebApp.mapScriptFiles(transform: (String) -> String): WebApp {
    fun WebViewConfig.mapScripts() = copy(injectScripts = injectScripts.map { script ->
        if (UserScriptStorage.isFileReference(script.code)) {
            script.copy(code = UserScriptStorage.FILE_REF_PREFIX + transform(script.code.removePrefix(UserScriptStorage.FILE_REF_PREFIX)))
        } else script
    })
    return copy(
        webViewConfig = webViewConfig.mapScripts(),
        multiWebConfig = multiWebConfig?.copy(sites = multiWebConfig.sites.map { site ->
            site.copy(webViewConfig = site.webViewConfig?.mapScripts())
        })
    )
}

internal fun WebApp.archiveScripts(context: Context, resources: MutableMap<String, String>): WebApp {
    val directory = File(context.filesDir.canonicalFile, "user_scripts")
    val paths = mutableMapOf<String, String>()
    return mapScriptFiles { name ->
        paths.getOrPut(name) {
            val file = File(directory, name)
            if (!name.startsWith("script_") || file.name != name || file.canonicalFile != file ||
                !file.isFile || file.length() == 0L) throw IOException(Strings.projectCopySourceUnavailable)
            val path = "$BACKUP_SCRIPTS${id}_${paths.size}.js"
            resources[path] = file.path
            path
        }
    }
}

internal class ProjectRestore(context: Context) {
    private val root = context.filesDir.canonicalFile
    private val directories = mutableMapOf<Pair<String, String>, File>()
    private val created = mutableListOf<File>()
    val hasProjects get() = directories.isNotEmpty()

    fun restoreScripts(app: WebApp, resources: Map<String, String>, scoped: Boolean): WebApp {
        val restored = mutableMapOf<String, String>()
        return app.mapScriptFiles { path ->
            if (!scoped && !path.startsWith(BACKUP_SCRIPTS)) return@mapScriptFiles path
            restored.getOrPut(path) {
                check(path.startsWith(BACKUP_SCRIPTS)) { Strings.backupInvalidFormat }
                val file = File(resources[path] ?: throw IOException(Strings.backupInvalidFormat))
                val folder = File(root, "user_scripts")
                check(folder.canonicalFile == folder && file.isFile && file.length() > 0L) { Strings.backupInvalidFormat }
                folder.mkdirs()
                val target = File.createTempFile("script_${app.id}_edit_", ".js", folder)
                created += target
                file.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
                target.name
            }
        }
    }

    suspend fun install(
        entries: List<DataBackupManager.PendingLocalEntry>,
        required: Set<Pair<String, String>>,
        reserved: Set<Pair<String, String>>
    ) {
        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            val parts = entry.zipPath.removePrefix("local/files/").split('/', limit = 3)
            check(entry.zipPath.startsWith("local/files/") && parts.size == 3) { Strings.backupInvalidFormat }
            val key = parts[0] to parts[1]
            if (key !in required) continue
            val project = directories.getOrPut(key) {
                val parent = File(root, key.first)
                val original = File(parent, key.second)
                check(parent.parentFile == root && original.parentFile == parent &&
                    original.canonicalFile == original) { Strings.backupInvalidFormat }
                val dir = if (key in reserved || original.exists()) File(parent, UUID.randomUUID().toString()) else original
                check(dir.canonicalFile == dir && dir.mkdirs()) { Strings.fileLibraryIoError }
                created += dir
                dir
            }
            val out = File(project, parts[2])
            check(out.canonicalFile == out && out.startsWith(project) && !out.exists()) { Strings.backupInvalidFormat }
            out.parentFile!!.mkdirs()
            if (!entry.tempFile.renameTo(out)) entry.tempFile.copyTo(out)
        }
    }

    fun rebase(app: WebApp, requireProject: Boolean): WebApp {
        fun id(folder: String, original: String) = directories[folder to original]?.name ?: original
        fun html(config: HtmlConfig): HtmlConfig {
            val dir = directories["html_projects" to config.projectId] ?: return config
            return config.copy(
                projectId = dir.name,
                projectDir = dir.path,
                files = config.files.map { file ->
                    val target = File(dir, file.name)
                    check(target.canonicalFile == target && target.isFile) { Strings.backupInvalidFormat }
                    file.copy(path = target.path)
                }
            )
        }
        val result = app.copy(
            htmlConfig = app.htmlConfig?.let(::html),
            nodejsConfig = app.nodejsConfig?.let { it.copy(projectId = id("nodejs_projects", it.projectId), sourceProjectPath = "") },
            pythonAppConfig = app.pythonAppConfig?.let { it.copy(projectId = id("python_projects", it.projectId), sourceProjectPath = "") },
            phpAppConfig = app.phpAppConfig?.let { it.copy(projectId = id("php_projects", it.projectId)) },
            goAppConfig = app.goAppConfig?.let { it.copy(projectId = id("go_projects", it.projectId)) },
            wordpressConfig = app.wordpressConfig?.let {
                it.copy(projectId = id("wordpress_projects", it.projectId), sourceProjectId = id("html_projects", it.sourceProjectId))
            },
            multiWebConfig = app.multiWebConfig?.let { multi ->
                multi.copy(
                    projectId = id("html_projects", multi.projectId),
                    sites = multi.sites.map { site ->
                        site.copy(
                            sourceProjectId = id("html_projects", site.sourceProjectId),
                            siteProjectId = id("html_projects", site.siteProjectId),
                            htmlConfig = site.htmlConfig?.let(::html),
                            nodejsConfig = site.nodejsConfig?.let { it.copy(projectId = id("nodejs_projects", it.projectId), sourceProjectPath = "") },
                            pythonAppConfig = site.pythonAppConfig?.let { it.copy(projectId = id("python_projects", it.projectId), sourceProjectPath = "") },
                            phpAppConfig = site.phpAppConfig?.let { it.copy(projectId = id("php_projects", it.projectId)) },
                            goAppConfig = site.goAppConfig?.let { it.copy(projectId = id("go_projects", it.projectId)) },
                            wordpressConfig = site.wordpressConfig?.let {
                                it.copy(
                                    projectId = id("wordpress_projects", it.projectId),
                                    sourceProjectId = id("html_projects", it.sourceProjectId)
                                )
                            }
                        )
                    }
                )
            }
        )
        if (result.needsProject()) {
            val folder = result.projectDirectory(root)
            if (requireProject || folder?.exists() == true) {
                check(folder in directories.values) { Strings.backupInvalidFormat }
            }
        }
        return result
    }

    fun discard() {
        for (file in created.asReversed()) {
            if (file.exists() && !file.deleteRecursively()) AppLogger.w("ProjectRestore", "Could not release ${file.name}")
        }
    }
}

internal fun WebApp.needsProject(): Boolean = when (appType) {
    AppType.WEB, AppType.IMAGE, AppType.VIDEO, AppType.GALLERY -> false
    AppType.MULTI_WEB -> !multiWebConfig?.projectId.isNullOrBlank() || !htmlConfig?.projectId.isNullOrBlank()
    else -> true
}

internal fun validateProjectResources(context: Context, app: WebApp, resources: Map<String, String>) {
    val root = context.filesDir.canonicalFile
    val sources = resources.values.toHashSet()
    fun requireFile(path: String?) {
        if (!path.isNullOrBlank() && path !in sources) throw IOException(Strings.projectCopySourceUnavailable)
    }
    requireFile(app.iconPath)
    requireFile(app.splashConfig?.mediaPath)
    requireFile(app.announcement?.customIconPath)
    requireFile(app.webViewConfig.statusBarBackgroundImage)
    requireFile(app.webViewConfig.statusBarBackgroundImageDark)
    requireFile(app.webViewConfig.floatingWindowConfig.minimizedIconPath)
    requireFile(app.webViewConfig.errorPageConfig.customMediaPath)
    app.galleryConfig?.items?.forEach { requireFile(it.path) }
    if (app.appType == AppType.IMAGE || app.appType == AppType.VIDEO) requireFile(app.mediaConfig?.mediaPath ?: app.url)
    app.bgmConfig?.playlist?.filterNot { it.isAsset }?.forEach { requireFile(it.path) }
    app.apkExportConfig?.networkTrustConfig?.customCaCertificates?.forEach { requireFile(it.filePath) }
    val allowed = setOf(
        "app_icons", "website_icons", "splash_media", "gallery_apps", "thumbnails", "media_apps",
        "statusbar_backgrounds", "bgm", "custom_ca", "backup_icons", "backup_splash", "backup_media",
        "backup_gallery", "backup_statusbar", "backup_bgm", "backup_bgm_cover", "backup_bgm_lrc",
        "backup_certs", "backup_multi_web", "backup_announcement", "html_projects"
    )
    for ((key, path) in resources) {
        val file = File(path).canonicalFile
        val folder = file.relativeToOrNull(root)?.invariantSeparatorsPath?.substringBefore('/')
        val valid = if (key.startsWith(BACKUP_SCRIPTS)) folder == "user_scripts" else folder in allowed
        check(valid && file.isFile && file.canRead() && key.split('/').none { it == ".." }) {
            Strings.projectCopySourceUnavailable
        }
    }
}
