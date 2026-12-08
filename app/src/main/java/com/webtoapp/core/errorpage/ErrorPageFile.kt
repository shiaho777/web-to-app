package com.webtoapp.core.errorpage

import java.io.File

internal object ErrorPageFile {

    private const val DIR_NAME = "gecko_error_pages"
    private const val MAX_FILES = 3

    fun write(cacheDir: File, html: String): String? {
        val dir = File(cacheDir, DIR_NAME)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val file = File(dir, "error_${System.nanoTime()}.html")
        return try {
            file.writeText("\uFEFF$html", Charsets.UTF_8)
            prune(dir)
            "file://${file.absolutePath}"
        } catch (t: Throwable) {
            file.delete()
            null
        }
    }

    fun isOwnPage(uri: String?, cacheDir: File): Boolean =
        uri != null && uri.startsWith("file://${File(cacheDir, DIR_NAME).absolutePath}/")

    private fun prune(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".html") } ?: return
        if (files.size <= MAX_FILES) return
        files.sortedByDescending { it.name }
            .drop(MAX_FILES)
            .forEach { it.delete() }
    }
}
