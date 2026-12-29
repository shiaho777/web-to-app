package com.webtoapp.core.desktopbuilder

import android.content.Context
import android.system.Os
import android.system.OsConstants
import com.webtoapp.core.apkbuilder.BuildFileDigests
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.HostProcessLauncher
import com.webtoapp.util.destroyForciblyCompat
import com.webtoapp.util.isAliveCompat
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

internal class DesktopCompiler(
    private val context: Context,
    private val pack: DesktopEnginePack,
    source: File,
    private val progress: (String) -> Unit
) {
    private val templates = DesktopTemplates(context)
    private val target = pack.target
    private val windows = target == DesktopTarget.WINDOWS_X64
    private val mac = target == DesktopTarget.MACOS_ARM64
    private val architecture = when (System.getProperty("os.arch")) {
        "aarch64", "arm64" -> "arm64"
        "x86_64", "amd64" -> "x64"
        else -> "unknown"
    }
    private val host = templates.buildPack(target,"llvm-$architecture")
    private val sdk = templates.buildPack(target,"sdk-" + pack.kind)
    private val local = File(source,".webtoapp/native/" + pack.kind)
    private val paths = mutableMapOf<String,File>()
    val identity by lazy {
        if (local.exists()) {
            require(local.canonicalFile == local.absoluteFile && local.isDirectory)
            local.walkTopDown().onFail { _, error -> throw error }.forEach {
                val mode = Os.lstat(it.path).st_mode
                require(OsConstants.S_ISDIR(mode) || OsConstants.S_ISREG(mode)) { Strings.desktopEntryError }
            }
        }
        listOf("clang19-v2",host?.digest,sdk?.digest,BuildFileDigests().tree(local)).joinToString("/")
    }

    private suspend fun unpack(asset: DesktopEnginePack?, kind: String): File {
        requireNotNull(asset) { Strings.desktopServerTemplateRequired + " · " + kind }
        paths[asset.digest]?.let { return it }
        val result = if (asset == host) DesktopTemplates.compilerLock.withLock { install(asset) } else install(asset)
        paths[asset.digest] = result
        return result
    }

    private suspend fun install(asset: DesktopEnginePack): File {
        val root = requireNotNull(asset.file.parentFile)
        val ready = File(root,asset.digest + ".dir")
        val inventory = File(root,asset.digest + ".inventory")
        if (ready.isDirectory && (!inventory.isFile || inventory.readText() != BuildFileDigests().tree(ready))) {
            check(ready.deleteRecursively()) { Strings.desktopCacheError }
        }
        if (!ready.isDirectory) {
            templates.acquireBuildPack(asset,progress)
            val stage = File(root,"unpack-" + UUID.randomUUID())
            try {
                DesktopArchive.extract(asset.file.inputStream(),target,stage,toolchain = true)
                require(stage.walkTopDown().filter { it.isFile }.sumOf { it.length() } == asset.expanded) { Strings.desktopCorrupt }
                if (asset == host) {
                    for (file in listOf("ld-musl","clang","lld")) {
                        val tool = File(stage,"bin/$file")
                        check(tool.isFile && tool.setExecutable(true,true)) { Strings.desktopCacheError }
                    }
                }
                inventory.writeText(BuildFileDigests().tree(stage))
                currentCoroutineContext().ensureActive()
                check(stage.renameTo(ready)) { Strings.desktopCacheError }
            } finally {
                stage.deleteRecursively()
            }
        }
        return ready
    }

    fun hasModule(name: String) = File(local,name).isDirectory || sdk?.bindings?.contains(name) == true

    suspend fun module(name: String, stage: File) {
        val root = File(local,name).takeIf { it.isDirectory }
            ?: File(unpack(sdk,pack.kind),"modules/$name")
        val spec = NativeRecipe.read(root,name,pack.kind)
        compile(spec,stage)
    }

    suspend fun node(name: String, version: String, directory: File, packages: File, stage: File) {
        val custom = File(local,name)
        val recipe = if (custom.isDirectory) NativeRecipe.read(custom,name,"node")
            else NativeRecipe.node(name,version,directory,packages,target)
        compile(recipe,stage)
    }

    suspend fun python(source: File, spec: JSONObject, stage: File) {
        compile(NativeRecipe.fromJson(source,spec),stage)
    }

    private suspend fun compile(recipe: NativeRecipe, stage: File) {
        val development = unpack(sdk,pack.kind)
        val tools = unpack(host,"LLVM · $architecture")
        val config = JSONObject(File(development,"sdk/config.json").readText())
        require(config.getString("runtime") == pack.digest && config.getString("target") == target.name) { Strings.desktopCorrupt }
        val work = File(stage,"objects")
        val release = File(stage,"release")
        check(work.mkdirs() && release.mkdirs()) { Strings.desktopCacheError }
        try {
            val triple = when (target) {
                DesktopTarget.MACOS_ARM64 -> "arm64-apple-macosx11.0.0"
                DesktopTarget.WINDOWS_X64 -> "x86_64-w64-windows-gnu"
                DesktopTarget.LINUX_X64 -> "x86_64-unknown-linux-gnu"
            }
            val output = File(release,recipe.name + when (pack.kind) {
                "node" -> ".node"
                "python" -> if (windows) ".pyd" else ".so"
                else -> if (windows) ".dll" else ".so"
            })
            val objects = mutableListOf<String>()
            val cpp = recipe.sources.any { it.extension != "c" }
            fun sdkFiles(key: String) = config.strings(key).map { File(development,it).absolutePath }
            val includes = sdkFiles("include")
            val overlay = File(work,"headers.json")
            val roots = JSONArray()
            val directories = (recipe.include + listOf(development, File(tools,"resource"), work)).map { it.canonicalFile }.distinct()
            for (dir in directories) {
                if (directories.any { dir != it && dir.path.startsWith(it.path + "/") }) continue
                roots.put(JSONObject().put("type","directory-remap").put("name",dir.path).put("external-contents",dir.path))
            }
            overlay.writeText(JSONObject().put("version",0).put("redirecting-with","redirect-only").put("roots",roots).toString())
            val flags = listOf("-cc1","-ivfsoverlay",overlay.path,"-triple",triple,"-emit-obj","-O2","-fmath-errno")
            val defines = when (pack.kind) {
                "node" -> listOf("NODE_GYP_MODULE_NAME=" + recipe.name.replace('-','_'),"BUILDING_NODE_EXTENSION",
                    "USING_UV_SHARED=1","USING_V8_SHARED=1")
                "php" -> listOf("COMPILE_DL_" + recipe.name.uppercase() + "=1","ZEND_ENABLE_STATIC_TSRMLS_CACHE=1")
                else -> listOf("PY_SSIZE_T_CLEAN")
            }
            for ((index,source) in recipe.sources.withIndex()) {
                currentCoroutineContext().ensureActive()
                progress(Strings.desktopCompile + " · " + recipe.name + " · " + (index+1) + "/" + recipe.sources.size)
                val obj = File(work,"$index.o")
                val args = flags.toMutableList()
                if (!windows) args.addAll(listOf("-mrelocation-model","pic","-pic-level","2"))
                else args.addAll(listOf("-fms-extensions","-D_WIN32_WINNT=0x0A00","-D_MT","-D_DLL","-D_UCRT"))
                if (!windows && !mac) args.add("-D_GNU_SOURCE")
                if (source.extension != "c") {
                    args.addAll(listOf("-x","c++","-std=gnu++20","-fcxx-exceptions","-fexceptions"))
                    if (mac) args.addAll(listOf("-D_LIBCPP_ABI_VERSION=1","-D_LIBCPP_ABI_NAMESPACE=__1",
                        "-D_LIBCPP_HARDENING_MODE_DEFAULT=2","-D_LIBCPP_PSTL_BACKEND_STD_THREAD",
                        "-D_LIBCPP_HAS_NO_VENDOR_AVAILABILITY_ANNOTATIONS"))
                    for (path in sdkFiles("cppInclude")) args.addAll(listOf("-internal-isystem",path))
                } else args.addAll(listOf("-x","c","-std=gnu17"))
                for (item in defines + recipe.defines) args.add("-D$item")
                for (path in recipe.include) args.addAll(listOf("-I",path.absolutePath))
                for (path in listOf(File(tools,"resource/include").path) + includes) args.addAll(listOf("-internal-isystem",path))
                args.addAll(listOf("-o",obj.path,source.absolutePath))
                run(tools,work,"clang",args)
                objects.add(obj.path)
            }
            val link = when (target) {
                DesktopTarget.WINDOWS_X64 -> mutableListOf("-flavor","gnu","-m","i386pep","-shared","--no-insert-timestamp")
                DesktopTarget.MACOS_ARM64 -> mutableListOf("-flavor","darwin","-arch","arm64","-bundle","-platform_version",
                    "macos","11.0","11.0","-undefined","dynamic_lookup","-adhoc_codesign","-rpath","@loader_path")
                DesktopTarget.LINUX_X64 -> mutableListOf("-flavor","gnu","-shared","-soname",output.name,"-rpath","\$ORIGIN")
            }
            link.addAll(listOf("-o",output.path,"-L" + File(development,"lib").path))
            link.addAll(sdkFiles("startup"))
            link.addAll(objects)
            for (lib in recipe.libraries) {
                val files = listOf("lib$lib.a","lib$lib.dll.a","$lib.lib","lib$lib.dylib","lib$lib.so")
                val file = files.firstNotNullOfOrNull { File(development,"lib/$it").takeIf(File::isFile) }
                if (file != null) link.add(file.absolutePath)
                else require(!windows && lib in setOf("m","dl","pthread","c")) { "lib$lib · " + target.name }
            }
            if (cpp) link.addAll(sdkFiles("cppLink"))
            link.addAll(sdkFiles("link"))
            run(tools,work,"lld",link)
            val inspector = DesktopDependencies(target,pack.kind)
            require(inspector.compatible(output)) { Strings.desktopCorrupt }
            val companions = config.optJSONObject("companions")
            for (key in recipe.libraries + (if (cpp) listOf("cpp") else emptyList())) {
                for (file in companions?.strings(key).orEmpty()) {
                    val item = File(development,file)
                    require(inspector.compatible(item)) { Strings.desktopCorrupt }
                    val dest = File(release,item.name)
                    if (!dest.exists()) item.copyTo(dest)
                    else require(BuildFileDigests().hash(item) == BuildFileDigests().hash(dest)) { Strings.desktopCorrupt }
                }
            }
        } finally {
            work.deleteRecursively()
        }
    }

    private suspend fun run(tools: File, cwd: File, command: String, args: List<String>) {
        val loader = File(context.applicationInfo.nativeLibraryDir, "libmusl-linker.so")
        require(loader.isFile && loader.canExecute()) { Strings.pyDepsBuilderMissingMusl }
        val prefix = listOf(loader.path,"--library-path",File(tools,"lib").path,File(tools,"bin/$command").path)
        val launch = HostProcessLauncher.start(context,prefix + args,
            mapOf("HOME" to cwd.path,"TMPDIR" to cwd.path,"LD_LIBRARY_PATH" to File(tools,"lib").path),cwd,command)
        val child = requireNotNull(launch.process) { launch.error ?: command }
        val errors = StringBuilder()
        val stdout = thread(isDaemon = true) { child.inputStream.use { it.copyTo(Discard) } }
        val stderr = thread(isDaemon = true) {
            child.errorStream.bufferedReader().use { input ->
                val chunk = CharArray(1024)
                while (true) {
                    val count = input.read(chunk)
                    if (count < 0) break
                    if (errors.length < 4096) errors.append(chunk,0,count)
                }
            }
        }
        try {
            val code = withTimeoutOrNull(240000L) {
                while (child.isAliveCompat()) delay(100)
                child.exitValue()
            }
            if (code == null) error("$command · 240 s")
            stdout.join()
            stderr.join()
            check(code == 0) { "$command · " + errors.lineSequence().firstOrNull { "error:" in it }.orEmpty()
                .ifBlank { errors.toString() }.take(220) }
        } finally {
            if (child.isAliveCompat()) child.destroyForciblyCompat()
        }
    }

    private object Discard : java.io.OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }
}

internal fun JSONObject.strings(key: String): List<String> {
    val values = optJSONArray(key) ?: return emptyList()
    return List(values.length()) { values.getString(it) }
}
