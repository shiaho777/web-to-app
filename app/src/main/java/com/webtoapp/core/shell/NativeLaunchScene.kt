package com.webtoapp.core.shell

import android.util.Base64
import org.json.JSONObject
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

internal data class NativeLaunchScene(
    val siteId: String,
    val entry: String,
    val blocks: List<NativeLaunchBlock>
)

internal data class NativeLaunchBlock(
    val type: String,
    val text: String,
    val value: String = ""
)

internal object NativeLaunchScenes {
    const val ASSET_DIRECTORY = "wta_startup/scenes"
    private const val MAX_DOCUMENT_BYTES = 1_500_000
    private const val MAX_IMAGE_BYTES = 256_000
    private const val MAX_BLOCKS = 48

    fun read(input: InputStream): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            require(output.size() + read <= MAX_DOCUMENT_BYTES)
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    fun parse(document: String): List<NativeLaunchScene> {
        require(document.length <= MAX_DOCUMENT_BYTES && document.toByteArray().size <= MAX_DOCUMENT_BYTES)
        val root = JSONObject(document)
        require(root.getInt("version") == 1)
        val array = root.getJSONArray("scenes")
        require(array.length() in 1..16)
        val scenes = List(array.length()) { readScene(array.getJSONObject(it)) }
        require(scenes.map { it.siteId to it.entry }.toSet().size == scenes.size)
        return scenes
    }

    fun decode(document: String): NativeLaunchScene = readScene(JSONObject(document))

    fun encode(scene: NativeLaunchScene): ByteArray {
        val blocks = org.json.JSONArray()
        scene.blocks.forEach { block ->
            blocks.put(JSONObject().put("type", block.type).put("text", block.text).put("value", block.value))
        }
        return JSONObject().put("siteId", scene.siteId).put("entry", scene.entry).put("blocks", blocks)
            .toString().toByteArray(Charsets.UTF_8)
    }

    private fun readScene(root: JSONObject): NativeLaunchScene {
        val siteId = root.optString("siteId")
        require(siteId.length <= 128)
        val entry = requireNotNull(keyUrl(root.getString("entry")))
        val array = root.getJSONArray("blocks")
        require(array.length() in 1..MAX_BLOCKS)
        val blocks = List(array.length()) { index ->
            val block = array.getJSONObject(index)
            val type = block.getString("type")
            val text = block.getString("text")
            require(text.isNotBlank() && text.length <= 4096)
            val value = when (type) {
                "heading", "text" -> ""
                "link" -> {
                    val destination = requireNotNull(keyUrl(URI(entry).resolve(block.getString("value")).toString()))
                    require(origin(destination) == origin(entry))
                    destination
                }
                "image" -> {
                    val encoded = block.getString("value")
                    require(encoded.length <= (MAX_IMAGE_BYTES + 2) / 3 * 4)
                    val decoded = Base64.decode(encoded, Base64.DEFAULT)
                    require(decoded.size in 1..MAX_IMAGE_BYTES)
                    require(decoded.take(8).toByteArray().contentEquals(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)) ||
                        (decoded.size > 3 && decoded[0] == (-1).toByte() && decoded[1] == (-40).toByte()))
                    encoded
                }
                else -> error("Unsupported launch scene block")
            }
            NativeLaunchBlock(type, text, value)
        }
        return NativeLaunchScene(siteId, entry, blocks)
    }

    fun keyUrl(url: String?): String? {
        val parsed = runCatching { URI(url?.trim().orEmpty()) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.ROOT)
        val host = parsed.host?.lowercase(Locale.ROOT) ?: return null
        if (scheme !in setOf("http", "https") || parsed.rawUserInfo != null) return null
        val port = parsed.port
        if (port != -1 && port !in 1..65_535) return null
        val suffix = if (port == -1 || port == 80 && scheme == "http" || port == 443 && scheme == "https") "" else ":$port"
        val path = parsed.rawPath.ifEmpty { "/" }
        val query = parsed.rawQuery?.let { "?$it" }.orEmpty()
        val fragment = parsed.rawFragment?.let { "#$it" }.orEmpty()
        return "$scheme://$host$suffix$path$query$fragment"
    }

    private fun origin(url: String): String = URI(url).let { "${it.scheme}://${it.rawAuthority}" }

    fun assetPath(siteId: String, entry: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("$siteId\u0000$entry".toByteArray())
        return "$ASSET_DIRECTORY/${bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }}.json"
    }
}
