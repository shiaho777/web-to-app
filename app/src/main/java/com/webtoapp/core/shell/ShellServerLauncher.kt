package com.webtoapp.core.shell

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.golang.GoDependencyManager
import com.webtoapp.core.golang.GoRuntime
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.nodejs.NodeRuntime
import com.webtoapp.core.php.PhpAppRuntime
import com.webtoapp.core.python.PythonRuntime
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.core.wordpress.WordPressManager
import com.webtoapp.core.wordpress.WordPressPhpRuntime
import com.webtoapp.data.model.PortConflictMode
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class ShellServerKind(val label: String) {
    WORDPRESS("WordPress"),
    PHP("PHP"),
    NODE("Node.js"),
    PYTHON("Python"),
    GO("Go");

    companion object {
        fun resolve(appType: String, nodeMode: String): ShellServerKind? = when (appType.uppercase()) {
            "WORDPRESS" -> WORDPRESS
            "PHP_APP" -> PHP
            "NODEJS_APP" -> NODE.takeUnless { nodeMode.equals("STATIC", ignoreCase = true) }
            "PYTHON_APP" -> PYTHON
            "GO_APP" -> GO
            else -> null
        }
    }
}

internal fun NodeJsShellConfig.runtimeEnvironment(data: File): Map<String, String> {
    val environment = if (port > 0 && "PORT" !in envVars) envVars + ("PORT" to port.toString()) else envVars
    return environment.withRuntimeData(data)
}

object ShellServerLauncher {
    private const val TAG = "ShellServerLauncher"

    internal fun resolvePortConflictMode(name: String?): PortConflictMode =
        PortConflictMode.entries.firstOrNull { it.name == name } ?: PortConflictMode.AUTO_KILL

    fun interface RuntimeStopper {
        fun stop()
    }

    data class LaunchResult(
        val resolvedUrl: String,
        val stopper: RuntimeStopper = RuntimeStopper {},
        val error: String? = null,
        val cause: Throwable? = null
    )

    internal class RuntimeStartup(private val onStarting: suspend () -> Unit) : RuntimeStopper {
        private val media = com.webtoapp.core.webview.LocalMediaServer()

        fun serverEnvironment(context: Context, config: ShellConfig) = media.start(
            context,
            config.localMediaKinds.orEmpty(),
            config.packageName.takeIf { config.webViewConfig.enableNativeBridge && config.webViewConfig.nativeBridgeDirectory }
        ) + if (config.appDocuments?.let { it.enabled && it.shared } == true) {
            AppDocumentFiles(context.filesDir, listOf("shared")).directory(emptyList()) {
                mapOf("WTA_SHARED_DIR" to File(context.filesDir, "shared").absolutePath)
            }
        } else emptyMap()

        private val pending = AtomicReference<RuntimeStopper?>()

        suspend fun register(stopper: RuntimeStopper) {
            currentCoroutineContext().ensureActive()
            onStarting()
            currentCoroutineContext().ensureActive()
            check(pending.compareAndSet(null, stopper))
        }

        override fun stop() {
            try {
                pending.getAndSet(null)?.stop()
            } finally {
                media.close()
            }
        }
    }

    internal suspend fun launchOwnedRuntime(
        onStarting: suspend () -> Unit = {},
        start: suspend RuntimeStartup.() -> LaunchResult
    ): LaunchResult {
        val startup = RuntimeStartup(onStarting)
        var transferred = false
        try {
            val result = withContext(Dispatchers.IO) { startup.start() }
            currentCoroutineContext().ensureActive()
            transferred = result.error == null && result.stopper === startup
            return result
        } finally {
            if (!transferred) {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { startup.stop() }
                        .onFailure { AppLogger.w(TAG, "Runtime startup cleanup failed", it) }
                }
            }
        }
    }

    internal suspend fun resolveServerBackedTargetUrl(
        context: Context,
        config: ShellConfig,
        kind: ShellServerKind,
        onStarting: suspend () -> Unit = {}
    ): LaunchResult = launchOwnedRuntime(onStarting) {
        val app = context.applicationContext
        try {
            when (kind) {
                ShellServerKind.PHP -> launchPhp(app, config)
                ShellServerKind.PYTHON -> launchPython(app, config)
                ShellServerKind.GO -> launchGo(app, config)
                ShellServerKind.NODE -> launchNodejs(app, config)
                ShellServerKind.WORDPRESS -> launchWordpress(app, config)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "${kind.label} launch failed", e)
            ShellLogger.e(TAG, "${kind.label} launch failed", e)
            LaunchResult(config.targetUrl, error = e.message ?: Strings.unknownError, cause = e)
        }
    }

    private fun ShellConfig.directory(context: Context, fallback: String) =
        File(context.filesDir, siteDirName.ifBlank { fallback })

    internal fun previewOrError(directory: File, config: ShellConfig, message: String): LaunchResult {
        val preview = File(directory, "_preview_.html")
        return if (preview.isFile) LaunchResult(android.net.Uri.fromFile(preview).toString())
        else LaunchResult(config.targetUrl, error = message)
    }

    private fun RuntimeStartup.ready(port: Int) = LaunchResult("http://127.0.0.1:$port", this)

    private suspend fun RuntimeStartup.launchPhp(context: Context, config: ShellConfig): LaunchResult {
        if (!WordPressDependencyManager.isPhpReady(context)) {
            return LaunchResult(config.targetUrl, error = Strings.phpStartFailed)
        }
        val project = config.directory(context, "php_app_site")
        val data = prepareRuntimeProject(context, config.siteAssetBase.ifBlank { "php_app" }, project)
        val php = config.phpAppConfig
        val runtime = PhpAppRuntime(context)
        register(runtime::stopServer)
        val port = runtime.startServer(
            projectDir = project.absolutePath,
            documentRoot = php.documentRoot,
            entryFile = php.entryFile.ifBlank { "index.php" },
            port = php.port,
            portConflictMode = resolvePortConflictMode(php.portConflictMode),
            envVars = php.envVars.withRuntimeData(data) + serverEnvironment(context, config),
            phpExtensions = php.phpExtensions,
            customPhpExtensions = php.customPhpExtensions
        )
        return if (port > 0) ready(port) else LaunchResult(config.targetUrl, error = Strings.phpStartFailed)
    }

    private suspend fun RuntimeStartup.launchPython(context: Context, config: ShellConfig): LaunchResult {
        prepareEmbeddedPythonRuntime(context)
        val project = config.directory(context, "python_app_site")
        val data = prepareRuntimeProject(context, config.siteAssetBase.ifBlank { "python_app" }, project)
        val python = config.pythonAppConfig
        val runtime = PythonRuntime(context)
        if (!runtime.isPythonAvailable()) return previewOrError(project, config, Strings.pythonRuntimeNotFound)
        register(runtime::stopServer)
        val port = runtime.startServer(
            projectDir = project.absolutePath,
            entryFile = python.entryFile.ifEmpty { "app.py" },
            framework = python.framework.ifEmpty { "flask" },
            port = python.port,
            portConflictMode = resolvePortConflictMode(python.portConflictMode),
            envVars = python.envVars.withRuntimeData(data) + serverEnvironment(context, config),
            entryModule = python.entryModule,
            installDeps = true,
            customPythonExtensions = python.customPythonExtensions
        )
        if (port > 0) return ready(port)
        val message = (runtime.serverState.value as? PythonRuntime.ServerState.Error)?.message
        return LaunchResult(config.targetUrl, error = message ?: Strings.pythonServerStartFailed)
    }

    private suspend fun RuntimeStartup.launchGo(context: Context, config: ShellConfig): LaunchResult {
        val project = config.directory(context, "go_app_site")
        val data = prepareRuntimeProject(context, config.siteAssetBase.ifBlank { "go_app" }, project)
        val go = config.goAppConfig
        val runtime = GoRuntime(context)
        val binaryName = resolveGoBinaryName(go.binaryName) { runtime.detectBinary(project) }
        if (binaryName.isEmpty()) return previewOrError(project, config, Strings.goBinaryNotFound)
        val binary = File(project, binaryName)
        if (binary.isFile && !binary.canExecute() && GoDependencyManager.parseElf(binary).isValid) {
            binary.setExecutable(true, false)
        }
        register(runtime::stopServer)
        val port = runtime.startServer(
            projectDir = project.absolutePath,
            binaryName = binaryName,
            port = go.port,
            portConflictMode = resolvePortConflictMode(go.portConflictMode),
            envVars = go.envVars.withRuntimeData(data) + serverEnvironment(context, config)
        )
        if (port > 0) return ready(port)
        val message = (runtime.serverState.value as? GoRuntime.ServerState.Error)?.message
        return LaunchResult(config.targetUrl, error = message ?: Strings.goServerStartFailed)
    }

    private suspend fun RuntimeStartup.launchNodejs(context: Context, config: ShellConfig): LaunchResult {
        if (NodeDependencyManager.getNodeLibraryPath(context) == null) {
            return LaunchResult(config.targetUrl, error = Strings.nodeRuntimeNotFound)
        }
        val project = config.directory(context, "nodejs_site")
        val data = prepareRuntimeProject(context, config.siteAssetBase.ifBlank { "nodejs_app" }, project)
        val node = config.nodejsConfig
        val runtime = NodeRuntime(context)
        register(runtime::stopServer)
        val port = runtime.startServer(
            projectDir = project.absolutePath,
            entryFile = node.entryFile.ifEmpty { "index.js" },
            port = node.port.coerceAtLeast(0),
            portConflictMode = resolvePortConflictMode(node.portConflictMode),
            envVars = node.runtimeEnvironment(data) + serverEnvironment(context, config),
            customNodeExtensions = node.customNodeExtensions
        )
        if (port > 0) return ready(port)
        val message = (runtime.serverState.value as? NodeRuntime.ServerState.Error)?.message
        return LaunchResult(config.targetUrl, error = message ?: Strings.nodeServerStartFailed)
    }

    private suspend fun RuntimeStartup.launchWordpress(context: Context, config: ShellConfig): LaunchResult {
        if (!WordPressDependencyManager.isPhpReady(context)) {
            return LaunchResult(config.targetUrl, error = Strings.phpStartFailed)
        }
        val project = config.directory(context, "wordpress_site")
        prepareRuntimeProject(context, config.siteAssetBase.ifBlank { "wordpress" }, project)
        val wordpress = config.wordpressConfig
        val runtime = WordPressPhpRuntime(context)
        register(runtime::stopServer)
        val port = runtime.startServer(
            project.absolutePath,
            wordpress.phpPort,
            resolvePortConflictMode(wordpress.portConflictMode),
            customPhpExtensions = wordpress.customPhpExtensions,
            envVars = serverEnvironment(context, config)
        )
        if (port <= 0) return LaunchResult(config.targetUrl, error = Strings.phpStartFailed)
        val result = ready(port)
        if (wordpress.autoInstall && !hasInstalledWordPressDatabase(project)) {
            val installed = WordPressManager.autoInstallIfNeeded(
                baseUrl = result.resolvedUrl,
                siteTitle = wordpress.siteTitle,
                adminUser = wordpress.adminUser,
                adminPassword = wordpress.adminPassword,
                adminEmail = wordpress.adminEmail.ifBlank { "admin@localhost.local" },
                siteLanguage = wordpress.siteLanguage
            )
            if (!installed) return LaunchResult(config.targetUrl, error = Strings.wpInstallFailed)
        }
        currentCoroutineContext().ensureActive()
        WordPressManager.applyRuntimeConfig(
            context = context,
            phpBinary = runtime.getPhpBinaryPath(),
            projectDir = project,
            siteTitle = wordpress.siteTitle,
            permalinkStructure = wordpress.permalinkStructure,
            siteLanguage = wordpress.siteLanguage,
            themeName = wordpress.themeName,
            activePlugins = wordpress.activePlugins
        )
        return result
    }
}
