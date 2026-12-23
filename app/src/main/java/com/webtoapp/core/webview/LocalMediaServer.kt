package com.webtoapp.core.webview

import android.content.Context
import android.net.Uri
import com.webtoapp.core.webview.LocalHttpServer.MemorySite
import com.webtoapp.core.webview.LocalHttpServer.MemorySite.MemoryEntry
import java.io.FileNotFoundException
import java.util.UUID

internal class LocalMediaServer : AutoCloseable {
    private var server: LocalHttpServer? = null
    private var closed = false

    @Synchronized
    fun start(context: Context, kinds: List<String>, folderKey: String?): Map<String, String> {
        if (kinds.isEmpty() && folderKey == null) return emptyMap()
        check(!closed && server == null)
        val app = context.applicationContext
        val library = LocalMediaLibrary(app, kinds, folderKey?.let { LocalDirectoryStore(app, it) })
        val token = UUID.randomUUID().toString()
        val endpoint = MemorySite(
            openFile = { route(library, it) },
            containsDirectory = { false },
            authorization = "Bearer $token"
        )
        val http = LocalHttpServer(app)
        val url = http.start(app.filesDir, owner = "LocalMedia", memorySite = endpoint)
        server = http
        return mapOf("WTA_MEDIA_URL" to url, "WTA_MEDIA_TOKEN" to token)
    }

    @Synchronized
    override fun close() {
        closed = true
        server?.stop()
        server = null
    }

    private fun route(library: LocalMediaLibrary, target: String): MemoryEntry? {
        if (!target.startsWith("/") || target.startsWith("//")) return null
        val uri = Uri.parse(target)
        val parts = uri.pathSegments
        val kind = parts.getOrNull(1).orEmpty()
        fun param(name: String) = uri.getQueryParameter(name).orEmpty()
        val result = mediaResult {
            when {
                parts == listOf("status") -> library.status()
                parts.size == 2 && parts.first() == "scan" -> library.scan(
                    kind,
                    param("after").ifEmpty { "0" }.toLongOrNull() ?: -1L,
                    param("limit").ifEmpty { "100" }.toIntOrNull() ?: -1,
                    param("path"),
                    param("grantId")
                )
                parts.firstOrNull() == "file" && parts.size == (if (kind == "folder") 2 else 3) -> {
                    val file = library.file(kind, parts.getOrNull(2).orEmpty(), param("path"), param("grantId"))
                    fun open(offset: Long) = file.open(offset) ?: throw FileNotFoundException()
                    return MemoryEntry(
                        file.size,
                        openAt = if (file.size >= 0) ::open else null,
                        contentType = file.mime
                    ) { open(0L) }
                }
                else -> return null
            }
        }
        val bytes = result.toString().toByteArray()
        return MemoryEntry(bytes.size.toLong(), contentType = "application/json; charset=utf-8",
            status = when (result.optString("error")) {
                "" -> 200
                "DISABLED", "NO_GRANT", "PERMISSION_DENIED", "STALE_GRANT" -> 403
                "NOT_FOUND" -> 404
                "READ_FAILED", "LOADING" -> 503
                else -> 400
            }
        ) { bytes.inputStream() }
    }
}
