package com.webtoapp.util

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object HtmlProjectHelper {

    private const val TAG = "HtmlProjectHelper"

    fun detectFileType(fileName: String): HtmlFileType = when {
        fileName.endsWith(".html", ignoreCase = true) ||
        fileName.endsWith(".htm", ignoreCase = true) -> HtmlFileType.HTML
        fileName.endsWith(".css", ignoreCase = true) -> HtmlFileType.CSS
        fileName.endsWith(".js", ignoreCase = true) ||
        fileName.endsWith(".mjs", ignoreCase = true) -> HtmlFileType.JS
        else -> HtmlFileType.OTHER
    }

    internal class ProjectFiles(files: List<HtmlFile>) {
        val html = mutableListOf<HtmlFile>()
        val css = mutableListOf<HtmlFile>()
        val js = mutableListOf<HtmlFile>()
        val other = mutableListOf<HtmlFile>()

        init {
            for (file in files) {
                val type = detectFileType(file.name).takeUnless { it == HtmlFileType.OTHER } ?: file.type
                when (type) {
                    HtmlFileType.HTML -> html += file
                    HtmlFileType.CSS -> css += file
                    HtmlFileType.JS -> js += file
                    else -> other += file
                }
            }
        }

        val hasModules get() = js.any { it.name.endsWith(".mjs", ignoreCase = true) }
        fun exceedsInlineLimit() = exceedsInlineSizeLimit(html, css, js)
    }

    internal fun exceedsInlineSizeLimit(vararg groups: List<HtmlFile>): Boolean {
        val limit = 2L * 1024 * 1024
        var total = 0L
        for (files in groups) {
            for (file in files) {
                val size = java.io.File(file.path).length()
                if (size > limit) return true
                total += size
                if (total > limit * 3) return true
            }
        }
        return false
    }

    suspend fun processAndSaveFiles(
        context: Context,
        files: List<HtmlFile>,
        projectId: String
    ): List<HtmlFile> = withContext(Dispatchers.IO) {

        val project = ProjectFiles(files)
        val htmlFiles = project.html
        val cssFiles = project.css
        val jsFiles = project.js
        val otherFiles = project.other

        if (project.hasModules || project.exceedsInlineLimit()) {
            return@withContext saveAllWithoutInlining(files, context, projectId)
        }

        val cssContent = cssFiles.mapNotNull { cssFile ->
            try {
                val file = java.io.File(cssFile.path)
                if (file.exists() && file.canRead()) {
                    HtmlProjectProcessor.readFileWithEncoding(file, null)
                } else null
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to read CSS file: ${cssFile.path}", e)
                null
            }
        }.joinToString("\n\n")

        val jsContent = jsFiles.mapNotNull { jsFile ->
            try {
                val file = java.io.File(jsFile.path)
                if (file.exists() && file.canRead()) {
                    HtmlProjectProcessor.readFileWithEncoding(file, null)
                } else null
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to read JS file: ${jsFile.path}", e)
                null
            }
        }.joinToString("\n\n")

        val processedHtmlFiles = htmlFiles.mapNotNull { htmlFile ->
            try {
                val sourceFile = java.io.File(htmlFile.path)
                if (!sourceFile.exists() || !sourceFile.canRead()) {
                    AppLogger.e(TAG, "HTML file does not exist or cannot be read: ${htmlFile.path}")
                    return@mapNotNull null
                }

                var htmlContent = HtmlProjectProcessor.readFileWithEncoding(sourceFile, null)
                htmlContent = HtmlProjectProcessor.processHtmlContent(
                    htmlContent = htmlContent,
                    cssContent = cssContent.takeIf { it.isNotBlank() },
                    jsContent = jsContent.takeIf { it.isNotBlank() },
                    fixPaths = true
                )

                val savedPath = HtmlStorage.saveProcessedHtml(context, htmlContent, htmlFile.name, projectId)
                if (savedPath != null) {
                    AppLogger.d(TAG, "HTML file saved (inlined CSS/JS): ${htmlFile.name}")
                    htmlFile.copy(path = savedPath)
                } else {
                    AppLogger.e(TAG, "Cannot save processed HTML file: ${htmlFile.name}")
                    null
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to process HTML file: ${htmlFile.path}", e)
                null
            }
        }

        val savedCssFiles = cssFiles.mapNotNull { file ->
            try {
                val savedPath = HtmlStorage.saveFromTempFile(context, file.path, file.name, projectId)
                if (savedPath != null) {
                    AppLogger.d(TAG, "CSS file saved independently: ${file.name}")
                    file.copy(path = savedPath)
                } else null
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to save CSS file: ${file.path}", e)
                null
            }
        }

        val savedJsFiles = jsFiles.mapNotNull { file ->
            try {
                val savedPath = HtmlStorage.saveFromTempFile(context, file.path, file.name, projectId)
                if (savedPath != null) {
                    AppLogger.d(TAG, "JS file saved independently: ${file.name}")
                    file.copy(path = savedPath)
                } else null
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to save JS file: ${file.path}", e)
                null
            }
        }

        val savedOtherFiles = otherFiles.mapNotNull { file ->
            val savedPath = HtmlStorage.saveFromTempFile(context, file.path, file.name, projectId)
            if (savedPath != null) file.copy(path = savedPath) else null
        }

        processedHtmlFiles + savedCssFiles + savedJsFiles + savedOtherFiles
    }

    fun saveAllWithoutInlining(
        files: List<HtmlFile>,
        context: Context,
        projectId: String
    ): List<HtmlFile> {
        return files.mapNotNull { file ->
            try {
                val savedPath = HtmlStorage.saveFromTempFile(context, file.path, file.name, projectId)
                if (savedPath != null) {
                    AppLogger.d(TAG, "File saved (no inlining): ${file.name}")
                    file.copy(path = savedPath)
                } else {
                    AppLogger.e(TAG, "Cannot save file: ${file.name}")
                    null
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to save file: ${file.path}", e)
                null
            }
        }
    }

    suspend fun copyBuildOutputToStorage(
        context: Context,
        outputPath: String,
        projectId: String,
        requireAllFiles: Boolean = false
    ): List<HtmlFile> = withContext(Dispatchers.IO) {
        val outputDir = java.io.File(outputPath)
        if (!outputDir.exists() || !outputDir.isDirectory) {
            throw Exception("Build output directory not found: $outputPath")
        }

        val files = mutableListOf<HtmlFile>()
        outputDir.walkTopDown().forEach { file ->
            val relativePath = file.relativeTo(outputDir).path
            if (relativePath.startsWith(".changes/") || relativePath == ".changes") return@forEach
            if (file.isFile) {
                val savedPath = HtmlStorage.saveFromTempFile(context, file.absolutePath, relativePath, projectId)
                if (savedPath != null) {
                    files.add(HtmlFile(name = relativePath, path = savedPath, type = detectFileType(file.name)))
                } else if (requireAllFiles) {
                    throw java.io.IOException("Could not copy project file: $relativePath")
                }
            }
        }
        files
    }
}
