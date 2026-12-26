package com.webtoapp.core.webview

import com.webtoapp.core.crypto.CryptoConstants
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream

internal const val PACKAGED_WEB_METADATA_DIR = "wta_web_metadata/"

internal fun normalizePackagedWebEntry(entry: String): String = entry.removePrefix("/").trim()

internal data class PackagedWebMetadata(
    val requested: String,
    val entry: String,
    val encrypted: Boolean,
    val isolation: Boolean
) {
    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeByte(VERSION)
            it.writeUTF(requested)
            it.writeUTF(entry)
            it.writeBoolean(encrypted)
            it.writeBoolean(isolation)
        }
        return bytes.toByteArray()
    }

    companion object {
        private const val VERSION = 1

        fun decode(source: InputStream): PackagedWebMetadata? {
            val input = DataInputStream(source)
            if (input.readUnsignedByte() != VERSION) return null
            return PackagedWebMetadata(input.readUTF(), input.readUTF(), input.readBoolean(), input.readBoolean())
        }

        fun path(root: String): String = "$PACKAGED_WEB_METADATA_DIR$root.bin"
    }
}

internal class PackagedWebEntryScan(configuredEntry: String) {
    private val wanted = normalizePackagedWebEntry(configuredEntry)
    private val fallbacks = listOf("index.html", "index.htm", "main.html")
    private var matchingFallback = fallbacks.size
    private var firstHtml: String? = null
    private var foundWanted = false
    var hasFiles = false
        private set
    var encrypted = false
        private set
    var isolation = false
        private set

    fun add(asset: String, isEncrypted: Boolean = false) {
        hasFiles = true
        val plain = if (isEncrypted) asset.removeSuffix(CryptoConstants.ENCRYPTED_EXTENSION) else asset
        encrypted = encrypted || isEncrypted
        if (plain == wanted) foundWanted = true
        val fallback = fallbacks.indexOf(plain)
        if (fallback >= 0 && fallback < matchingFallback) matchingFallback = fallback

        val name = plain.substringAfterLast('/').lowercase()
        val ext = name.substringAfterLast('.', "")
        if ((ext == "html" || ext == "htm") && (firstHtml == null || plain < firstHtml!!)) firstHtml = plain
        isolation = isolation || ext == "wasm" || ext == "onnx" || name.contains("ort-wasm") || name.contains("worker")
    }

    fun metadata(): PackagedWebMetadata = PackagedWebMetadata(wanted, resolve(), encrypted, isolation)

    fun resolve(): String =
        if (foundWanted) wanted else fallbacks.getOrNull(matchingFallback) ?: firstHtml ?: wanted.ifBlank { "index.html" }
}
