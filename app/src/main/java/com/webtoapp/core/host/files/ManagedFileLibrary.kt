package com.webtoapp.core.host.files

import java.io.File
import java.io.IOException
import java.io.InputStream

internal enum class LibraryArea {
    APK, AAB, CLONES, UPDATES, LOGS, PROJECTS, PERSONAL
}

internal enum class LibrarySort { NEWEST, OLDEST, NAME, NAME_DESC, LARGEST, SMALLEST }

internal const val FILE_SEARCH_LIMIT = 500

internal data class LibraryMatches(val entries: List<LibraryEntry>, val truncated: Boolean)

internal data class LibraryEntry(
    val file: File,
    val area: LibraryArea,
    val directory: Boolean,
    val bytes: Long,
    val modified: Long,
    val containedFiles: Int? = null,
    val name: String = file.name
) {
    val path get() = file.path
}

internal data class LibraryUsage(val area: LibraryArea, val files: Int, val bytes: Long)

internal enum class FileProblem { MISSING, CHANGED, INVALID_NAME, CONFLICT, LOCATION, IO }

internal class LibraryException(val problem: FileProblem, file: File) : IOException(file.name)

internal class ManagedFileLibrary(filesDir: File, externalDir: File?, private val scratch: File = File(filesDir, ".file-library-stage")) {
    private companion object {
        val publicationLock = Any()
    }

    private val internal = filesDir.canonicalFile
    private val external = externalDir?.canonicalFile
    private val aliases = buildMap {
        if (filesDir != internal) put(filesDir, internal)
        if (externalDir != null && external != null && externalDir != external) put(externalDir, external)
    }
    val personalRoot = File(internal, "file_library")
    private val roots = buildMap<File, LibraryArea> {
        fun output(name: String, area: LibraryArea, fallback: File? = null) {
            external?.let { put(File(it, name), area) }
            fallback?.let { put(File(it, name), area) }
        }
        output("built_apks", LibraryArea.APK, internal)
        output("built_aabs", LibraryArea.AAB)
        output("cloned_apks", LibraryArea.CLONES)
        output("update_apks", LibraryArea.UPDATES, File(internal, "external"))
        output("build_logs", LibraryArea.LOGS, internal)
        for (name in listOf("html_projects", "frontend_builds", "nodejs_projects", "php_projects",
            "python_projects", "go_projects", "wordpress_projects", "docs_projects", "scraped_sites", "sample_projects")) {
            put(File(internal, name), LibraryArea.PROJECTS)
        }
        put(personalRoot, LibraryArea.PERSONAL)
    }

    fun list(area: LibraryArea?, folder: File? = null): List<LibraryEntry> {
        if (folder != null) {
            val parent = entry(folder)
            if (!parent.directory || (area != null && parent.area != area)) fail(FileProblem.LOCATION, folder)
            return children(folder, parent.area)
        }
        return roots.flatMap { (root, source) ->
            if ((area != null && source != area) || !root.exists()) emptyList()
            else children(root, source).filter(::listedAtRoot)
        }
    }

    fun searchFiles(area: LibraryArea?, folder: File?, query: String): LibraryMatches {
        val term = query.trim()
        if (term.isEmpty()) return LibraryMatches(emptyList(), false)
        val pending = ArrayDeque<LibraryEntry>()
        val matches = mutableListOf<LibraryEntry>()
        fun visit(entries: List<LibraryEntry>) {
            for (item in entries) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException()
                if (item.directory) pending.addLast(item)
                else if (item.name.contains(term, ignoreCase = true) || item.file.name.contains(term, ignoreCase = true)) {
                    matches.add(item)
                    if (matches.size > FILE_SEARCH_LIMIT) return
                }
            }
        }
        visit(list(area, folder))
        while (pending.isNotEmpty() && matches.size <= FILE_SEARCH_LIMIT) {
            val parent = pending.removeLast()
            visit(children(parent.file, parent.area))
        }
        return LibraryMatches(matches.take(FILE_SEARCH_LIMIT), matches.size > FILE_SEARCH_LIMIT)
    }

    private fun listedAtRoot(entry: LibraryEntry) = when (entry.area) {
        LibraryArea.PROJECTS -> entry.directory
        LibraryArea.PERSONAL -> true
        LibraryArea.APK, LibraryArea.CLONES, LibraryArea.UPDATES -> !entry.directory && entry.file.extension.equals("apk", true)
        LibraryArea.AAB -> !entry.directory && entry.file.extension.equals("aab", true)
        LibraryArea.LOGS -> !entry.directory
    }

    private fun children(folder: File, area: LibraryArea): List<LibraryEntry> {
        checkPath(folder)
        return (folder.listFiles() ?: fail(FileProblem.IO, folder)).mapNotNull { file ->
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            if (file.canonicalFile != file || (!file.isFile && !file.isDirectory)) null
            else describe(file, area)
        }
    }

    fun entry(path: File): LibraryEntry {
        val alias = aliases.entries.firstOrNull { path.startsWith(it.key) }
        val file = if (alias == null) path else {
            if (path != path.normalize()) fail(FileProblem.LOCATION, path)
            File(alias.value, path.relativeTo(alias.key).path)
        }
        checkPath(file)
        val root = roots.keys.firstOrNull { file != it && file.startsWith(it) } ?: fail(FileProblem.LOCATION, file)
        val area = roots.getValue(root)
        if (area != LibraryArea.PERSONAL && area != LibraryArea.PROJECTS && file.parentFile != root) fail(FileProblem.LOCATION, file)
        if (!file.exists()) fail(FileProblem.MISSING, file)
        if (!file.isFile && !file.isDirectory) fail(FileProblem.LOCATION, file)
        val result = describe(file, area)
        if (file.parentFile == root && !listedAtRoot(result)) fail(FileProblem.LOCATION, file)
        return result
    }

    fun documentKey(entry: LibraryEntry): String =
        if (external != null && entry.file.startsWith(external)) "external/" + entry.file.relativeTo(external).path
        else "internal/" + entry.file.relativeTo(internal).path

    fun entryForDocument(key: String): LibraryEntry {
        val parts = key.split('/')
        val base = when (parts.first()) {
            "internal" -> internal
            "external" -> external
            else -> null
        } ?: fail(FileProblem.LOCATION, File(key))
        if (parts.size < 3 || parts.any { it.isEmpty() || it == "." || it == ".." || '\u0000' in it }) {
            fail(FileProblem.LOCATION, File(key))
        }
        return entry(File(base, key.substringAfter('/'))).also {
            if (documentKey(it) != key) fail(FileProblem.LOCATION, it.file)
        }
    }

    private fun displayName(file: File, area: LibraryArea): String = when {
        area == LibraryArea.APK -> ExportNames.apk(file.name)
        area == LibraryArea.PERSONAL && file.parentFile == personalRoot -> ExportNames.legacyDesktop(file.name)
        else -> file.name
    }

    private fun describe(file: File, area: LibraryArea): LibraryEntry {
        val directory = file.isDirectory
        return LibraryEntry(file, area, directory, if (file.isFile) file.length() else 0, file.lastModified(),
            name = if (directory) file.name else displayName(file, area))
    }

    fun relativePath(entry: LibraryEntry): String =
        entry.file.relativeTo(roots.keys.first { entry.file.startsWith(it) }.parentFile!!).path

    fun parentFolder(file: File): File? = file.parentFile?.takeUnless { it in roots }

    fun destinationFolders(folder: File): List<File> {
        personalDirectory(folder)
        return children(folder, LibraryArea.PERSONAL).filter { it.directory }.map { it.file }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun createFolder(parent: File, name: String) {
        val target = target(personalDirectory(parent), name)
        if (!target.mkdir()) fail(FileProblem.IO, target)
    }

    fun rename(file: File, name: String) {
        requirePersonal(file)
        if (file.name == name) return
        publish(file, file.parentFile!!, name)
    }

    fun transfer(file: File, destination: File, move: Boolean) {
        val source = if (move) requirePersonal(file) else entry(file)
        val folder = personalDirectory(destination)
        if (folder.startsWith(file)) fail(FileProblem.LOCATION, folder)
        if (move) {
            publish(file, folder, source.name, numberConflicts = source.name != file.name)
            return
        }
        if (!source.directory && (source.area == LibraryArea.APK || source.name != file.name)) {
            importExport(folder, source.name) { file.inputStream() }
            return
        }
        stage(target(folder, file.name)) { container ->
            if (source.directory) {
                for (child in file.walkTopDown().onEnter { checkPath(it); true }.onFail { _, error -> throw error }) {
                    checkPath(child)
                    val output = container.resolve(child.relativeTo(file))
                    if (child.isDirectory) {
                        if (!output.mkdir()) fail(FileProblem.IO, output)
                    } else if (child.isFile) child.copyTo(output)
                    else fail(FileProblem.IO, child)
                }
            } else file.copyTo(container)
        }
    }

    fun importFile(destination: File, name: String, open: () -> InputStream) {
        importContent(target(personalDirectory(destination), name), false, open)
    }

    fun importExport(destination: File, name: String, open: () -> InputStream): File {
        val folder = personalDirectory(destination)
        validateName(folder, name)
        return importContent(File(folder, name), true, open)
    }

    private fun importContent(target: File, numberConflicts: Boolean, open: () -> InputStream): File =
        stage(target, numberConflicts) { output ->
            open().use { input -> output.outputStream().use { input.copyTo(it) } }
        }

    private fun stage(target: File, numberConflicts: Boolean = false, write: (File) -> Unit): File {
        if (!scratch.isDirectory && !scratch.mkdirs() && !scratch.isDirectory) fail(FileProblem.IO, scratch)
        val staging = File.createTempFile("file-library-", ".tmp", scratch)
        try {
            if (!staging.delete() || !staging.mkdir()) fail(FileProblem.IO, staging)
            val content = File(staging, "content")
            write(content)
            return publish(content, target.parentFile!!, target.name, numberConflicts)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun publish(source: File, parent: File, name: String, numberConflicts: Boolean = false): File = synchronized(publicationLock) {
        val output = if (numberConflicts) {
            val existing = parent.list() ?: fail(FileProblem.IO, parent)
            val names = ExportNameSet(existing.asIterable())
            if (parent == personalRoot) existing.forEach {
                val legacy = ExportNames.legacyDesktop(it)
                if (legacy != it) names.reserve(legacy)
            }
            names.reserve(name)
        } else name
        val destination = target(parent, output)
        if (!source.renameTo(destination)) fail(FileProblem.IO, destination)
        destination
    }

    fun delete(expected: LibraryEntry) {
        val current = entry(expected.file)
        if (current.directory != expected.directory || current.modified != expected.modified ||
            (!current.directory && current.bytes != expected.bytes)
        ) fail(FileProblem.CHANGED, expected.file)
        deleteCurrent(current)
    }

    fun delete(file: File) = deleteCurrent(entry(file))

    private fun deleteCurrent(source: LibraryEntry) {
        val file = source.file
        val pending = ArrayDeque<Pair<File, Boolean>>()
        pending.add(file to false)
        while (pending.isNotEmpty()) {
            val (child, visited) = pending.removeLast()
            checkPath(child.parentFile!!)
            if (!visited && child.canonicalFile == child && child.isDirectory) {
                pending.add(child to true)
                val contents = child.listFiles() ?: fail(FileProblem.IO, child)
                contents.forEach { pending.add(it to false) }
            } else if (!child.delete()) fail(FileProblem.IO, child)
        }
        if (source.area == LibraryArea.APK && file.extension.equals("apk", true)) {
            val metadata = File(file.parentFile, file.nameWithoutExtension + ".build.json")
            if (metadata.isFile && !metadata.delete()) fail(FileProblem.IO, metadata)
        }
    }

    fun folderUsage(file: File): Pair<Int, Long> {
        entry(file)
        var count = 0
        var bytes = 0L
        for (child in file.walkTopDown().onEnter { it.canonicalFile == it }.onFail { _, error -> throw error }) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            if (child.isFile && child.canonicalFile == child) {
                count++
                bytes += child.length()
            }
        }
        return count to bytes
    }

    fun measuredEntries(entries: List<LibraryEntry>): List<LibraryEntry> = entries.map { entry ->
        if (!entry.directory || entry.containedFiles != null) entry else {
            val (count, bytes) = folderUsage(entry.file)
            entry.copy(bytes = bytes, containedFiles = count)
        }
    }

    fun storageUsage(entries: List<LibraryEntry> = list(null)): List<LibraryUsage> = measuredEntries(entries).groupBy { it.area }.map { (area, entries) ->
        LibraryUsage(area, entries.sumOf { it.containedFiles ?: 1 }, entries.sumOf { it.bytes })
    }.sortedByDescending { it.bytes }

    fun preview(file: File, limit: Int = 48_000): Pair<String, Boolean> {
        entry(file)
        return file.bufferedReader().use { reader ->
            val buffer = CharArray(limit + 1)
            var count = 0
            while (count < buffer.size) {
                val read = reader.read(buffer, count, buffer.size - count)
                if (read < 0) break
                count += read
            }
            String(buffer, 0, minOf(count, limit)) to (count > limit)
        }
    }

    private fun requirePersonal(file: File): LibraryEntry =
        entry(file).also { if (it.area != LibraryArea.PERSONAL) fail(FileProblem.LOCATION, file) }

    private fun personalDirectory(folder: File): File {
        checkPath(folder)
        if (!folder.startsWith(personalRoot)) fail(FileProblem.LOCATION, folder)
        if (folder == personalRoot && !folder.exists()) folder.mkdir()
        if (!folder.isDirectory) fail(FileProblem.MISSING, folder)
        return folder
    }

    private fun validateName(parent: File, name: String) {
        if (name.isBlank() || name == "." || name == ".." || name.any { it == '/' || it == '\\' || it.isISOControl() }) {
            fail(FileProblem.INVALID_NAME, parent)
        }
    }

    private fun target(parent: File, name: String): File {
        validateName(parent, name)
        val file = File(parent, name)
        if (name in (parent.list() ?: fail(FileProblem.IO, parent))) fail(FileProblem.CONFLICT, file)
        checkPath(file)
        return file
    }

    private fun checkPath(file: File) {
        if (file != file.canonicalFile) fail(FileProblem.LOCATION, file)
    }

    private fun fail(problem: FileProblem, file: File): Nothing = throw LibraryException(problem, file)
}

internal fun List<LibraryEntry>.visibleEntries(query: String, sort: LibrarySort): List<LibraryEntry> {
    val names = compareBy<LibraryEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.path }
    val order = when (sort) {
        LibrarySort.NEWEST -> compareByDescending<LibraryEntry> { it.modified }.then(names)
        LibrarySort.OLDEST -> compareBy<LibraryEntry> { it.modified }.then(names)
        LibrarySort.NAME_DESC -> compareByDescending<LibraryEntry> { it.directory }.then(names.reversed())
        LibrarySort.NAME -> compareByDescending<LibraryEntry> { it.directory }.then(names)
        LibrarySort.SMALLEST -> compareBy<LibraryEntry> { it.bytes }.then(names)
        LibrarySort.LARGEST -> compareByDescending<LibraryEntry> { it.bytes }.then(names)
    }
    val term = query.trim()
    return filter { it.name.contains(term, true) || it.file.name.contains(term, true) }.sortedWith(order)
}

internal fun List<LibraryEntry>.knownBytes(): Long? =
    if (any { it.directory && it.containedFiles == null }) null else sumOf { it.bytes }
