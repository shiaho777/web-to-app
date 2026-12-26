package com.webtoapp.core.host.icons

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.IOException

internal sealed interface IconSource {
    data class Website(val address: HttpUrl) : IconSource

    data class Project(
        val root: String? = null,
        val entry: String = "index.html",
        val files: Map<String, String> = emptyMap(),
        val staticDirectories: List<String> = emptyList()
    ) : IconSource {
        private val origin = "https://project.invalid/".toHttpUrl()
        internal val page = origin.newBuilder().addPathSegments(entry.trimStart('/')).build()

        private fun resolve(path: String): File? {
            if (root == null) return files[path]?.let(::File)?.takeIf { it.isFile }
            val base = File(root).canonicalFile
            for (directory in listOf("") + staticDirectories) {
                val folder = if (directory.isBlank()) base else File(base, directory)
                val file = File(folder, path).canonicalFile
                if (file.path.startsWith(base.path + File.separator) && file.isFile) return file
            }
            return null
        }

        internal fun read(url: HttpUrl, limit: Long, prefix: Boolean = false): ByteArray? {
            if (url.scheme != origin.scheme || url.host != origin.host || url.port != origin.port) return null
            if (url.pathSegments.any { it.isBlank() || it == ".." || it == "." || '/' in it || '\\' in it || '\u0000' in it }) return null
            return try {
                val file = resolve(url.pathSegments.joinToString("/")) ?: return null
                val length = file.length()
                if (length < 1 || !prefix && length > limit) return null
                val bytes = ByteArray(minOf(length, limit).toInt())
                file.inputStream().buffered().use { stream ->
                    var offset = 0
                    while (offset < bytes.size) {
                        val count = stream.read(bytes, offset, bytes.size - offset)
                        if (count <= 0) return null
                        offset += count
                    }
                }
                bytes
            } catch (_: IOException) {
                null
            }
        }
    }

    companion object {
        fun directory(path: String?, staticDir: String? = null): Project? {
            if (path.isNullOrBlank()) return null
            val folders = listOfNotNull(staticDir, "public", "static", "dist", "build", "www", "wwwroot", "web")
                .filter { it.isNotBlank() }.distinct()
            return Project(path, staticDirectories = folders)
        }
    }
}
