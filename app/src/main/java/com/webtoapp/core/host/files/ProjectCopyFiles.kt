package com.webtoapp.core.host.files

import android.content.Context
import android.system.Os
import com.webtoapp.core.app.projectDirectory
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ProjectCopyFiles(
    private val context: Context?,
    private val progress: (Long) -> Unit
) {
    private val root by lazy { checkNotNull(context).filesDir.canonicalFile }
    private val created = mutableListOf<File>()
    private val copied = mutableMapOf<File, File>()
    private val buffer = ByteArray(128 * 1024)
    private var bytes = 0L
    private var nextReport = 0L

    suspend fun prepare(source: WebApp): WebApp {
        suspend fun duplicateProject(): File {
            val directory = source.projectDirectory(root) ?: missing()
            val folder = directory.parentFile!!.name
            return duplicateDirectory(directory, if (folder == "frontend_builds") "html_projects" else folder)
        }
        val app = when (source.appType) {
            AppType.WEB -> source
            AppType.HTML, AppType.FRONTEND -> source.copy(htmlConfig = remapHtml(source.htmlConfig ?: missing(), duplicateProject()))
            AppType.MULTI_WEB -> {
                val config = source.multiWebConfig ?: missing()
                val id = config.projectId.ifBlank { source.htmlConfig?.projectId.orEmpty() }
                if (id.isEmpty()) source else {
                    val project = duplicateProject()
                    source.copy(
                        multiWebConfig = config.copy(projectId = project.name),
                        htmlConfig = source.htmlConfig?.let { remapHtml(it, project) }
                    )
                }
            }
            AppType.NODEJS_APP -> {
                val config = source.nodejsConfig ?: missing()
                val project = duplicateProject()
                source.copy(nodejsConfig = config.copy(projectId = project.name, sourceProjectPath = ""))
            }
            AppType.PYTHON_APP -> {
                val config = source.pythonAppConfig ?: missing()
                val project = duplicateProject()
                source.copy(pythonAppConfig = config.copy(projectId = project.name, sourceProjectPath = ""))
            }
            AppType.PHP_APP -> {
                val config = source.phpAppConfig ?: missing()
                source.copy(phpAppConfig = config.copy(projectId = duplicateProject().name))
            }
            AppType.GO_APP -> {
                val config = source.goAppConfig ?: missing()
                source.copy(goAppConfig = config.copy(projectId = duplicateProject().name))
            }
            AppType.WORDPRESS -> {
                val config = source.wordpressConfig ?: missing()
                source.copy(wordpressConfig = config.copy(projectId = duplicateProject().name))
            }
            AppType.IMAGE, AppType.VIDEO -> {
                val path = asset(source.mediaConfig?.mediaPath?.ifBlank { null } ?: source.url, "media_apps") ?: missing()
                source.copy(url = path, mediaConfig = source.mediaConfig?.copy(mediaPath = path))
            }
            AppType.GALLERY -> {
                val config = source.galleryConfig ?: missing()
                val items = config.items.map { item ->
                    item.copy(
                        path = asset(item.path, "gallery_apps") ?: missing(),
                        thumbnailPath = asset(item.thumbnailPath, "thumbnails")
                    )
                }
                source.copy(galleryConfig = config.copy(items = items))
            }
        }
        val scripts = app.webViewConfig.injectScripts.map { script ->
            if (!UserScriptStorage.isFileReference(script.code)) script else {
                val file = child("user_scripts", script.code.removePrefix(UserScriptStorage.FILE_REF_PREFIX))
                if (!file.isFile || file.length() == 0L) missing()
                val snapshot = DocumentSource(file)
                val code = file.readText()
                if (!snapshot.matchesFile() || UserScriptStorage.isFileReference(code)) missing()
                script.copy(code = code)
            }
        }
        val view = app.webViewConfig
        return app.copy(
            iconPath = asset(app.iconPath, "app_icons"),
            splashConfig = app.splashConfig?.let { it.copy(mediaPath = asset(it.mediaPath, "splash_media")) },
            announcement = app.announcement?.let { it.copy(customIconPath = asset(it.customIconPath, "app_icons")) },
            webViewConfig = view.copy(
                injectScripts = scripts,
                statusBarBackgroundImage = asset(view.statusBarBackgroundImage, "statusbar_backgrounds"),
                statusBarBackgroundImageDark = asset(view.statusBarBackgroundImageDark, "statusbar_backgrounds"),
                floatingWindowConfig = view.floatingWindowConfig.copy(
                    minimizedIconPath = asset(view.floatingWindowConfig.minimizedIconPath, "app_icons")
                ),
                errorPageConfig = view.errorPageConfig.copy(
                    customMediaPath = asset(view.errorPageConfig.customMediaPath, "media_apps")
                )
            )
        )
    }

    private fun remapHtml(config: HtmlConfig, destination: File): HtmlConfig {
        val files = config.files.map { file ->
            val target = File(destination, file.name).canonicalFile
            if (!target.startsWith(destination) || !target.isFile) missing()
            file.copy(path = target.absolutePath)
        }
        return config.copy(
            projectId = destination.name,
            projectDir = config.projectDir?.let { destination.absolutePath },
            files = files
        )
    }

    private fun child(folder: String, name: String): File {
        if (name.isBlank() || name == "." || name == ".." || File(name).name != name) missing()
        val file = File(File(root, folder), name)
        if (file.canonicalFile != file) missing()
        return file
    }

    private suspend fun duplicateDirectory(source: File, output: String): File {
        if (!source.isDirectory) missing()
        val destination = child(output, UUID.randomUUID().toString())
        destination.parentFile?.mkdirs()
        val links = mutableListOf<Pair<File, File>>()
        suspend fun visit(directory: File, target: File) {
            currentCoroutineContext().ensureActive()
            if (!target.mkdir()) throw IOException(Strings.fileLibraryIoError)
            created += target
            val modified = directory.lastModified()
            val children = directory.listFiles() ?: missing()
            for (entry in children) {
                val out = File(target, entry.name)
                val resolved = entry.canonicalFile
                when {
                    resolved != entry -> {
                        if (!resolved.startsWith(source) || !resolved.exists()) missing()
                        links += out to File(destination, resolved.relativeTo(source).path)
                    }
                    entry.isDirectory -> visit(entry, out)
                    entry.isFile -> copyFile(entry, out)
                    else -> missing()
                }
            }
            if (modified != directory.lastModified()) missing()
        }
        visit(source, destination)
        for ((link, target) in links) {
            currentCoroutineContext().ensureActive()
            Os.symlink(target.relativeTo(link.parentFile!!).path, link.path)
            created += link
        }
        return destination
    }

    private suspend fun asset(path: String?, folder: String): String? {
        if (path.isNullOrBlank()) return null
        val original = File(path.removePrefix("file://"))
        if (!original.isAbsolute) return path
        val source = original.canonicalFile
        if (!source.startsWith(root)) {
            if (original.startsWith(root) || original.startsWith(checkNotNull(context).filesDir)) missing()
            return path
        }
        val parent = source.parentFile ?: missing()
        if (parent.parentFile != root || parent.name !in assetSources.getValue(folder) ||
            original.parentFile?.canonicalFile != parent || original.name != source.name || !source.isFile) missing()
        copied[source]?.let { return it.path }
        val target = child(folder, "copy_${UUID.randomUUID()}.${source.extension.ifEmpty { "bin" }}")
        target.parentFile!!.mkdirs()
        copyFile(source, target)
        copied[source] = target
        return target.path
    }

    private suspend fun copyFile(file: File, target: File) {
        val coroutine = currentCoroutineContext()
        coroutine.ensureActive()
        val snapshot = DocumentSource(file)
        if (!target.createNewFile()) throw IOException(Strings.fileLibraryIoError)
        created += target
        file.inputStream().use { input ->
            target.outputStream().use { output ->
                var written = 0L
                while (true) {
                    coroutine.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    written += count
                    if (written > snapshot.bytes) missing()
                    output.write(buffer, 0, count)
                    bytes += count
                    if (bytes >= nextReport) {
                        progress(bytes)
                        nextReport = bytes + 512 * 1024
                    }
                }
            }
        }
        if (target.length() != snapshot.bytes || !snapshot.matchesFile()) missing()
        if (file.canExecute() && !target.setExecutable(true, true)) throw IOException(Strings.fileLibraryIoError)
    }

    fun discard() {
        for (file in created.asReversed()) {
            if (!file.delete()) AppLogger.w("ProjectCopy", "Failed to release ${file.name}")
        }
    }

    companion object {
        private val copiedAsset = Regex("copy_[a-f0-9-]{36}[.][A-Za-z0-9]+")
        private val assetSources = mapOf(
            "app_icons" to setOf("app_icons", "website_icons", "backup_icons", "backup_announcement"),
            "media_apps" to setOf("media_apps", "backup_media"),
            "gallery_apps" to setOf("gallery_apps", "backup_gallery", "media_apps", "backup_media"),
            "thumbnails" to setOf("thumbnails", "backup_gallery"),
            "splash_media" to setOf("splash_media", "backup_splash"),
            "statusbar_backgrounds" to setOf("statusbar_backgrounds", "backup_statusbar")
        )

        private fun WebApp.assetPaths() = sequenceOf(
            iconPath, splashConfig?.mediaPath, announcement?.customIconPath,
            webViewConfig.statusBarBackgroundImage, webViewConfig.statusBarBackgroundImageDark,
            webViewConfig.floatingWindowConfig.minimizedIconPath, webViewConfig.errorPageConfig.customMediaPath,
            mediaConfig?.mediaPath, url.takeIf { appType == AppType.IMAGE || appType == AppType.VIDEO }
        ).plus(galleryConfig?.items.orEmpty().asSequence().flatMap { sequenceOf(it.path, it.thumbnailPath) })
            .filterNotNull().map { it.removePrefix("file://") }

        fun deleteUnusedCopies(context: Context, app: WebApp, remaining: List<WebApp>) =
            deleteUnusedCopies(context, listOf(app), remaining)

        fun deleteUnusedCopies(context: Context, removed: List<WebApp>, remaining: List<WebApp>): Boolean {
            val root = context.filesDir.canonicalFile
            val retained = remaining.asSequence().flatMap { app ->
                app.assetPaths() + app.multiWebConfig?.sites.orEmpty().asSequence().flatMap { site ->
                    sequenceOf(
                        site.localFilePath, site.url, site.faviconUrl,
                        site.webViewConfig?.statusBarBackgroundImage,
                        site.webViewConfig?.statusBarBackgroundImageDark,
                        site.webViewConfig?.floatingWindowConfig?.minimizedIconPath,
                        site.webViewConfig?.errorPageConfig?.customMediaPath
                    ).filterNotNull()
                }
            }.map { File(it).name }.toSet()
            var complete = true
            for (path in removed.asSequence().flatMap { it.assetPaths() }.distinct()) {
                val file = File(path)
                if (!copiedAsset.matches(file.name) || file.name in retained) continue
                val parent = file.parentFile ?: continue
                if (parent.parentFile != root || parent.name !in assetSources || file.canonicalFile != file) continue
                if (file.isFile && !file.delete()) {
                    AppLogger.w("ProjectCopy", "Could not delete ${file.name}")
                    complete = false
                }
            }
            return complete
        }
    }

    private fun missing(): Nothing = throw IOException(Strings.projectCopySourceUnavailable)
}
