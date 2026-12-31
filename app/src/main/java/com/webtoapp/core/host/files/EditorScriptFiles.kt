package com.webtoapp.core.host.files

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.dao.ProjectScriptSources
import com.webtoapp.data.model.WebApp
import java.io.File

internal class EditorScriptFiles(private val context: Context, private val previous: WebApp?) {
    private val created = mutableListOf<File>()

    fun prepare(app: WebApp): WebApp {
        val scripts = app.webViewConfig.injectScripts.mapIndexed { index, script ->
            if (script.code.length <= UserScriptStorage.EXTERNAL_STORAGE_THRESHOLD ||
                UserScriptStorage.isFileReference(script.code)
            ) return@mapIndexed script
            val prior = previous?.webViewConfig?.injectScripts?.getOrNull(index)?.code
            if (prior != null && UserScriptStorage.isFileReference(prior) &&
                UserScriptStorage.loadScriptCode(context, prior) == script.code
            ) return@mapIndexed script.copy(code = prior)

            val directory = File(context.filesDir, "user_scripts")
            directory.mkdirs()
            val file = File.createTempFile("script_${app.id}_edit_", ".js", directory)
            created += file
            file.writeText(script.code)
            script.copy(code = UserScriptStorage.FILE_REF_PREFIX + file.name)
        }
        return app.copy(webViewConfig = app.webViewConfig.copy(injectScripts = scripts))
    }

    fun discard() = created.forEach(::remove)

    companion object {
        private fun references(app: WebApp) = references(ProjectScriptSources(app.webViewConfig, app.multiWebConfig))

        private fun references(app: ProjectScriptSources) = (app.webViewConfig.injectScripts +
            app.multiWebConfig?.sites.orEmpty().flatMap { it.webViewConfig?.injectScripts.orEmpty() })
            .map { it.code }
            .filter(UserScriptStorage::isFileReference)
            .toSet()

        fun replaced(previous: WebApp, saved: WebApp): Set<String> =
            references(previous) - references(saved)

        fun deleteForApp(context: Context, id: Long, remaining: List<WebApp>) =
            deleteForApps(context, setOf(id), remaining)

        fun deleteForApps(context: Context, ids: Set<Long>, remaining: List<WebApp>): Boolean {
            val dir = File(context.filesDir.canonicalFile, "user_scripts")
            if (!dir.exists()) return true
            if (dir.canonicalFile != dir) return false
            val retained = remaining.asSequence().flatMap { references(it) }
                .map { it.removePrefix(UserScriptStorage.FILE_REF_PREFIX).trim() }.toSet()
            val files = dir.listFiles() ?: return false
            var complete = true
            for (file in files) {
                val name = file.name
                if (!name.startsWith("script_") || name in retained) continue
                val owner = name.removePrefix("script_").substringBefore('_').toLongOrNull() ?: continue
                if (owner in ids && name.startsWith("script_${owner}_") && file.isFile && !file.delete()) {
                    AppLogger.w("EditorSave", "Could not remove ${file.name}")
                    complete = false
                }
            }
            return complete
        }

        fun removeUnused(context: Context, candidates: Set<String>, apps: List<ProjectScriptSources>) {
            if (candidates.isEmpty()) return
            val unused = candidates - apps.flatMap { references(it) }.toSet()
            val directory = File(context.filesDir, "user_scripts")
            for (reference in unused) {
                val name = reference.removePrefix(UserScriptStorage.FILE_REF_PREFIX)
                if (name.matches(Regex("script_[0-9]+_edit_[a-zA-Z0-9-]+\\.js"))) remove(File(directory, name))
            }
        }

        private fun remove(file: File) {
            if (file.exists() && !file.delete()) AppLogger.w("EditorSave", "Could not delete unused script")
        }
    }
}
