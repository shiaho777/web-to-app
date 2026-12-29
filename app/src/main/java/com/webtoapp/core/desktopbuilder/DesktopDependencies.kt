package com.webtoapp.core.desktopbuilder

import android.system.Os
import android.system.OsConstants
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.io.RandomAccessFile
import java.text.Normalizer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class DesktopDependencies(private val target: DesktopTarget, private val engine: String) {
    private val ignored = setOf(".git", ".ssh", ".bin", ".gradle", ".idea", ".vscode", ".venv", "venv",
        "__pycache__", ".pytest_cache", "__MACOSX", ".webtoapp", ".npm", ".cache")
    private val excluded = setOf("jks", "p12", "pfx", "keystore", "pyc", "pyo", "exe", "apk", "aab")
    private val native = setOf("node", "so", "pyd", "dll", "dylib")
    private val packages = when (engine) {
        "node" -> setOf("node_modules")
        "python" -> setOf(".pypackages", "vendor")
        "go", "php" -> setOf("vendor")
        else -> emptySet()
    }

    private val prebuild = when (target) {
        DesktopTarget.WINDOWS_X64 -> "win32-x64"
        DesktopTarget.LINUX_X64 -> "linux-x64"
        DesktopTarget.MACOS_ARM64 -> "darwin-arm64"
    }
    private val extensionDirs = setOf("nodejs_exts", "python_exts", "php_exts")
    private val bundled = packages + setOf("lib", "bin", "gomod") + when (engine) {
        "node" -> setOf("nodejs_exts")
        "python" -> setOf("python_exts")
        "php" -> setOf("php_exts")
        else -> emptySet()
    }

    suspend fun collect(source: File, extra: File?, resolver: DesktopResolver?, app: com.webtoapp.data.model.WebApp): MutableMap<String, File> {
        val result = mutableMapOf<String, File>()
        val names = mutableMapOf<String, String>()
        suspend fun scan(base: File, platform: Boolean) {
            base.walkTopDown().onEnter { dir ->
                require(!OsConstants.S_ISLNK(Os.lstat(dir.path).st_mode)) { Strings.desktopEntryError }
                dir == base || dir.name !in ignored && (platform || dir.name !in extensionDirs)
            }.onFail { _, error -> throw error }.drop(1).forEach { item ->
                currentCoroutineContext().ensureActive()
                val mode = Os.lstat(item.path).st_mode
                if (OsConstants.S_ISDIR(mode)) return@forEach
                require(OsConstants.S_ISREG(mode)) { Strings.desktopEntryError }
                val name = item.name.lowercase()
                val suffix = item.extension.lowercase()
                val relative = item.relativeTo(base).invariantSeparatorsPath
                val top = relative.substringBefore('/')
                val variant = relative.substringAfter("/prebuilds/", "").substringBefore('/')
                if (engine == "node" && variant.isNotEmpty() && variant.substringBefore('-') in
                    setOf("darwin","win32","linux","android","freebsd","openbsd","sunos")) {
                    val platformName = variant.substringBefore('-')
                    if (platformName == "linux" && "musl" in name) return@forEach
                    val architectures = variant.substringAfter('-').split('+')
                    if (platformName != prebuild.substringBefore('-') || prebuild.substringAfter('-') !in architectures) return@forEach
                }
                val helper = platform && engine == "node" && top == "node_modules" && relative.contains("/bin/") &&
                    name in setOf("esbuild", "ffmpeg", "ffprobe")
                val tool = platform && suffix == "exe" && top in packages && target == DesktopTarget.WINDOWS_X64
                val executable = platform && relative.startsWith("bin/")
                if (executable) require(relative.count { it == '/' } == 1) { Strings.desktopEntryError }
                if (name.startsWith(".env") || name in setOf(".npmrc", ".pypirc", ".ds_store") || suffix in excluded && !tool && !(executable && suffix == "exe")) return@forEach
                if (!platform && engine == "go" && suffix.isEmpty() && item.canExecute()) return@forEach
                if (platform) require('/' in relative && relative.substringBefore('/') in bundled) { Strings.desktopEntryError }
                val nativeFolder = relative.substringBefore('/') in extensionDirs
                if (suffix in native || ".so." in name || helper || tool || nativeFolder || executable || platform && relative.startsWith("lib/")) {
                    if (!platform && !(engine == "node" && top == "node_modules" && variant.startsWith(prebuild))) return@forEach
                    require(compatible(item)) { Strings.desktopEntryError + " · " + target.name + " · " + relative }
                }
                val normalized = Normalizer.normalize(relative.lowercase(), Normalizer.Form.NFC)
                require(relative.split('/').all(DesktopProject::portableName) &&
                    names.getOrPut(normalized) { relative } == relative) { Strings.fileLibraryInvalidName }
                val destination = if (platform && relative.substringBefore('/') in setOf("bin", "lib", "gomod")) ".wta/$relative" else relative
                require(destination !in result && (platform || !relative.startsWith(".wta/"))) { Strings.fileLibraryInvalidName }
                result[destination] = item
            }
        }
        scan(source, false)
        suspend fun merge(overlay: File) {
            for (folder in bundled) {
                val dir = File(overlay, folder)
                if (!dir.exists()) continue
                require(OsConstants.S_ISDIR(Os.lstat(dir.path).st_mode)) { Strings.desktopEntryError }
                val prefix = if (folder in setOf("lib", "bin", "gomod")) ".wta/$folder/" else "$folder/"
                result.keys.removeAll { it.startsWith(prefix) }
                names.keys.removeAll { it.startsWith("$folder/") }
            }
            scan(overlay,true)
        }
        var selected: File? = null
        var overlay = source
        for (part in listOf(".webtoapp", "desktop", target.name)) {
            overlay = File(overlay, part)
            if (!overlay.exists()) break
            require(OsConstants.S_ISDIR(Os.lstat(overlay.path).st_mode)) { Strings.desktopEntryError }
            if (part == target.name) {
                selected = overlay
                merge(overlay)
            }
        }
        if (resolver != null) {
            val overlays = listOfNotNull(selected,extra)
            val provided = bundled.filter { name -> overlays.any { File(it,name).isDirectory } }.toMutableSet()
            val program = if (target == DesktopTarget.WINDOWS_X64) "bin/service.exe" else "bin/service"
            if (overlays.any { File(it,program).isFile }) provided.add("service")
            resolver.prepare(app, result, provided)?.let { merge(it) }
        }
        if (extra != null) merge(extra)
        return result
    }

    internal fun compatible(file: File): Boolean = RandomAccessFile(file, "r").use { input ->
        if (input.length() < 64) return false
        val magic = input.readInt()
        when (target) {
            DesktopTarget.WINDOWS_X64 -> {
                if (magic ushr 16 != 0x4d5a) return false
                input.seek(60)
                val offset = Integer.reverseBytes(input.readInt()).toLong()
                if (offset !in 64L..(input.length() - 6)) return false
                input.seek(offset)
                input.readInt() == 0x50450000 && input.readUnsignedShort() == 0x6486
            }
            DesktopTarget.LINUX_X64 -> {
                if (magic != 0x7f454c46 || input.readUnsignedShort() != 0x0201) return false
                input.seek(18)
                input.readUnsignedShort() == 0x3e00
            }
            DesktopTarget.MACOS_ARM64 -> when (magic) {
                0xcffaedfe.toInt() -> Integer.reverseBytes(input.readInt()) == target.cpu
                0xcafebabe.toInt(), 0xcafebabf.toInt() -> {
                    val stride = if (magic == 0xcafebabe.toInt()) 20L else 32L
                    val count = input.readInt()
                    if (count !in 1..32 || 8 + count * stride > input.length()) return false
                    (0 until count).any { index ->
                        input.seek(8 + index * stride)
                        input.readInt() == target.cpu
                    }
                }
                else -> false
            }
        }
    }
}
