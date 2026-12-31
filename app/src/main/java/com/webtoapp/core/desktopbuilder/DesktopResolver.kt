package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.download.ArtifactDownload
import android.content.Context
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.core.network.DownloadMirrorPreference
import okhttp3.HttpUrl.Companion.toHttpUrl
import com.webtoapp.core.frontend.PackageManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.HostProcessLauncher
import com.webtoapp.core.linux.LocalBuildEnvironment
import com.webtoapp.core.linux.LocalDnsBridgeProxy
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.destroyForciblyCompat
import com.webtoapp.util.isAliveCompat
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal class DesktopResolver(
    private val context: Context,
    private val pack: DesktopEnginePack,
    private val progress: (String) -> Unit,
    source: File
) {
    private val compiler = DesktopCompiler(context,pack,source,progress)
    fun canCompile(name: String) = compiler.hasModule(name)

    suspend fun module(name: String): File? {
        if (!canCompile(name)) return null
        val cache = File(context.noBackupFilesDir, "desktop-templates/" + pack.target.name + "/modules/" + pack.digest)
        val key = MessageDigest.getInstance("SHA-256").digest((compiler.identity + "/" + name).toByteArray())
            .joinToString("") { "%02x".format(it) }
        return installLock.withLock {
            val ready = File(cache,key)
            if (ready.isDirectory) return@withLock ready
            check(cache.isDirectory || cache.mkdirs()) { Strings.desktopCacheError }
            val stage = File(cache,"work-" + UUID.randomUUID())
            try {
                compiler.module(name,stage)
                currentCoroutineContext().ensureActive()
                check(stage.renameTo(ready)) { Strings.desktopCacheError }
                ready
            } finally {
                stage.deleteRecursively()
            }
        }
    }

    private val target = pack.target
    private val tools = LocalBuildEnvironment
    private val python = PythonDependencyManager
    private val label = when (pack.kind) {
        "node" -> "npm"
        "python" -> "pip"
        "php" -> "Composer"
        else -> "Go"
    }

    private fun message(detail: String) = listOf(Strings.depsInstallFailed, target.platform, label, detail)
        .filter { it.isNotBlank() }.joinToString(" · ")

    suspend fun prepare(app: WebApp, files: Map<String, File>, provided: Set<String>): File? {
        val inputs = when (pack.kind) {
            "node" -> {
                if ("node_modules" in provided) return null
                listOf("package.json", "package-lock.json")
            }
            "python" -> {
                if (provided.any { it == ".pypackages" || it == "vendor" }) return null
                listOf(app.pythonAppConfig?.requirementsFile?.trim()?.removePrefix("./")?.ifBlank { "requirements.txt" } ?: "requirements.txt")
            }
            "php" -> {
                if ("vendor" in provided || "vendor/autoload.php" in files) return null
                listOf("composer.json", "composer.lock")
            }
            "go" -> {
                if ("service" in provided || "gomod" in provided || "vendor" in provided || "vendor/modules.txt" in files ||
                    "go.sum" !in files || ".wta/bin/service" in files || ".wta/bin/service.exe" in files) return null
                listOf("go.mod", "go.sum")
            }
            else -> return null
        }
        if (inputs.first() !in files) return null
        val pythonFiles = if (pack.kind == "python") requirements(inputs.first(), files) else null
        val manifests = pythonFiles ?: inputs.mapNotNull { name -> files[name]?.let { file ->
            require(file.length() <= 32L * 1024 * 1024) { message(name) }
            name to file.readBytes()
        } }.toMap()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(("desktop-9/" + compiler.identity + "/" + pack.digest).toByteArray())
        for ((name,data) in manifests) {
            digest.update(name.toByteArray())
            digest.update(MessageDigest.getInstance("SHA-256").digest(data))
        }
        val key = digest.digest().joinToString("") { "%02x".format(it) }
        val cache = File(context.noBackupFilesDir, "desktop-templates/" + target.name + "/dependencies/" + pack.kind)
        val ready = File(cache,key)
        return installLock.withLock {
            if (ready.isDirectory) return@withLock ready
            progress(Strings.installingDeps + " · " + label + " · " + target.platform)
            val stage = File(cache, "work-" + UUID.randomUUID())
            val output = File(stage, "resolved")
            check(output.mkdirs()) { Strings.desktopCacheError }
            try {
                currentCoroutineContext().ensureActive()
                manifests.forEach { (name,data) -> File(stage,name).writeBytes(data) }
                when (pack.kind) {
                    "node" -> node(stage, output)
                    "php" -> composer(stage, output)
                    "python" -> wheels(stage, output)
                    "go" -> DesktopGoModules.prepare(stage, output, DownloadMirrorPreference.prefersChina(context))
                }
                currentCoroutineContext().ensureActive()
                check(output.renameTo(ready)) { Strings.desktopCacheError }
                ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IllegalArgumentException(message(e.message.orEmpty().takeLast(240)), e)
            } finally {
                stage.deleteRecursively()
            }
        }
    }

    private fun failure(output: String): String = output.lineSequence().filter {
        it.isNotBlank() && "https://" !in it && "http://" !in it && !it.contains("token", true)
    }.lastOrNull()?.take(180) ?: label

    private suspend fun node(stage: File, output: File) {
        val manifest = File(stage,"package.json")
        val config = JSONObject(manifest.readText())
        val sets = listOf("dependencies", "optionalDependencies", "peerDependencies")
        if (sets.none { (config.optJSONObject(it)?.length() ?: 0) > 0 }) return
        for (field in sets + "devDependencies") {
            val deps = config.optJSONObject(field) ?: continue
            for (name in deps.keys()) {
                val value = deps.getString(name)
                require(!value.contains(Regex("""[/\\:]""")) || value.startsWith("npm:") &&
                    value.removePrefix("npm:").none { it == ':' || it == '\\' }) { "package.json · $name" }
            }
        }
        require(!config.has("workspaces")) { "package.json · workspaces" }
        config.remove("scripts")
        config.remove("publishConfig")
        manifest.writeText(config.toString())
        val lock = File(stage,"package-lock.json")
        if (lock.isFile) {
            val tree = JSONObject(lock.readText())
            fun readPackages(items: JSONObject, legacy: Boolean, depth: Int = 0) {
                require(depth < 64) { "package-lock.json" }
                for (path in items.keys()) {
                    val item = items.getJSONObject(path)
                    val url = item.optString("resolved")
                    val version = item.optString("version")
                    require(!item.optBoolean("link") && !version.startsWith("file:") &&
                        (url.isEmpty() || url.startsWith("https://registry.npmjs.org/") ||
                            url.startsWith("https://registry.npmmirror.com/"))) { "package-lock.json · $path" }
                    if (legacy) item.optJSONObject("dependencies")?.let { readPackages(it, true, depth+1) }
                }
            }
            val packages = tree.optJSONObject("packages")
            if (packages != null) readPackages(packages,false) else readPackages(tree.getJSONObject("dependencies"),true)
        }
        tools.prepareNodeTools(context, PackageManager.NPM)
        val os = when (target) {
            DesktopTarget.WINDOWS_X64 -> "win32"
            DesktopTarget.MACOS_ARM64 -> "darwin"
            DesktopTarget.LINUX_X64 -> "linux"
        }
        val cpu = if (target == DesktopTarget.MACOS_ARM64) "arm64" else "x64"
        val args = mutableListOf(tools.getNpmCliPath(context).absolutePath, if (lock.isFile) "ci" else "install",
            "--os=$os", "--cpu=$cpu", "--omit=dev", "--include=optional", "--ignore-scripts",
            "--no-audit", "--no-fund", "--no-bin-links", "--prefer-offline", "--workspaces=false")
        if (os == "linux") args.add("--libc=glibc")
        val result = tools.executeNode(context,args,stage)
        check(result.exitCode == 0) { failure(result.stderr) }
        val packages = File(stage, "node_modules")
        if (packages.isDirectory) {
            DesktopNodePrebuilds(pack, compiler).install(packages, "$os-$cpu")
            check(packages.renameTo(File(output,packages.name)))
        }
    }

    private suspend fun composer(stage: File, output: File) {
        val manifest = File(stage, "composer.json")
        val config = JSONObject(manifest.readText())
        if ((config.optJSONObject("require")?.length() ?: 0) == 0) return
        require(!config.has("repositories")) { "composer.json · repositories" }
        config.remove("scripts")
        val settings = config.optJSONObject("config") ?: JSONObject()
        settings.remove("vendor-dir")
        settings.remove("bin-dir")
        settings.put("allow-plugins",false)
        config.put("config",settings)
        manifest.writeText(config.toString())
        tools.ensurePhpRuntime(context)
        tools.ensureComposer(context)
        val args = listOf(tools.getComposerPharPath(context).absolutePath, "install",
            "--no-plugins", "--no-dev", "--no-interaction", "--prefer-dist", "--no-scripts",
            "--no-progress", "--ignore-platform-req=ext-*", "--ignore-platform-req=lib-*")
        val result = tools.executePhp(context,args,stage)
        check(result.exitCode == 0) { failure(result.stderr) }
        val vendor = File(stage,"vendor")
        if (vendor.isDirectory) check(vendor.renameTo(File(output,vendor.name)))
    }

    private fun requirements(entry: String, files: Map<String, File>): Map<String, ByteArray> {
        val active = mutableSetOf<String>()
        val output = linkedMapOf<String,ByteArray>()
        val assigned = mutableMapOf<String,String>()
        val include = Regex("""^(-r|-c|--requirement|--constraint)(?:\s+|=)(.+)$""")
        val hashed = Regex("""\s+--hash=sha256:[a-fA-F0-9]{64}(?=\s|$)""")
        var remaining = 8L * 1024 * 1024
        fun visit(path: String): String {
            require(path !in active && active.size < 32) { message(path) }
            assigned[path]?.let { return it }
            val file = requireNotNull(files[path]) { message(path) }
            remaining -= file.length()
            require(remaining >= 0 && assigned.size < 128) { message(path) }
            active.add(path)
            val target = if (assigned.isEmpty()) "requirements.txt" else "list-" + assigned.size + ".txt"
            assigned[path] = target
            val lines = file.readText().removePrefix("\uFEFF").replace("\\\r\n"," ").replace("\\\n"," ")
                .lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotBlank() }.map { line ->
                    val nested = include.matchEntire(line)
                    if (nested != null) {
                        val parts = path.split('/').dropLast(1).toMutableList()
                        for (part in nested.groupValues[2].trim().split('/')) {
                            when (part) {
                                "." -> Unit
                                ".." -> { require(parts.isNotEmpty()) { message(path) }; parts.removeAt(parts.lastIndex) }
                                else -> { require(DesktopProject.portableName(part)) { message(path) }; parts.add(part) }
                            }
                        }
                        nested.groupValues[1] + " " + visit(parts.joinToString("/"))
                    } else {
                        val plain = line.replace(hashed,"")
                        require(plain.firstOrNull()?.isLetterOrDigit() == true &&
                            !plain.contains(Regex("""[@/\\:$]|\s--"""))) { message(path) }
                        line
                    }
                }.toList()
            output[target] = lines.joinToString("\n").toByteArray()
            active.remove(path)
            return target
        }
        visit(entry)
        return output
    }

    private suspend fun downloadSource(root: File, cache: File) {
        val asset = JSONObject(File(root, "asset.json").readText())
        val url = asset.getString("url").toHttpUrl()
        val digest = asset.getString("sha256")
        require(url.isHttps && url.host == "files.pythonhosted.org" && url.port == 443 &&
            url.username.isEmpty() && url.password.isEmpty() && url.encodedPath.startsWith("/packages/") &&
            url.query == null && url.fragment == null && digest.matches(Regex("[0-9a-f]{64}"))) { Strings.desktopCorrupt }
        val routes = buildList {
            if (DownloadMirrorPreference.prefersChina(context)) {
                add("https://pypi.tuna.tsinghua.edu.cn" + url.encodedPath)
            }
            add(url.toString())
        }
        ArtifactDownload.fetch(
            NetworkModule.downloadClient.newBuilder().followRedirects(false).build(), routes,
            File(root, "source.tar.gz"), digest, asset.getLong("size"), 128L * 1024 * 1024,
            partial = File(cache, "$digest.part")
        )
    }

    private suspend fun wheels(stage: File, output: File) {
        val req = File(stage,"requirements.txt")
        if (req.length() == 0L) return
        require(pack.python.matches(Regex("""3\.[0-9]{1,2}"""))) { "CPython" }
        tools.ensurePythonRuntime(context)
        val home = python.getPythonHome(context)
        val loader = requireNotNull(python.getBuilderMuslLinkerPath(context)) { Strings.pyDepsBuilderMissingMusl }
        python.ensureRuntimePatched(context)
        val script = File(stage,"install.py")
        context.assets.open("desktop/install-wheels.py").use { input -> script.outputStream().use { input.copyTo(it) } }
        context.assets.open("desktop/native-wheels.py").use { input ->
            File(stage,"native-wheels.py").outputStream().use { input.copyTo(it) }
        }
        val dest = File(output,".pypackages")
        val pipCache = File(context.cacheDir,"desktop-wheel-cache")
        val args = listOf(loader, "--library-path", "$home/lib", python.getPythonExecutablePath(context), "-B",
            script.path,target.name,pack.python,dest.path,req.path,pipCache.path)
        val proxy = LocalDnsBridgeProxy.start()
        try {
            val env = mapOf("PYTHONHOME" to home, "LD_LIBRARY_PATH" to "$home/lib", "PYTHONNOUSERSITE" to "1",
                "PYTHONPATH" to "$home/lib/python" + python.PYTHON_VERSION, "HOME" to stage.path,
                "TMPDIR" to stage.path, "PIP_CONFIG_FILE" to "/dev/null") + LocalDnsBridgeProxy.proxyEnvFor(proxy)
            suspend fun execute(extra: List<String>): Pair<Int,String> {
                val launch = HostProcessLauncher.start(context,args + extra,env,stage,"Python")
                val child = requireNotNull(launch.process) { launch.error ?: "pip" }
                val errors = StringBuilder()
                val stdout = thread(isDaemon=true) { child.inputStream.bufferedReader().useLines { it.forEach { _ -> } } }
                val stderr = thread(isDaemon=true) {
                    child.errorStream.bufferedReader().forEachLine {
                        if (errors.length > 8192) errors.delete(0,4096)
                        errors.appendLine(it)
                    }
                }
                try {
                    val code = withTimeoutOrNull(600000) {
                        while (child.isAliveCompat()) delay(150)
                        child.exitValue()
                    }
                    if (code == null) error(Strings.pyDepsInstallTimeout)
                    stdout.join()
                    stderr.join()
                    val diagnostic = errors.toString()
                    return code to diagnostic
                } finally {
                    if (child.isAliveCompat()) child.destroyForciblyCompat()
                }
            }
            val attempted = mutableSetOf<String>()
            while (true) {
                val (code, diagnostic) = execute(emptyList())
                if (code == 0) break
                val missing = Regex("""No matching distribution found for ([^ \r\n(]+)""",RegexOption.IGNORE_CASE)
                    .find(diagnostic)?.groupValues?.get(1)
                require(missing != null && missing.length <= 200 && attempted.size < 12 && attempted.add(missing) &&
                    stage.listFiles().orEmpty().none { it.extension == "txt" && it.readText().contains("--hash=") }) {
                    failure(diagnostic)
                }
                progress(Strings.desktopCompile + " · " + missing)
                val root = File(stage,"native-" + attempted.size)
                check(root.mkdir()) { Strings.desktopCacheError }
                val (resolved,resolveError) = execute(listOf("resolve",missing,root.path))
                check(resolved == 0) { failure(resolveError) }
                downloadSource(root, pipCache)
                val (prepared,prepareError) = execute(listOf("prepare",missing,root.path))
                check(prepared == 0) { failure(prepareError) }
                val plan = JSONObject(File(root,"plan.json").readText()).getJSONArray("extensions")
                require(plan.length() in 1..32) { Strings.desktopCorrupt }
                for (index in 0 until plan.length()) {
                    compiler.python(File(root,"source"),plan.getJSONObject(index),File(root,"module-$index"))
                }
                val (packed,packError) = execute(listOf("wheel",missing,root.path))
                check(packed == 0) { failure(packError) }
                if (dest.exists()) check(dest.deleteRecursively()) { Strings.desktopCacheError }
            }
            for (directory in listOf("bin","Scripts")) File(dest,directory).deleteRecursively()
        } finally {
            if (proxy > 0) LocalDnsBridgeProxy.stop()
        }
    }

    private companion object {
        val installLock = Mutex()
    }
}
