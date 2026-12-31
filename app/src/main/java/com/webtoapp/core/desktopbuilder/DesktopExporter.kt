package com.webtoapp.core.desktopbuilder

import android.content.Context
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.apkbuilder.LauncherIcon
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.host.files.ManagedFileLibrary
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class DesktopExporter(private val context: Context) {
    val templates = DesktopTemplates(context)
    val library by lazy { ManagedFileLibrary(context.filesDir, context.getExternalFilesDir(null)) }

    suspend fun build(
        project: DesktopProject,
        target: DesktopTarget,
        onDownload: (TemplateProgress?) -> Unit,
        progress: (String) -> Unit
    ): DocumentSource = withContext(Dispatchers.IO) {
        val app = project.app
        project.problem()?.let { throw IllegalArgumentException(it) }
        com.webtoapp.core.host.html.LegacyHtml.repair(context, app)
        if (project.godot) DesktopGodot.source(context, app, target)
        val options = app.apkExportConfig
        val token = UUID.randomUUID().toString()
        val work = File(context.cacheDir, "desktop-export-$token")
        try {
            LauncherIcon.resolve(
                context, ApkTemplate(context), project.name, app.iconPath,
                options?.iconBackgroundColor, preserveShape = options?.preserveIconShape == true
            ).use { icon ->
                require(app.iconPath.isNullOrBlank() || icon.monogram == null) { Strings.originalAppIconUnavailable }
                val result = templates.use(target, {
                    onDownload(it)
                    val component = it.component.takeIf(String::isNotEmpty)?.let { label -> " · $label" }.orEmpty()
                    progress("${Strings.downloading}$component ${it.percent}% · ${it.host} (${it.attempt}/${it.total})")
                }, engine = project.engine, gecko = project.bundlesBrowser(target)) { template ->
                    onDownload(null)
                    progress(Strings.building)
                    DesktopBuilder(context, progress).export(project, icon.bitmap, template, work)
                }
                currentCoroutineContext().ensureActive()
                val extension = target.archive.substringAfter('.')
                val name = "${project.name}-${project.version}-${target.platform}-${target.architecture}-${token.take(8)}.$extension"
                library.importFile(library.personalRoot, name) { result.inputStream() }
                DocumentSource(File(library.personalRoot, name))
            }
        } finally {
            work.deleteRecursively()
        }
    }
}
