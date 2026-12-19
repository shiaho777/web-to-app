package com.webtoapp.core.stats

import android.content.Context
import com.webtoapp.core.golang.GoRuntime
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.nodejs.NodeRuntime
import com.webtoapp.core.php.PhpAppRuntime
import com.webtoapp.core.python.PythonRuntime
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.core.wordpress.WordPressManager
import com.webtoapp.core.wordpress.WordPressPhpRuntime
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object LivePreviewServerLauncher {

    private const val TAG = "LivePreviewServer"

    private const val START_TIMEOUT_MS = 40_000L
    private const val START_TIMEOUT_WORDPRESS_MS = 90_000L

    private val LIVE_TYPES = setOf(
        AppType.NODEJS_APP,
        AppType.PYTHON_APP,
        AppType.GO_APP,
        AppType.PHP_APP,
        AppType.WORDPRESS,
    )

    private val launchMutex = Mutex()

    fun supports(appType: AppType): Boolean = appType in LIVE_TYPES

    internal class ServerSession {
        var onStop: (() -> Unit)? = null

        suspend fun run(
            timeout: Long,
            start: suspend ServerSession.() -> String?,
            capture: suspend (String) -> Unit
        ): Boolean {
            try {
                val url = withTimeoutOrNull(timeout) { start() } ?: return false
                currentCoroutineContext().ensureActive()
                capture(url)
                return true
            } finally {
                onStop?.let { stop ->
                    runCatching(stop).onFailure { AppLogger.w(TAG, "stop server failed: ${it.message}") }
                }
            }
        }
    }

    suspend fun withLiveServer(
        context: Context,
        app: WebApp,
        block: suspend (url: String) -> Unit,
    ): Boolean {
        if (!supports(app.appType)) return false

        return launchMutex.withLock {
            val timeout = if (app.appType == AppType.WORDPRESS) START_TIMEOUT_WORDPRESS_MS else START_TIMEOUT_MS
            ServerSession().run(timeout, start = {
                try {
                    startServer(context, app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e(TAG, "start server threw for appId=${app.id}, type=${app.appType}", e)
                    null
                }
            }, capture = block)
        }
    }

    private suspend fun ServerSession.startServer(context: Context, app: WebApp): String? {
        return when (app.appType) {
            AppType.NODEJS_APP -> startNode(context, app)
            AppType.PYTHON_APP -> startPython(context, app)
            AppType.GO_APP -> startGo(context, app)
            AppType.PHP_APP -> startPhp(context, app)
            AppType.WORDPRESS -> startWordPress(context, app)
            else -> null
        }
    }

    private suspend fun ServerSession.startNode(context: Context, app: WebApp): String? {
        val config = app.nodejsConfig ?: return null
        val runtime = NodeRuntime(context)
        if (!runtime.isNodeAvailable()) return null

        val sourceDir = runtime.resolveSourceProjectDir(config.sourceProjectPath)
        val storedDir = config.projectId.takeIf { it.isNotBlank() }
            ?.let(runtime::getProjectDir)
            ?.takeIf { it.exists() }
        val projectDir = sourceDir ?: storedDir ?: return null

        onStop = { if (runtime.getCurrentPort() > 0) runtime.stopServer() }
        val port = runtime.startServer(
            projectDir = projectDir.absolutePath,
            entryFile = config.entryFile.ifBlank { "index.js" },
            port = config.serverPort,
            envVars = config.envVars,
            customNodeExtensions = config.customNodeExtensions
        )
        if (port <= 0) return null
        return "http://127.0.0.1:$port"
    }

    private suspend fun ServerSession.startPython(context: Context, app: WebApp): String? {
        val config = app.pythonAppConfig ?: return null
        val runtime = PythonRuntime(context)
        if (!runtime.isPythonAvailable()) return null

        val projectDir = config.projectId.takeIf { it.isNotBlank() }
            ?.let(runtime::getProjectDir)
            ?.takeIf { it.exists() } ?: return null

        val framework = config.framework.ifBlank { runtime.detectFramework(projectDir) }
        val entryFile = config.entryFile.ifBlank { runtime.detectEntryFile(projectDir, framework) }

        onStop = runtime::stopServer
        val port = runtime.startServer(
            projectDir = projectDir.absolutePath,
            entryFile = entryFile,
            framework = framework,
            port = config.serverPort,
            envVars = config.envVars,
            installDeps = config.hasPipDeps,
            customPythonExtensions = config.customPythonExtensions
        )
        if (port <= 0) return null
        return "http://127.0.0.1:$port"
    }

    private suspend fun ServerSession.startGo(context: Context, app: WebApp): String? {
        val config = app.goAppConfig ?: return null
        val runtime = GoRuntime(context)

        val projectDir = config.projectId.takeIf { it.isNotBlank() }
            ?.let(runtime::getProjectDir)
            ?.takeIf { it.exists() } ?: return null

        if (runtime.detectBinary(projectDir) == null) {
            AppLogger.i(TAG, "Go app ${app.id} has no prebuilt binary; skip live preview")
            return null
        }

        onStop = runtime::stopServer
        val port = runtime.startServer(
            projectDir = projectDir.absolutePath,
            binaryName = config.binaryName,
            port = config.serverPort,
            envVars = config.envVars,
        )
        if (port <= 0) return null
        return "http://127.0.0.1:$port"
    }

    private suspend fun ServerSession.startPhp(context: Context, app: WebApp): String? {
        val config = app.phpAppConfig ?: return null
        val runtime = PhpAppRuntime(context)
        if (!runtime.isPhpAvailable()) return null

        val projectDir = config.projectId.takeIf { it.isNotBlank() }
            ?.let(runtime::getProjectDir)
            ?.takeIf { it.exists() } ?: return null

        val framework = config.framework.ifBlank { runtime.detectFramework(projectDir) }
        val documentRoot = config.documentRoot.ifBlank { runtime.detectDocumentRoot(projectDir, framework) }
        val entryFile = config.entryFile.ifBlank { runtime.detectEntryFile(projectDir, documentRoot) }

        onStop = runtime::stopServer
        val port = runtime.startServer(
            projectDir = projectDir.absolutePath,
            documentRoot = documentRoot,
            entryFile = entryFile,
            port = config.phpPort,
            envVars = config.envVars,
            phpExtensions = config.phpExtensions,
            customPhpExtensions = config.customPhpExtensions
        )
        if (port <= 0) return null
        return "http://127.0.0.1:$port/"
    }

    private suspend fun ServerSession.startWordPress(context: Context, app: WebApp): String? {
        val config = app.wordpressConfig ?: return null
        if (!WordPressDependencyManager.isAllReady(context)) return null

        val projectId = config.projectId.takeIf { it.isNotBlank() } ?: return null
        val projectDir: File = WordPressManager.getProjectDir(context, projectId).takeIf { it.exists() } ?: return null

        WordPressManager.ensureDbPhpExists(context, projectDir)

        val runtime = WordPressPhpRuntime(context)
        onStop = runtime::stopServer
        val port = runtime.startServer(
            documentRoot = projectDir.absolutePath,
            port = config.phpPort,
            portConflictMode = config.portConflictMode,
            customPhpExtensions = config.customPhpExtensions
        )
        if (port <= 0) return null

        val base = "http://127.0.0.1:$port"

        try {
            WordPressManager.autoInstallIfNeeded(
                baseUrl = base,
                siteTitle = config.siteTitle.ifBlank { "My Site" },
                adminUser = config.adminUser.ifBlank { "admin" },
                adminPassword = config.adminPassword.ifBlank { "admin" },
                adminEmail = config.adminEmail.ifBlank { "admin@localhost.local" },
                siteLanguage = config.siteLanguage.ifBlank { "en_US" },
            )
            WordPressManager.applyRuntimeConfig(
                context = context,
                phpBinary = runtime.getPhpBinaryPath(),
                projectDir = projectDir,
                siteTitle = config.siteTitle.ifBlank { "My Site" },
                permalinkStructure = config.permalinkStructure.ifBlank { "/%postname%/" },
                siteLanguage = config.siteLanguage.ifBlank { "en_US" },
                themeName = config.themeName,
                activePlugins = config.activePlugins,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "WordPress auto-install/config failed for appId=${app.id}: ${e.message}")
        }

        return "$base/"
    }
}
