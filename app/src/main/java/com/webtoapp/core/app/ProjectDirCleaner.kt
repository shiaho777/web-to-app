package com.webtoapp.core.app

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import java.io.File

internal fun WebApp.projectDirectory(root: File): File? {
    fun resolve(folder: String, id: String?): File? {
        if (id.isNullOrBlank() || id == "." || id == ".." || File(id).name != id) return null
        return File(File(root, folder), id).takeIf { it.canonicalFile == it }
    }

    return when (appType) {
        AppType.WORDPRESS -> resolve("wordpress_projects", wordpressConfig?.projectId)
        AppType.NODEJS_APP -> resolve("nodejs_projects", nodejsConfig?.projectId)
        AppType.PHP_APP -> resolve("php_projects", phpAppConfig?.projectId)
        AppType.PYTHON_APP -> resolve("python_projects", pythonAppConfig?.projectId)
        AppType.GO_APP -> resolve("go_projects", goAppConfig?.projectId)
        AppType.HTML, AppType.FRONTEND, AppType.MULTI_WEB -> {
            val id = multiWebConfig?.projectId?.takeIf { appType == AppType.MULTI_WEB && it.isNotBlank() }
                ?: htmlConfig?.projectId?.takeIf { it.isNotBlank() }
            if (id == null) {
                val dir = htmlConfig?.projectDir?.let(::File) ?: return null
                resolve("html_projects", dir.name)?.takeIf { it == dir.canonicalFile }
            } else {
                val html = resolve("html_projects", id) ?: return null
                if (appType == AppType.FRONTEND && !html.exists()) resolve("frontend_builds", id) else html
            }
        }
        AppType.WEB, AppType.IMAGE, AppType.VIDEO, AppType.GALLERY -> null
    }
}

object ProjectDirCleaner {
    private const val TAG = "ProjectDirCleaner"

    fun deleteForApp(context: Context, app: WebApp, remaining: List<WebApp> = emptyList()): List<File> =
        deleteForApps(context, listOf(app), remaining).deleted

    internal data class Cleanup(val deleted: List<File>, val complete: Boolean)

    internal fun deleteForApps(context: Context, removed: List<WebApp>, remaining: List<WebApp>): Cleanup {
        val deleted = mutableListOf<File>()
        var complete = true
        try {
            val root = context.filesDir.canonicalFile
            val candidates = removed.mapNotNull { app ->
                val dir = app.projectDirectory(root) ?: return@mapNotNull null
                val borrowed = app.appType == AppType.MULTI_WEB && app.multiWebConfig?.sites.orEmpty().any {
                    it.sourceProjectId == dir.name || it.siteProjectId == dir.name || it.htmlConfig?.projectId == dir.name
                }
                dir.takeUnless { borrowed }
            }.toMutableSet()
            if (candidates.isEmpty()) return Cleanup(emptyList(), true)
            fun protect(folder: String, id: String?) {
                if (!id.isNullOrBlank()) candidates.remove(File(File(root, folder), id))
            }
            for (app in remaining) {
                app.projectDirectory(root)?.let(candidates::remove)
                protect("html_projects", app.wordpressConfig?.sourceProjectId)
                for (site in app.multiWebConfig?.sites.orEmpty()) {
                    protect("html_projects", site.sourceProjectId)
                    protect("html_projects", site.siteProjectId)
                    protect("html_projects", site.htmlConfig?.projectId)
                    protect("html_projects", site.wordpressConfig?.sourceProjectId)
                    protect("frontend_builds", site.sourceProjectId)
                    protect("frontend_builds", site.siteProjectId)
                    protect("frontend_builds", site.htmlConfig?.projectId)
                    protect("nodejs_projects", site.nodejsConfig?.projectId)
                    protect("python_projects", site.pythonAppConfig?.projectId)
                    protect("php_projects", site.phpAppConfig?.projectId)
                    protect("wordpress_projects", site.wordpressConfig?.projectId)
                    protect("go_projects", site.goAppConfig?.projectId)
                }
            }
            for (dir in candidates) {
                if (!dir.isDirectory) continue
                if (deleteTree(dir)) deleted += dir else {
                    complete = false
                    AppLogger.w(TAG, "Failed to delete project directory $dir")
                }
            }
        } catch (error: Exception) {
            AppLogger.e(TAG, "Could not clean up project directories", error)
            complete = false
        }
        return Cleanup(deleted, complete)
    }

    private fun deleteTree(entry: File): Boolean {
        if (entry.canonicalFile == entry && entry.isDirectory) {
            val children = entry.listFiles() ?: return false
            for (child in children) if (!deleteTree(child)) return false
        }
        return entry.delete()
    }
}
