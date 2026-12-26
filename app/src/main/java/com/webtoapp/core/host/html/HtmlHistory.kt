package com.webtoapp.core.host.html

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex

internal data class HtmlSnapshot(
    @SerializedName("entry") val entry: String,
    @SerializedName("files") val files: Map<String, String>
) {
    fun changesFrom(previous: HtmlSnapshot): HtmlChanges = HtmlChanges(
        added = (files.keys - previous.files.keys).sorted(),
        modified = files.keys.filter { it in previous.files && files[it] != previous.files[it] }.sorted(),
        removed = (previous.files.keys - files.keys).sorted()
    )
}

internal data class HtmlChanges(
    val added: List<String>,
    val modified: List<String>,
    val removed: List<String>
)

internal data class HtmlRevision(
    @SerializedName("number") val number: Int,
    @SerializedName("parent") val parent: Int?,
    @SerializedName("time") val time: Long,
    @SerializedName("note") val note: String,
    @SerializedName("version") val version: String,
    @SerializedName("code") val code: Int,
    @SerializedName("added") val added: Int,
    @SerializedName("modified") val modified: Int,
    @SerializedName("removed") val removed: Int,
    @SerializedName("manifest") val manifest: String
)

internal data class HtmlUpdate(
    val before: HtmlSnapshot,
    val after: HtmlSnapshot,
    val parent: HtmlRevision? = null,
    val note: String = "",
    val version: Pair<Int, String>? = null
)

internal fun nextHtmlVersion(app: WebApp, history: List<HtmlRevision>, installed: Long?): Pair<Int, String>? {
    val config = app.apkExportConfig
    val code = maxOf(
        (config?.customVersionCode ?: 1).toLong(),
        history.maxOfOrNull { it.code.toLong() } ?: 0L,
        installed ?: 0L
    )
    if (code >= 2_100_000_000L) return null
    val name = config?.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0"
    return (code + 1).toInt() to ApkBuilder.bumpVersionName(name)
}

internal fun WebApp.withHtmlVersion(version: Pair<Int, String>?): WebApp {
    if (version == null) return this
    val config = apkExportConfig ?: ApkExportConfig()
    return copy(apkExportConfig = config.copy(customVersionCode = version.first, customVersionName = version.second))
}

private fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().buffered().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}

internal class HtmlHistory(private val root: File, private val projects: File) {
    constructor(context: Context, app: WebApp) : this(
        File(context.noBackupFilesDir, "html_history/${app.id}-${app.createdAt}"),
        File(context.filesDir, "html_projects")
    )

    companion object {
        val lock = Mutex()
        private val gson = Gson()
        private val idPattern = Regex("[A-Za-z0-9_-]+")
        private val hashPattern = Regex("[0-9a-f]{64}")
    }

    private fun index(id: String): File {
        require(idPattern.matches(id))
        return File(root, "$id.json")
    }

    private fun blob(hash: String): File {
        require(hashPattern.matches(hash))
        return File(root, "objects/${hash.take(2)}/$hash")
    }

    private val staged = mutableListOf<File>()

    fun rollback() {
        staged.asReversed().forEach { it.delete() }
        staged.clear()
    }

    private fun store(source: File, hash: String) {
        val target = blob(hash)
        if (target.isFile && target.length() == source.length()) return
        target.parentFile!!.mkdirs()
        val temp = File.createTempFile("html", ".tmp", target.parentFile)
        try {
            source.copyTo(temp, overwrite = true)
            if (temp.sha256() != hash || !temp.renameTo(target)) throw IOException()
            staged.add(target)
        } finally {
            temp.delete()
        }
    }

    private fun checkedBlob(hash: String): File = blob(hash).also {
        if (it.sha256() != hash) throw IOException()
    }

    fun revisions(config: HtmlConfig): List<HtmlRevision> {
        if (!idPattern.matches(config.projectId)) return emptyList()
        val file = index(config.projectId)
        if (!file.exists()) return emptyList()
        return gson.fromJson(file.readText(), Array<HtmlRevision>::class.java).toList()
    }

    fun read(revision: HtmlRevision): HtmlSnapshot =
        gson.fromJson(checkedBlob(revision.manifest).readText(), HtmlSnapshot::class.java)

    fun snapshot(directory: File, entry: String): HtmlSnapshot {
        require(directory.isDirectory)
        val paths = sortedMapOf<String, String>()
        directory.walkTopDown().onFail { _, error -> throw error }.filter { it.isFile }.forEach { file ->
            val path = file.relativeTo(directory).invariantSeparatorsPath
            if (!path.startsWith(".changes/")) paths[path] = file.sha256()
        }
        require(entry in paths)
        return HtmlSnapshot(entry, paths)
    }

    fun snapshot(config: HtmlConfig): HtmlSnapshot {
        val directory = project(config)
        val snapshot = snapshot(directory, config.entryFile)
        require(config.files.all { it.name in snapshot.files })
        return snapshot
    }

    private fun project(config: HtmlConfig): File {
        require(idPattern.matches(config.projectId))
        return File(projects, config.projectId)
    }

    fun restore(revision: HtmlRevision, save: (String, File) -> Unit) {
        val snapshot = read(revision)
        require(snapshot.entry in snapshot.files)
        for ((path, hash) in snapshot.files) {
            require(path.isNotBlank() && '\\' !in path && path.split('/').none { it.isEmpty() || it == "." || it == ".." })
            save(path, checkedBlob(hash))
        }
    }

    private fun archive(config: HtmlConfig, snapshot: HtmlSnapshot): String {
        val directory = project(config)
        for ((path, hash) in snapshot.files) store(File(directory, path), hash)
        val temp = File.createTempFile("manifest", ".tmp", root)
        try {
            temp.writeText(gson.toJson(snapshot))
            return temp.sha256().also { store(temp, it) }
        } finally {
            temp.delete()
        }
    }

    fun stage(previous: WebApp, updated: WebApp, update: HtmlUpdate?) {
        val old = requireNotNull(previous.htmlConfig)
        val new = requireNotNull(updated.htmlConfig)
        require(new.projectId != old.projectId)
        val history = revisions(old).toMutableList()
        val before = snapshot(old)
        val after = snapshot(new)
        if (update != null) {
            require(before == update.before && after == update.after)
            update.parent?.let { require(it in history && read(it) == after) }
        }
        root.mkdirs()
        fun append(app: WebApp, snapshot: HtmlSnapshot, parent: Int?, note: String, prior: HtmlSnapshot?) {
            val changes = prior?.let(snapshot::changesFrom)
            val export = app.apkExportConfig
            history += HtmlRevision(
                history.size + 1, parent, app.updatedAt, note,
                export?.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0",
                export?.customVersionCode ?: 1,
                changes?.added?.size ?: snapshot.files.size, changes?.modified?.size ?: 0, changes?.removed?.size ?: 0,
                archive(requireNotNull(app.htmlConfig), snapshot)
            )
        }
        val last = history.lastOrNull()?.let(::read)
        if (last != before) {
            append(previous, before, history.lastOrNull()?.number, "", last)
        }
        if (before != after || update?.parent != null) {
            append(updated, after, update?.parent?.number ?: history.last().number, update?.note.orEmpty(), before)
        }
        val temp = File.createTempFile("index", ".tmp", root)
        try {
            temp.writeText(gson.toJson(history))
            val target = index(new.projectId)
            if (target.exists() || !temp.renameTo(target)) throw IOException()
            staged.add(target)
        } finally {
            temp.delete()
        }
    }

    fun discardIndex(config: HtmlConfig) {
        if (idPattern.matches(config.projectId)) index(config.projectId).delete()
    }

    fun clear() {
        if (root.exists() && !root.deleteRecursively()) throw IOException()
    }
}
