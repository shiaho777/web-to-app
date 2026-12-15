package com.webtoapp.core.apkbuilder

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

internal class BuildFileDigests(private val open: (File) -> InputStream = { it.inputStream() }) {
    private val buffer = ByteArray(32 * 1024)
    private val sha256 = MessageDigest.getInstance("SHA-256")
    private val referencedFiles = mutableMapOf<String, String>()
    private val directories = mutableMapOf<String, String>()

    fun hash(file: File): String {
        sha256.reset()
        open(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                sha256.update(buffer, 0, read)
            }
        }
        return sha256.digest().toHexString()
    }

    fun fingerprint(path: String?): String {
        if (path.isNullOrBlank()) return "none"
        val file = File(path)
        if (!file.isFile) return "missing"
        val digest = referencedFiles.getOrPut(file.absolutePath) { hash(file) }
        return "sha256=$digest"
    }

    fun tree(dir: File): String {
        if (!dir.isDirectory) return "missing"
        return directories.getOrPut(dir.absolutePath) {
            val digest = MessageDigest.getInstance("SHA-256")
            val prefix = dir.path.trimEnd(File.separatorChar) + File.separatorChar
            dir.walkTopDown()
                .onEnter { it == dir || it.name != ".git" }
                .onFail { _, error -> throw error }
                .filter { it.name != ".git" && it.isFile }
                .map { it.path.removePrefix(prefix).replace(File.separatorChar, '/') to it }
                .sortedBy { it.first }
                .forEach { (relative, file) ->
                    val hash = referencedFiles[file.absolutePath] ?: hash(file)
                    digest.update(relative.toByteArray())
                    digest.update(0)
                    digest.update(hash.toByteArray())
                    digest.update(0)
                }
            digest.digest().toHexString()
        }
    }
}
