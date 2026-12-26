package com.webtoapp.ui.shell

import com.webtoapp.core.crypto.CryptoConstants

internal data class EncryptedHtmlCatalog(
    val files: Map<String, String>,
    val directories: Set<String>,
    val encrypted: Boolean,
) {
    fun resolveEntry(configured: String): String {
        val wanted = configured.removePrefix("/").trim()
        if (wanted.isNotEmpty() && files.containsKey(wanted)) return wanted
        listOf("index.html", "index.htm", "main.html").firstOrNull { files.containsKey(it) }?.let { return it }
        return files.keys.firstOrNull { path ->
            val name = path.substringAfterLast('/')
            name.endsWith(".html", ignoreCase = true) || name.endsWith(".htm", ignoreCase = true)
        } ?: wanted.ifBlank { "index.html" }
    }

    fun needsCrossOriginIsolation(): Boolean {
        return files.keys.any { path ->
            val name = path.substringAfterLast('/').lowercase()
            val extension = name.substringAfterLast('.', "")
            extension == "wasm" ||
                extension == "onnx" ||
                name.contains("ort-wasm") ||
                name.contains("worker")
        }
    }
}

internal fun catalogAssetTree(
    root: String,
    isEncrypted: (String) -> Boolean,
    list: (String) -> Array<out String>?,
): EncryptedHtmlCatalog {
    val files = linkedMapOf<String, String>()
    val directories = mutableSetOf<String>()
    var encrypted = false

    fun addFile(logicalDir: String, rawName: String, assetPath: String) {
        val encoded = isEncrypted(assetPath.removePrefix("$root/"))
        if (encoded) encrypted = true
        val logicalName = if (encoded) rawName.removeSuffix(CryptoConstants.ENCRYPTED_EXTENSION) else rawName
        val logical = if (logicalDir.isEmpty()) logicalName else "$logicalDir/$logicalName"
        files[logical] = assetPath
    }

    fun walk(assetPath: String, logicalDir: String, children: Array<out String>) {
        if (children.isEmpty()) return
        if (logicalDir.isNotEmpty()) directories += logicalDir
        for (child in children) {
            val childAsset = "$assetPath/$child"
            val nested = list(childAsset)
            if (nested != null && nested.isNotEmpty()) {
                val nextDir = if (logicalDir.isEmpty()) child else "$logicalDir/$child"
                walk(childAsset, nextDir, nested)
            } else {
                addFile(logicalDir, child, childAsset)
            }
        }
    }

    list(root)?.let { walk(root, "", it) }
    return EncryptedHtmlCatalog(files, directories, encrypted)
}
