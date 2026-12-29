package com.webtoapp.core.desktopbuilder

import android.content.Context
import android.system.Os
import android.system.OsConstants
import com.webtoapp.core.apkbuilder.ApkBuildInputs
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.python.PythonLaunchTarget
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.NodeJsBuildMode
import com.webtoapp.data.model.PortConflictMode
import com.webtoapp.data.model.WebApp
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

internal class DesktopServer private constructor(
    val runtime: String,
    private val directory: String,
    private val entry: String,
    private val port: Int,
    private val conflict: PortConflictMode,
    private val environment: Map<String, String> = emptyMap(),
    private val documentRoot: String = "",
    private val framework: String = "",
    private val module: String = ""
) {
    val engine = when (directory) {
        "nodejs_projects" -> "node"
        "python_projects" -> "python"
        "php_projects", "wordpress_projects" -> "php"
        "go_projects" -> "go"
        else -> error(Strings.desktopEntryError)
    }
    private val webRoot = documentRoot.trim().trimEnd('/').removePrefix("./").takeUnless { it == "." }.orEmpty()
    private val file = entry.trim().removePrefix("./")
    private fun safe(path: String) = path.split('/').all(DesktopProject::portableName)
    private val reserved = setOf("PATH", "PATHEXT", "COMSPEC", "SYSTEMROOT", "HOME", "LD_PRELOAD", "LD_LIBRARY_PATH",
        "DYLD_INSERT_LIBRARIES", "DYLD_LIBRARY_PATH", "PYTHONHOME", "PYTHONPATH", "PYTHONUSERBASE", "NODE_PATH", "NODE_OPTIONS", "PHPRC", "PHP_INI_SCAN_DIR")

    fun problem(): String? {
        if (port !in 0..65535 || !safe(file) || webRoot.isNotBlank() && !safe(webRoot)) return Strings.desktopEntryError
        if (module.isNotEmpty() && !module.matches(Regex("""[a-zA-Z_][a-zA-Z0-9_.]*(:[a-zA-Z_][a-zA-Z0-9_.]*(?:[(][)])?)?"""))) return Strings.desktopEntryError
        if (environment.any { (name, value) ->
                name.uppercase() in reserved || listOf("WTA_", "LD_", "DYLD_").any { name.startsWith(it, true) } || !name.matches(Regex("[A-Za-z_][A-Za-z_0-9]*")) || '\u0000' in value
            }) return Strings.desktopEntryError
        return null
    }

    suspend fun write(
        context: Context, project: DesktopProject, runtimeDir: File, protection: DesktopProtection?,
        pack: DesktopEnginePack, extra: File?, progress: (String) -> Unit
    ): JSONObject {
        val app = project.app
        val target = pack.target
        val source = requireNotNull(ApkBuildInputs(context, app).projectDir) { Strings.desktopEntryError }
        val root = File(context.filesDir, directory).canonicalFile
        require(source.isDirectory && source.canonicalFile.parentFile == root &&
            !OsConstants.S_ISLNK(Os.lstat(source.path).st_mode)) { Strings.desktopEntryError }
        val output = File(runtimeDir, "server")
        val digest = MessageDigest.getInstance("SHA-256")
        val resolver = if (project.autoDependencies) DesktopResolver(context, pack, progress, source) else null
        val sources = DesktopDependencies(target, engine).collect(source, extra, resolver, app)
        progress(Strings.building)
        val native = DesktopNativeExtensions(app).resolve(pack, sources, resolver)
        val paths = sources.keys
        val prefix = if (webRoot.isBlank()) "" else "$webRoot/"
        val path = if (file.startsWith(prefix)) file else prefix + file
        if (runtime == "Go") require(paths.any { it.endsWith(".go") } || (if (target == DesktopTarget.WINDOWS_X64) ".wta/bin/service.exe" else ".wta/bin/service") in paths) { Strings.desktopEntryError }
        else require(path in paths) { Strings.desktopEntryError }
        if (app.appType == AppType.WORDPRESS) {
            require("wp-includes/version.php" in paths && "wp-config.php" in paths && "wp-content/db.php" in paths) { Strings.desktopEntryError }
        }
        for (relative in paths.sorted()) {
            currentCoroutineContext().ensureActive()
            val dest = File(output, relative)
            check(dest.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
            digest.update(relative.toByteArray())
            digest.update(0.toByte())
            val content = MessageDigest.getInstance("SHA-256")
            java.security.DigestInputStream(sources.getValue(relative).inputStream().buffered(), content).use { input ->
                if (protection == null) dest.outputStream().buffered().use { input.copyTo(it) }
                else protection.copy(input, dest, relative, "server")
            }
            digest.update(content.digest())
        }
        val asgi = if (engine == "python" && framework in setOf("fastapi", "starlette", "asgi", "quart", "litestar")) {
            PythonLaunchTarget.detectAsgiTarget(source, path, module)
        } else null
        return JSONObject().put("kind", app.appType.name).put("entry", path).put("root", webRoot)
            .put("module", asgi?.spec ?: module).put("factory", asgi?.factory == true)
            .put("framework", framework).put("env", JSONObject(environment)).put("port", port)
            .put("native", native)
            .put("reassign", conflict != PortConflictMode.ALERT)
            .put("revision", digest.digest().joinToString("") { "%02x".format(it) })
    }

    companion object {
        fun forApp(app: WebApp): DesktopServer? = when (app.appType) {
            AppType.NODEJS_APP -> app.nodejsConfig?.takeUnless { it.buildMode == NodeJsBuildMode.STATIC }?.let {
                DesktopServer("Node.js", "nodejs_projects", it.entryFile.ifBlank { "index.js" }, it.serverPort, it.portConflictMode, it.envVars)
            }
            AppType.PYTHON_APP -> app.pythonAppConfig?.let {
                DesktopServer("Python 3", "python_projects", it.entryFile.ifBlank { "app.py" }, it.serverPort, it.portConflictMode,
                    it.envVars, framework = it.framework.lowercase(), module = it.entryModule.trim())
            }
            AppType.PHP_APP -> app.phpAppConfig?.let {
                DesktopServer("PHP 8", "php_projects", it.entryFile.ifBlank { "index.php" }, it.phpPort, it.portConflictMode, it.envVars, it.documentRoot)
            }
            AppType.WORDPRESS -> app.wordpressConfig?.let {
                DesktopServer("PHP 8 + PDO SQLite", "wordpress_projects", "index.php", it.phpPort, it.portConflictMode)
            }
            AppType.GO_APP -> app.goAppConfig?.let {
                DesktopServer("Go", "go_projects", "main.go", it.serverPort, it.portConflictMode, it.envVars)
            }
            else -> null
        }
    }
}
