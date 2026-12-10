package com.webtoapp.core.apkbuilder

import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.crypto.CryptoConstants
import com.webtoapp.core.webview.PackagedWebEntryScan
import com.webtoapp.core.webview.PackagedWebMetadata
import com.webtoapp.util.TextFileClassifier
import java.io.File
import java.util.zip.ZipOutputStream

object RuntimeAssetEmbedder {

    data class EmbedConfig(
        val runtimeName: String,
        val assetPrefix: String,
        val excludeDirs: Set<String>,
        val runtimeType: String? = null,

        val fileHook: ((zipOut: ZipOutputStream, assetPath: String, file: File) -> Boolean)? = null,
        val webEntry: String? = null,
        val encryptWebAssets: Boolean = false,
        val excludedRootFiles: Set<String> = emptySet(),
        val excludedRootDirs: Set<String> = emptySet(),
    )

    fun embedProjectFiles(
        zipOut: ZipOutputStream,
        projectDir: File,
        config: EmbedConfig,
        logger: BuildLogger
    ): Pair<Int, Long> {
        AppLogger.d("RuntimeAssetEmbedder", "Embedding ${config.runtimeName} files from: ${projectDir.absolutePath}")

        var fileCount = 0
        var totalSize = 0L
        val webScan = config.webEntry?.let(::PackagedWebEntryScan)

        fun addDirRecursive(dir: File, basePath: String) {
            dir.listFiles()?.forEach { file ->
                if (file.isDirectory && (file.name in config.excludeDirs ||
                        (basePath.isEmpty() && file.name in config.excludedRootDirs))) {
                    return@forEach
                }
                if (basePath.isEmpty() && file.isFile && file.name in config.excludedRootFiles) return@forEach
                val relativePath = "$basePath/${file.name}"
                if (file.isDirectory) {
                    addDirRecursive(file, relativePath)
                } else {
                    try {
                        val assetPath = "${config.assetPrefix}$relativePath"

                        val handled = config.fileHook?.invoke(zipOut, assetPath, file) ?: false
                        if (!handled) {
                            val text = TextFileClassifier.isTextFile(file.name, config.runtimeType)
                            if (webScan != null) {
                                writePackagedWebFile(zipOut, assetPath, file, text)
                            } else if (text) {
                                ZipUtils.writeEntryDeflated(zipOut, assetPath, file.readBytes())
                            } else {
                                ZipUtils.writeEntryStoredSimple(zipOut, assetPath, file.readBytes())
                            }
                        }
                        val suffix = if (handled && config.encryptWebAssets) CryptoConstants.ENCRYPTED_EXTENSION else ""
                        webScan?.add(relativePath.removePrefix("/") + suffix)
                        fileCount++
                        totalSize += file.length()
                    } catch (e: Exception) {
                        AppLogger.w("RuntimeAssetEmbedder",
                            "Failed to embed ${config.runtimeName} file: ${file.absolutePath}", e)
                    }
                }
            }
        }

        addDirRecursive(projectDir, "")
        if (webScan != null && webScan.hasFiles) {
            val root = config.assetPrefix.removePrefix("assets/")
            ZipUtils.writeEntryStoredSimple(zipOut, "assets/${PackagedWebMetadata.path(root)}", webScan.metadata().encode())
        }
        logger.logKeyValue("${config.runtimeName}FilesEmbedded", fileCount)
        logger.logKeyValue("${config.runtimeName}TotalSize", "${totalSize / 1024} KB")

        return fileCount to totalSize
    }

    fun nodeJsConfig(): EmbedConfig = EmbedConfig(
        runtimeName = "nodejs",
        assetPrefix = "assets/nodejs_app",
        excludeDirs = setOf(".git", ".cache", ".next", ".nuxt", "__pycache__"),
        runtimeType = "nodejs"
    )

    fun phpConfig(): EmbedConfig = EmbedConfig(
        runtimeName = "phpApp",
        assetPrefix = "assets/php_app",
        excludeDirs = setOf(".git", "node_modules", ".idea", "__pycache__"),
        runtimeType = "php"
    )

    fun pythonConfig(): EmbedConfig = EmbedConfig(
        runtimeName = "pythonApp",
        assetPrefix = "assets/python_app",
        excludeDirs = setOf("venv", ".venv", "__pycache__", ".git", "node_modules", ".mypy_cache", ".pytest_cache"),
        runtimeType = "python"
    )

    fun goConfig(): EmbedConfig = EmbedConfig(
        runtimeName = "goApp",
        assetPrefix = "assets/go_app",
        excludeDirs = setOf(".git", "vendor", "node_modules"),
        runtimeType = "go",
        fileHook = { zipOut, assetPath, file ->

            if (file.canExecute() && file.length() > 10 * 1024 * 1024) {
                ZipUtils.writeEntryStoredStreaming(zipOut, assetPath, file)
                true
            } else {
                false
            }
        }
    )

    fun frontendConfig(): EmbedConfig = EmbedConfig(
        runtimeName = "frontend",
        assetPrefix = "assets/frontend_app",
        excludeDirs = com.webtoapp.util.ZipProjectImporter.WEB_CONTENT_EXCLUDED_DIRS,
        runtimeType = "nodejs",
        excludedRootFiles = setOf(com.webtoapp.core.shell.GodotAndroidRuntime.packName)
    )

    fun multiWebConfig(): EmbedConfig = EmbedConfig(
        runtimeName = "multiWeb",
        assetPrefix = "assets/html_projects",
        excludeDirs = com.webtoapp.util.ZipProjectImporter.WEB_CONTENT_EXCLUDED_DIRS,
        excludedRootDirs = setOf(com.webtoapp.data.model.MultiWebPicture.DIRECTORY),
        runtimeType = "nodejs"
    )

    fun embedPythonStdlib(
        zipOut: ZipOutputStream,
        pythonLibDir: File,
        logger: BuildLogger
    ): Pair<Int, Long> {
        if (!pythonLibDir.exists() || !pythonLibDir.isDirectory) {
            logger.warn("Python standard library not found: ${pythonLibDir.absolutePath}")
            return 0 to 0L
        }

        logger.section("Embed Python Standard Library")
        var fileCount = 0
        var totalSize = 0L
        val excludeDirs = setOf("__pycache__", "test", "tests", "idle_test", "idlelib", "tkinter", "turtledemo", "turtle")

        fun addDir(dir: File, assetBasePath: String) {
            dir.listFiles()?.forEach { file ->
                if (file.isDirectory && file.name in excludeDirs) return@forEach
                val entryPath = "$assetBasePath/${file.name}"
                if (file.isDirectory) {
                    addDir(file, entryPath)
                } else {
                    try {
                        ZipUtils.writeEntryDeflated(zipOut, entryPath, file.readBytes())
                        fileCount++
                        totalSize += file.length()
                    } catch (e: Exception) {
                        AppLogger.w("RuntimeAssetEmbedder", "Failed to embed Python lib file: ${file.name}", e)
                    }
                }
            }
        }

        addDir(pythonLibDir, "assets/python_runtime/lib")
        logger.logKeyValue("pythonRuntimeFiles", fileCount)
        logger.logKeyValue("pythonRuntimeSize", "${totalSize / 1024} KB")
        return fileCount to totalSize
    }
}

internal fun writePackagedWebFile(zip: ZipOutputStream, path: String, file: File, text: Boolean) {
    if (file.length() > 2L * 1024 * 1024) {
        if (text) ZipUtils.writeEntryDeflatedStreaming(zip, path, file)
        else ZipUtils.writeEntryStoredStreaming(zip, path, file)
    } else if (text) {
        ZipUtils.writeEntryDeflated(zip, path, file.readBytes())
    } else {
        ZipUtils.writeEntryStoredSimple(zip, path, file.readBytes())
    }
}
