package com.webtoapp.core.shell

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.UUID

private val digestPattern = Regex("[0-9a-f]{64}")
private val databasePattern = Regex(".*\\.(db|sqlite|sqlite3|db3)(-wal|-shm|-journal)?", RegexOption.IGNORE_CASE)
private val sourceExtensions = setOf("js", "mjs", "cjs", "ts", "php", "py", "pyc", "pyo", "go", "so", "wasm", "html", "htm", "css")
private val legacyMarkers = setOf(".nodejs_extracted", ".nodejs_static_extracted", ".php_extracted", ".python_extracted", ".go_extracted", ".wp_extracted", ".extracted")

private fun File.requireDirectory(): File {
    check(isDirectory || mkdirs()) { "Cannot create $path" }
    return this
}

private fun File.contentHash(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val bytes = ByteArray(32768)
        while (true) {
            val read = input.read(bytes)
            if (read < 0) break
            digest.update(bytes, 0, read)
        }
    }
    return digest.digest().toHexString()
}

internal fun packagedAssetDigest(context: Context, root: String): String {
    return try {
        context.assets.open(StartupAssetIndex.digestPath(root)).bufferedReader().use { it.readText() }
            .also { check(digestPattern.matches(it)) }
    } catch (_: FileNotFoundException) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32768)
        fun visit(path: String) {
            val children = context.assets.list(path).orEmpty()
            if (children.isNotEmpty()) {
                children.sorted().forEach { visit("$path/$it") }
                return
            }
            val file = MessageDigest.getInstance("SHA-256")
            context.assets.open(path).use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    file.update(buffer, 0, read)
                }
            }
            digest.update(path.toByteArray())
            digest.update(0)
            digest.update(file.digest())
        }
        visit(root)
        digest.digest().toHexString()
    }
}

internal class RuntimeProjectFiles(directory: File) {
    private val parent = requireNotNull(directory.parentFile).canonicalFile
    private val project = File(parent, directory.name)
    private val state = File(parent, ".wta-runtime/${project.name}")
    private val previous = File(state, "previous")
    private val staged = File(state, "staged")
    private val marker = ".wta-bundle"
    private val manifests = File(state, "manifests")
    val data = File(state, "data")

    init {
        require(project.canonicalFile == project && state.canonicalFile == state)
        state.requireDirectory()
    }

    private fun recover() {
        if (previous.exists()) {
            if (!project.exists()) check(previous.renameTo(project))
            else check(previous.deleteRecursively())
        }
        if (staged.exists()) check(staged.deleteRecursively())
    }

    fun replace(prepare: (File) -> Unit) {
        recover()
        try {
            prepare(staged)
            check(staged.isDirectory)
            if (project.exists()) check(project.renameTo(previous))
            if (!staged.renameTo(project)) {
                if (previous.exists()) check(previous.renameTo(project))
                error("Cannot publish ${project.path}")
            }
            if (previous.exists() && !previous.deleteRecursively()) {
                AppLogger.w("RuntimeProject", "Failed to remove ${previous.path}")
            }
        } finally {
            if (staged.exists()) staged.deleteRecursively()
        }
    }

    fun prepare(
        digest: String,
        bundledHashes: () -> Map<String, String> = { emptyMap() },
        extract: (File) -> Unit
    ): Boolean {
        require(digestPattern.matches(digest))
        recover()
        data.requireDirectory()
        val installed = File(project, marker).takeIf { it.isFile && it.length() == 64L }
            ?.readText()?.takeIf(digestPattern::matches)
        val baseline = installed?.let { File(manifests, it) }?.takeIf { it.isFile }
        if (digest == installed && baseline != null) return false
        val original = baseline?.let(::readManifest)
        val manifest = File(manifests.requireDirectory(), digest)
        replace { next ->
            extract(next)
            val hashes = bundledHashes()
            val incoming = next.walkTopDown().onFail { _, error -> throw error }.filter { it.isFile }
                .associate { file ->
                    val path = file.relativeTo(next).invariantSeparatorsPath
                    path to (hashes[path] ?: file.contentHash())
                }
            check(incoming.isNotEmpty() && marker !in incoming)
            if (project.exists()) mergeData(next, original, incoming)
            val pending = File(state, "pending")
            DataOutputStream(pending.outputStream().buffered()).use { out ->
                out.writeInt(incoming.size)
                for ((path, hash) in incoming) {
                    out.writeUTF(path)
                    out.writeUTF(hash)
                }
            }
            check(pending.renameTo(manifest))
            File(next, marker).writeText(digest)
        }
        manifests.listFiles()?.filter { it != manifest }?.forEach { it.delete() }
        return true
    }

    private fun readManifest(file: File): Map<String, String> =
        DataInputStream(file.inputStream().buffered()).use { input ->
            buildMap {
                val count = input.readInt()
                check(count > 0)
                repeat(count) {
                    val path = input.readUTF()
                    val hash = input.readUTF()
                    check(digestPattern.matches(hash) && put(path, hash) == null)
                }
                check(input.read() == -1)
            }
        }

    private fun mergeData(next: File, original: Map<String, String>?, incoming: Map<String, String>) {
        val backup = File(state, "backups/${UUID.randomUUID()}")
        for (source in project.walkTopDown().onFail { _, error -> throw error }) {
            check(source.canonicalFile == source)
            if (!source.isFile) continue
            val path = source.relativeTo(project).invariantSeparatorsPath
            if (path == marker || path in legacyMarkers) continue
            val oldHash = original?.get(path)
            val newHash = incoming[path]
            val persistent = databasePattern.matches(source.name) || path.startsWith("wp-content/database/") ||
                path.split('/').dropLast(1).any { it == "uploads" }
            val sourceHash by lazy { source.contentHash() }
            if (newHash != null && sourceHash == newHash) continue
            if (!persistent && oldHash != null && sourceHash == oldHash) continue
            val executable = source.extension.lowercase() in sourceExtensions || source.canExecute() ||
                path.startsWith("node_modules/") || path.contains("/__pycache__/")
            val retain = persistent || (newHash == null && oldHash == null && (original != null || !executable)) ||
                (!executable && oldHash != null && oldHash == newHash)
            val target = File(next, path)
            val canKeep = retain && !target.isDirectory &&
                generateSequence(target.parentFile) { it.parentFile }.takeWhile { it != next }.none { it.isFile }
            val output = if (canKeep) target else File(backup, path)
            source.copyTo(output, overwrite = canKeep)
        }
        if (backup.exists()) AppLogger.i("RuntimeProject", "Saved previous files in ${backup.path}")
    }
}

@Synchronized
internal fun prepareRuntimeProject(context: Context, root: String, directory: File): File {
    val files = RuntimeProjectFiles(directory)
    files.prepare(packagedAssetDigest(context, root), bundledHashes = {
        try {
            context.assets.open(StartupAssetIndex.path(root)).use(StartupAssetIndex::read)
                .mapNotNull { asset -> asset.sha256?.let { asset.path to it } }.toMap()
        } catch (_: FileNotFoundException) {
            emptyMap()
        }
    }) { next ->
        extractAssetsRecursive(context, root, next)
        if (root.substringAfterLast('/') == "go_app") {
            next.walkTopDown().filter { it.isFile && it.length() > 1000 }.forEach { file ->
                if (com.webtoapp.core.golang.GoDependencyManager.parseElf(file).isValid) {
                    file.setExecutable(true, false)
                }
            }
        }
    }
    return files.data
}

internal fun Map<String, String>.withRuntimeData(data: File): Map<String, String> =
    this + ("WTA_DATA_DIR" to data.absolutePath)

internal fun resolveGoBinaryName(configured: String, detect: () -> String?): String =
    configured.trim().ifEmpty { detect().orEmpty() }

internal fun findStaticDocumentRoot(project: File, includeWeb: Boolean = false): File? {
    val candidates = buildList {
        addAll(listOf("dist", "build", "public", "static"))
        if (includeWeb) add("web")
        add("www")
        add("")
    }
    return candidates.asSequence().map { File(project, it) }.firstOrNull { File(it, "index.html").isFile }
}
