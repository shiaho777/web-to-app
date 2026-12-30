package com.webtoapp.core.webview

import com.webtoapp.data.model.HtmlLoadMode
import java.io.File

object HtmlRuntimeLoadInspector {
    fun prefersFileScheme(rootDir: File): Boolean {
        return !requiresLocalHttp(rootDir)
    }

    fun useFileScheme(
        mode: HtmlLoadMode,
        rootDir: File?,
        crossOriginIsolation: Boolean = false
    ): Boolean {
        return when (mode) {
            HtmlLoadMode.LOCAL_HTTP -> false
            HtmlLoadMode.AUTO -> {
                if (crossOriginIsolation) false
                else if (rootDir == null || !rootDir.isDirectory) false
                else prefersFileScheme(rootDir)
            }
            HtmlLoadMode.FILE -> {
                if (rootDir == null || !rootDir.isDirectory) true
                else !requiresRealOrigin(rootDir)
            }
        }
    }

    fun requiresLocalHttp(rootDir: File): Boolean {
        if (!rootDir.exists() || !rootDir.isDirectory) return true
        if (LocalHttpServer.shouldEnableCrossOriginIsolation(rootDir)) return true

        return anyProjectFile(rootDir) { file, name -> needsServer(file, name, localHttpSignals) }
    }

    fun requiresRealOrigin(rootDir: File): Boolean {
        if (!rootDir.exists() || !rootDir.isDirectory) return false
        return anyProjectFile(rootDir, ::requiresRealOrigin)
    }

    fun requiresRealOrigin(file: File, name: String): Boolean =
        needsServer(file, name.lowercase(), realOriginSignals)

    private fun needsServer(file: File, name: String, signals: List<String>): Boolean {
        if (name in serviceWorkerFileNames || name.endsWith("-sw.js") ||
            name in manifestFileNames || name.endsWith(".webmanifest") ||
            name.endsWith(".wasm") || name.endsWith(".mjs")) return true
        if (name.substringAfterLast('.', "") !in textExtensions) return false
        val lower = readPrefixLower(file) ?: return false
        return signals.any { lower.contains(it) } ||
            moduleScriptRegex.containsMatchIn(lower) || mjsScriptRegex.containsMatchIn(lower)
    }

    private fun anyProjectFile(rootDir: File, predicate: (File, String) -> Boolean): Boolean {
        return rootDir.walkTopDown()
            .maxDepth(6)
            .filter { it.isFile }
            .take(2000)
            .any { file -> predicate(file, file.name.lowercase()) }
    }

    private fun readPrefixLower(file: File): String? {
        return runCatching {
            val bytes = ByteArray(MAX_SCAN_BYTES)
            val length = file.inputStream().use { input ->
                var offset = 0
                while (offset < bytes.size) {
                    val read = input.read(bytes, offset, bytes.size - offset)
                    if (read <= 0) return@use offset
                    offset += read
                }
                offset
            }
            String(bytes, 0, length, Charsets.UTF_8).lowercase()
        }.getOrNull()
    }

    private val textExtensions = setOf("html", "htm", "js", "mjs", "css", "json")
    private val serviceWorkerFileNames = setOf(
        "sw.js",
        "service-worker.js",
        "serviceworker.js",
        "service_worker.js",
        "ngsw-worker.js",
    )
    private val manifestFileNames = setOf("manifest.json", "manifest.webmanifest")
    private val localHttpSignals = listOf(
        "audiocontext",
        "webkitaudiocontext",
        "localstorage",
        "sessionstorage",
        "indexeddb",
        "fetch(",
        "xmlhttprequest",
        "new worker",
        "sharedworker",
        "serviceworker",
        "navigator.serviceworker",
        "rel=\"manifest\"",
        "rel='manifest'",
        ".wasm",
        "import(",
        "http://",
        "https://"
    )
    private val realOriginSignals = listOf(
        "import(",
        "http://",
        "https://",
        ".wasm",
        ".mjs"
    )
    private val moduleScriptRegex = Regex("""<script\b[^>]*\stype\s*=\s*(?:"\s*module\s*"|'\s*module\s*'|module(?=[\s/>]))""")
    private val mjsScriptRegex = Regex("""<script\b[^>]*\ssrc\s*=\s*["']?[^"'<>]+?\.mjs(?=["'\s>?#])""")
    private const val MAX_SCAN_BYTES = 3 * 1024 * 1024
}
