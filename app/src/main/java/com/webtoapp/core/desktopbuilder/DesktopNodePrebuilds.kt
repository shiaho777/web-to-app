package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.NetworkModule
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.json.JSONObject

internal class DesktopNodePrebuilds(private val pack: DesktopEnginePack, private val compiler: DesktopCompiler) {
    private data class Library(val repository: String, val filename: String)
    private val packages = mapOf(
        "better-sqlite3" to Library("WiseLibs/better-sqlite3", "better_sqlite3.node"),
        "sqlite3" to Library("TryGhost/node-sqlite3", "node_sqlite3.node"),
        "canvas" to Library("Automattic/node-canvas", "canvas.node")
    )
    private val inspector = DesktopDependencies(pack.target,"node")
    private val cache = mutableMapOf<String, File>()
    private val limit = 128L * 1024 * 1024

    suspend fun install(root: File, platform: String) {
        root.walkTopDown().onEnter { !android.system.OsConstants.S_ISLNK(android.system.Os.lstat(it.path).st_mode) }
            .onFail { _, error -> throw error }.forEach { directory ->
                currentCoroutineContext().ensureActive()
                if (!directory.isDirectory) return@forEach
                val parent = directory.parentFile ?: return@forEach
                val name = when {
                    parent.name == "node_modules" -> directory.name
                    parent.name.startsWith("@") && parent.parentFile?.name == "node_modules" -> parent.name + "/" + directory.name
                    else -> return@forEach
                }
                val library = packages[name]
                if (library == null && !File(directory,"binding.gyp").isFile && !compiler.hasModule(name)) return@forEach
                val manifest = File(directory, "package.json")
                if (!manifest.isFile) return@forEach
                val data = JSONObject(manifest.readText())
                val version = data.getString("version")
                if (data.optString("name") != name) return@forEach
                require(version.matches(Regex("""[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?""")))
                val destination = File(directory,"build/Release")
                val installed = destination.listFiles().orEmpty().filter { it.extension == "node" }
                if (installed.isNotEmpty() && installed.all(inspector::compatible) &&
                    (library == null || installed.any { it.name == library.filename })) return@forEach
                installed.forEach { check(it.delete()) { Strings.desktopCacheError } }
                val variants = File(directory,"prebuilds/$platform").listFiles().orEmpty()
                variants.filter { it.isFile && it.extension == "node" && !inspector.compatible(it) }.forEach {
                    check(it.delete()) { Strings.desktopCacheError }
                }
                if (variants.any {
                    it.isFile && it.extension == "node" && "musl" !in it.name && inspector.compatible(it) &&
                        ("napi" in it.name || "abi" + pack.nodeAbi in it.name || it.name == "node.node")
                }) return@forEach
                val key = name + "@" + version
                val existing = cache[key]
                if (existing == null) {
                    val staged = File(root.parentFile,"prebuilt-" + java.util.UUID.randomUUID())
                    val downloaded = library != null && try {
                        download(library, version, platform, staged, key)
                    } catch (error: IOException) {
                        currentCoroutineContext().ensureActive()
                        if (!File(directory,"binding.gyp").isFile && !compiler.hasModule(name)) throw error
                        false
                    }
                    if (downloaded) {
                        staged.listFiles().orEmpty().forEach {
                            require(inspector.compatible(it)) { "$key · " + Strings.desktopCorrupt }
                            it.copyTo(File(destination,it.name))
                        }
                    } else {
                        val result = File(root.parentFile,"compiled-" + java.util.UUID.randomUUID())
                        compiler.node(name,version,directory,root,result)
                        val binaries = File(result,"release")
                        require(binaries.listFiles().orEmpty().any { it.extension == "node" &&
                            (library == null || it.name == library.filename) }) { Strings.desktopCorrupt }
                        binaries.listFiles().orEmpty().filter { it.isFile }.forEach { it.copyTo(File(destination,it.name)) }
                    }
                    staged.deleteRecursively()
                    cache[key] = destination
                } else {
                    existing.listFiles().orEmpty().filter { it.isFile }.forEach { it.copyTo(File(destination,it.name)) }
                }
            }
    }

    private fun request(url: String) = NetworkModule.downloadClient.newCall(
        Request.Builder().url(url).header("User-Agent","WebToApp-desktop").build()
    ).execute()

    private suspend fun download(library: Library, version: String, platform: String, destination: File, key: String): Boolean {
        com.webtoapp.core.download.RuntimeDownloadConsent.requireDownload("$key $version")
        val repository = library.repository
        val assets = request("https://api.github.com/repos/$repository/releases/tags/v$version").use { response ->
            if (response.code == 404 || response.code in setOf(403,429) || response.code in 500..599) return false
            check(response.isSuccessful) { "$key · HTTP " + response.code }
            JSONObject(response.peekBody(4L * 1024 * 1024).string()).getJSONArray("assets")
        }
        val pattern = Regex("""^[A-Za-z0-9_.+-]+-(node|napi)-v([0-9]+)-$platform[.]tar[.]gz$""")
        val candidates = (0 until assets.length()).mapNotNull { index ->
            val asset = assets.getJSONObject(index)
            val match = pattern.matchEntire(asset.getString("name")) ?: return@mapNotNull null
            val abi = match.groupValues[2].toInt()
            when {
                match.groupValues[1] == "napi" && abi in 1..pack.napi -> abi to asset
                match.groupValues[1] == "node" && abi == pack.nodeAbi -> Int.MAX_VALUE to asset
                else -> null
            }
        }
        val asset = candidates.maxByOrNull { it.first }?.second ?: return false
        val name = asset.getString("name")
        val size = asset.getLong("size")
        require(size in 1..limit) { Strings.desktopCorrupt }
        val temp = File.createTempFile("addon-", ".tgz", destination.parentFile)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            request("https://github.com/$repository/releases/download/v$version/$name").use { response ->
                if (response.code in setOf(403,404,429) || response.code in 500..599) return false
                check(response.isSuccessful) { "$key · HTTP " + response.code }
                val input = requireNotNull(response.body).byteStream()
                temp.outputStream().buffered().use { output ->
                    val buffer = ByteArray(65536)
                    var count = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        count += n
                        require(count <= size) { Strings.desktopCorrupt }
                        hash.update(buffer,0,n)
                        output.write(buffer,0,n)
                    }
                    require(count == size) { Strings.desktopCorrupt }
                }
            }
            val digest = asset.optString("digest")
            if (digest.isNotEmpty() && digest != "null") {
                require(digest == "sha256:" + hash.digest().joinToString("") { "%02x".format(it) }) { Strings.desktopCorrupt }
            }
            check(destination.mkdirs() || destination.isDirectory)
            TarArchiveInputStream(GZIPInputStream(temp.inputStream().buffered())).use { archive ->
                var total = 0L
                var count = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = archive.nextEntry ?: break
                    require(++count < 4096 && entry.size in 0..(limit-total)) { Strings.desktopCorrupt }
                    total += entry.size
                    if (entry.isDirectory) continue
                    val filename = entry.name.substringAfterLast('/')
                    if (filename != library.filename && !filename.endsWith(".dll",true) &&
                        !filename.endsWith(".dylib") && !filename.endsWith(".so") && ".so." !in filename) continue
                    require(entry.isFile && !entry.isSymbolicLink && !entry.isLink && DesktopProject.portableName(filename))
                    val file = File(destination,filename)
                    check(file.createNewFile()) { Strings.fileLibraryInvalidName }
                    file.outputStream().use { require(archive.copyTo(it) == entry.size) { Strings.desktopCorrupt } }
                }
            }
            require(File(destination,library.filename).isFile) { "$key · " + library.filename }
        } finally {
            temp.delete()
        }
        return true
    }
}
