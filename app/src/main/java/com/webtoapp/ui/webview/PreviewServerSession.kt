package com.webtoapp.ui.webview

import android.content.Context
import com.webtoapp.data.model.mediaReadKinds
import android.net.Uri
import com.webtoapp.core.golang.GoDependencyManager
import com.webtoapp.core.golang.GoRuntime
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.nodejs.NodeRuntime
import com.webtoapp.core.php.PhpAppRuntime
import com.webtoapp.core.python.PythonRuntime
import com.webtoapp.core.sample.SampleColors
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.core.shell.findStaticDocumentRoot
import com.webtoapp.core.shell.hasInstalledWordPressDatabase
import com.webtoapp.core.shell.resolveGoBinaryName
import com.webtoapp.core.webview.LocalHttpServer
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.core.wordpress.WordPressManager
import com.webtoapp.core.wordpress.WordPressPhpRuntime
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.NodeJsBuildMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WordPressConfig
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal fun AppType.hasPreviewServer() = when (this) {
    AppType.WORDPRESS, AppType.PHP_APP, AppType.PYTHON_APP, AppType.NODEJS_APP, AppType.GO_APP -> true
    else -> false
}

internal fun previewEntry(directory: File, preferExisting: Boolean, generate: () -> String): String {
    val generated = File(directory, "_preview_.html")
    if (preferExisting) {
        val existing = directory.walkTopDown().firstOrNull {
            it.isFile && it.extension == "html" && it.name != generated.name
        }
        if (existing != null) return existing.relativeTo(directory).path
    }
    generated.writeText(generate())
    return generated.name
}

internal class PreviewServerSession(
    private val context: Context,
    private val app: WebApp,
    private val publish: suspend (ServerPreviewState) -> Unit,
    private val onProjectCreated: suspend (WebApp) -> Unit
) : AutoCloseable {
    private val media = com.webtoapp.core.webview.LocalMediaServer()

    private fun mediaEnvironment(): Map<String, String> {
        val directory = app.webViewConfig.enableNativeBridge && app.webViewConfig.nativeBridgeCapabilities.directory
        val key = if (app.id > 0) "app-${app.id}" else "draft-${app.packageName ?: app.url}"
        return media.start(context, app.apkExportConfig?.runtimePermissions?.mediaReadKinds().orEmpty(), key.takeIf { directory })
    }

    private var stopBackend: (() -> Unit)? = null
    private var staticServer: LocalHttpServer? = null

    suspend fun start(): String? {
        return try {
            when (app.appType) {
                AppType.WORDPRESS -> startWordPress()
                AppType.PHP_APP -> startPhp()
                AppType.PYTHON_APP -> startPython()
                AppType.NODEJS_APP -> startNode()
                AppType.GO_APP -> startGo()
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e("PreviewServer", "Preview failed for ${app.appType}", e)
            fail(when (app.appType) {
                AppType.WORDPRESS -> WordPressPreviewState.Error(e.message ?: Strings.wpServerError, e)
                AppType.PHP_APP -> PhpAppPreviewState.Error(e.message ?: Strings.phpAppServerError, e)
                AppType.PYTHON_APP -> PythonAppPreviewState.Error(e.message ?: Strings.pyPreviewFailed, e)
                AppType.NODEJS_APP -> NodeJsAppPreviewState.Error(e.message ?: Strings.nodePreviewFailed, e)
                AppType.GO_APP -> GoAppPreviewState.Error(e.message ?: Strings.goPreviewFailed, e)
                else -> throw e
            })
        }
    }

    override fun close() {
        val backend = stopBackend
        stopBackend = null
        try {
            staticServer?.stop()
        } finally {
            staticServer = null
            try {
                backend?.invoke()
            } finally {
                media.close()
            }
        }
    }

    private suspend fun fail(state: ServerPreviewState): Nothing? {
        media.close()
        publish(state)
        return null
    }

    private suspend fun serve(directory: File, entry: String = ""): String {
        currentCoroutineContext().ensureActive()
        val server = LocalHttpServer(context)
        staticServer = server
        val url = server.start(directory)
        return if (entry.isEmpty()) url else "$url/${Uri.encode(entry, "/")}"
    }

    private suspend fun syncSource(
        path: String,
        project: File,
        resolve: (String) -> File?,
        sync: suspend (File) -> Unit
    ) {
        if (path.isBlank()) return
        val sampleRoot = File(context.filesDir, "sample_projects")
        val source = File(path)
        if (source.absolutePath.startsWith(sampleRoot.absolutePath + File.separator)) {
            SampleProjectExtractor.extractSampleProject(context, source.name)
        }
        val directory = resolve(path) ?: return
        if (directory.canonicalFile != project.canonicalFile) sync(directory)
    }

    private suspend fun startWordPress(): String? {
        val config = app.wordpressConfig ?: WordPressConfig()
        publish(WordPressPreviewState.CheckingDeps)
        if (!WordPressDependencyManager.isAllReady(context)) {
            publish(WordPressPreviewState.Downloading)
            if (!WordPressDependencyManager.downloadAllDependencies(context)) {
                return fail(WordPressPreviewState.Error(Strings.wpDownloadFailed))
            }
        }
        val project = config.projectId.takeIf { it.isNotEmpty() }?.let {
            WordPressManager.getProjectDir(context, it)
        }
        if (project == null || !File(project, "wp-includes/version.php").isFile) {
            publish(WordPressPreviewState.CreatingProject)
            val id = WordPressManager.createProject(context, config.siteTitle, config.adminUser, config.adminEmail)
                ?: return fail(WordPressPreviewState.Error(Strings.wpProjectCreateFailed))
            onProjectCreated(app.copy(wordpressConfig = config.copy(projectId = id)))
            return null
        }
        publish(WordPressPreviewState.StartingServer)
        SampleColors.refresh(context, project)
        WordPressManager.ensureDbPhpExists(context, project)
        val runtime = WordPressPhpRuntime(context)
        stopBackend = runtime::stopServer
        val port = runtime.startServer(
            project.absolutePath, config.phpPort, config.portConflictMode,
            customPhpExtensions = config.customPhpExtensions,
            envVars = mediaEnvironment()
        )
        if (port <= 0) return fail(WordPressPreviewState.Error(Strings.wpServerError))
        val url = "http://127.0.0.1:$port"
        if (config.autoInstall && !hasInstalledWordPressDatabase(project)) {
            val installed = WordPressManager.autoInstallIfNeeded(
                baseUrl = url,
                siteTitle = config.siteTitle.ifBlank { "My Site" },
                adminUser = config.adminUser.ifBlank { "admin" },
                adminPassword = config.adminPassword.ifBlank { "admin" },
                adminEmail = config.adminEmail.ifBlank { "admin@localhost.local" },
                siteLanguage = config.siteLanguage.ifBlank { "en_US" }
            )
            if (!installed) return fail(WordPressPreviewState.Error(Strings.wpInstallFailed))
        }
        WordPressManager.applyRuntimeConfig(
            context = context,
            phpBinary = runtime.getPhpBinaryPath(),
            projectDir = project,
            siteTitle = config.siteTitle.ifBlank { "My Site" },
            permalinkStructure = config.permalinkStructure,
            siteLanguage = config.siteLanguage.ifBlank { "en_US" },
            themeName = config.themeName,
            activePlugins = config.activePlugins
        )
        return "$url/"
    }

    private suspend fun startPhp(): String? {
        val config = app.phpAppConfig?.takeIf { it.projectId.isNotBlank() }
            ?: return fail(PhpAppPreviewState.Error(Strings.phpAppProjectNotFound))
        publish(PhpAppPreviewState.CheckingDeps)
        if (!WordPressDependencyManager.isPhpReady(context)) {
            publish(PhpAppPreviewState.Downloading)
            if (!WordPressDependencyManager.downloadPhpDependency(context)) {
                return fail(PhpAppPreviewState.Error(Strings.phpAppDownloadFailed))
            }
        }
        val phpAppRuntime = PhpAppRuntime(context)
        val projectDir = phpAppRuntime.getProjectDir(config.projectId)
        if (!projectDir.isDirectory) return fail(PhpAppPreviewState.Error(Strings.phpAppProjectNotFound))
        SampleColors.refresh(context, projectDir)
        var actualDocRoot = config.documentRoot
        var actualEntryFile = config.entryFile
        var actualProjectDir = projectDir
        val docRootDir = if (actualDocRoot.isNotBlank()) File(projectDir, actualDocRoot) else projectDir
        if (!File(docRootDir, actualEntryFile).exists()) {
            var detectedFramework = phpAppRuntime.detectFramework(projectDir)
            var detectedDocRoot = phpAppRuntime.detectDocumentRoot(projectDir, detectedFramework)
            var detectedEntry = phpAppRuntime.detectEntryFile(projectDir, detectedDocRoot)
            val detectedDocRootDir = if (detectedDocRoot.isNotBlank()) File(projectDir, detectedDocRoot) else projectDir
            if (!File(detectedDocRootDir, detectedEntry).exists()) {
                val phpSubDir = projectDir.listFiles()
                    ?.filter { it.isDirectory && it.name != "__MACOSX" && !it.name.startsWith("._") }
                    ?.firstOrNull { sub -> sub.listFiles()?.any { it.isFile && it.extension == "php" } == true }
                if (phpSubDir != null) {
                    actualProjectDir = phpSubDir
                    detectedFramework = phpAppRuntime.detectFramework(phpSubDir)
                    detectedDocRoot = phpAppRuntime.detectDocumentRoot(phpSubDir, detectedFramework)
                    detectedEntry = phpAppRuntime.detectEntryFile(phpSubDir, detectedDocRoot)
                }
            }
            actualDocRoot = detectedDocRoot
            actualEntryFile = detectedEntry
        }

        publish(PhpAppPreviewState.StartingServer)
        stopBackend = phpAppRuntime::stopServer
        val port = phpAppRuntime.startServer(
            projectDir = actualProjectDir.absolutePath,
            documentRoot = actualDocRoot,
            entryFile = actualEntryFile,
            port = config.phpPort,
            portConflictMode = config.portConflictMode,
            envVars = config.envVars + mediaEnvironment(),
            phpExtensions = config.phpExtensions,
            customPhpExtensions = config.customPhpExtensions
        )
        if (port > 0) return "http://127.0.0.1:$port/"
        val message = (phpAppRuntime.serverState.value as? PhpAppRuntime.ServerState.Error)?.message
        return fail(PhpAppPreviewState.Error(message ?: Strings.phpAppServerError))
    }

    private suspend fun startPython(): String? {
        val config = app.pythonAppConfig?.takeIf { it.projectId.isNotBlank() }
            ?: return fail(PythonAppPreviewState.Error(Strings.pyProjectNotFound))
        publish(PythonAppPreviewState.Starting)
        val pythonRuntime = PythonRuntime(context)
        val projectDir = pythonRuntime.getProjectDir(config.projectId)
        syncSource(config.sourceProjectPath, projectDir, pythonRuntime::resolveSourceProjectDir) {
            pythonRuntime.syncProjectFromSource(config.projectId, it)
        }
        if (!projectDir.isDirectory) return fail(PythonAppPreviewState.Error(Strings.pyProjectNotFound))
        var actualProjectDir = projectDir
        SampleColors.refresh(context, projectDir)
        var actualEntryFile = config.entryFile.ifBlank { "app.py" }
        var actualFramework = config.framework.ifBlank { "raw" }
        if (!File(actualProjectDir, actualEntryFile).exists()) {
            val detectedFramework = pythonRuntime.detectFramework(projectDir)
            val detectedEntry = pythonRuntime.detectEntryFile(projectDir, detectedFramework)
            if (File(projectDir, detectedEntry).exists()) {
                actualFramework = detectedFramework
                actualEntryFile = detectedEntry
            } else {
                val pySubDir = projectDir.listFiles()
                    ?.filter { it.isDirectory && it.name != "__MACOSX" && it.name != "__pycache__" && !it.name.startsWith("._") && it.name != "venv" && it.name != ".venv" && it.name != ".git" }
                    ?.firstOrNull { sub ->
                        sub.listFiles()?.any { it.isFile && it.extension == "py" } == true
                    }
                if (pySubDir != null) {
                    actualProjectDir = pySubDir
                    actualFramework = pythonRuntime.detectFramework(pySubDir)
                    actualEntryFile = pythonRuntime.detectEntryFile(pySubDir, actualFramework)
                }
            }
        }

        val canRun = pythonRuntime.isPythonAvailable() && File(actualProjectDir, actualEntryFile).isFile
        var startupError: String? = null
        if (canRun) {
            publish(PythonAppPreviewState.StartingServer)
            stopBackend = pythonRuntime::stopServer
            val port = pythonRuntime.startServer(
                projectDir = actualProjectDir.absolutePath,
                entryFile = actualEntryFile,
                framework = actualFramework,
                port = config.serverPort,
                portConflictMode = config.portConflictMode,
                envVars = config.envVars + mediaEnvironment(),
                entryModule = config.entryModule,
                installDeps = config.hasPipDeps,
                customPythonExtensions = config.customPythonExtensions
            )
            if (port > 0) return "http://127.0.0.1:$port"
            startupError = (pythonRuntime.serverState.value as? PythonRuntime.ServerState.Error)?.message
                ?: Strings.pythonServerStartFailed
        }
        val entry = previewEntry(actualProjectDir, preferExisting = !canRun) {
            pythonRuntime.generatePreviewHtml(actualProjectDir, actualFramework, actualEntryFile, startupError)
        }
        return serve(actualProjectDir, entry)
    }

    private suspend fun startNode(): String? {
        val config = app.nodejsConfig?.takeIf { it.projectId.isNotBlank() }
            ?: return fail(NodeJsAppPreviewState.Error(Strings.nodeProjectNotFound))
        publish(NodeJsAppPreviewState.Starting)
        val runtime = NodeRuntime(context)
        val project = runtime.getProjectDir(config.projectId)
        syncSource(config.sourceProjectPath, project, runtime::resolveSourceProjectDir) {
            runtime.syncProjectFromSource(config.projectId, it)
        }
        if (!project.isDirectory) return fail(NodeJsAppPreviewState.Error(Strings.nodeProjectNotFound))
        SampleColors.refresh(context, project)
        val static = config.buildMode == NodeJsBuildMode.STATIC
        if (static) findStaticDocumentRoot(project)?.let { return serve(it) }
        val canRun = !static && runtime.isNodeAvailable()
        if (canRun) {
            publish(NodeJsAppPreviewState.StartingServer)
            stopBackend = runtime::stopServer
            val port = runtime.startServer(
                projectDir = project.absolutePath,
                entryFile = config.entryFile.ifBlank { "index.js" },
                port = config.serverPort,
                portConflictMode = config.portConflictMode,
                envVars = config.envVars + mediaEnvironment(),
                customNodeExtensions = config.customNodeExtensions
            )
            if (port > 0) return "http://127.0.0.1:$port"
        }
        val entry = previewEntry(project, preferExisting = !canRun) {
            runtime.generatePreviewHtml(project, config.framework, config.entryFile)
        }
        return serve(project, entry)
    }

    private suspend fun startGo(): String? {
        val config = app.goAppConfig?.takeIf { it.projectId.isNotBlank() }
            ?: return fail(GoAppPreviewState.Error(Strings.goProjectNotFound))
        publish(GoAppPreviewState.Starting)
        val runtime = GoRuntime(context)
        val project = runtime.getProjectDir(config.projectId)
        if (!project.isDirectory) return fail(GoAppPreviewState.Error(Strings.goProjectNotFound))
        SampleColors.refresh(context, project)
        val binary = resolveGoBinaryName(config.binaryName) { runtime.detectBinary(project) }
        val canBuild = binary.isEmpty() && File(project, "go.mod").isFile && GoDependencyManager.isGoToolchainReady(context)
        if (binary.isEmpty() && !canBuild) {
            findStaticDocumentRoot(project, includeWeb = true)?.let { return serve(it) }
            val entry = previewEntry(project, preferExisting = true) {
                runtime.generatePreviewHtml(project, config.framework, binary)
            }
            return serve(project, entry)
        }

        publish(GoAppPreviewState.StartingServer)
        stopBackend = runtime::stopServer
        val port = runtime.startServer(
            projectDir = project.absolutePath,
            binaryName = binary,
            port = config.serverPort,
            portConflictMode = config.portConflictMode,
            envVars = config.envVars + mediaEnvironment()
        )
        if (port > 0) return "http://127.0.0.1:$port"
        val message = (runtime.serverState.value as? GoRuntime.ServerState.Error)?.message
        return fail(GoAppPreviewState.Error(message ?: Strings.goServerStartFailed))
    }
}
