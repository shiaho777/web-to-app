package com.webtoapp.ui.shell

import android.content.res.AssetManager
import com.google.gson.JsonParser
import com.webtoapp.core.logging.AppLogger
import java.io.FileNotFoundException

internal object PackagedAssetCatalog {
    private const val MAX_LENGTH = 16_384
    private val idFormat = Regex("[a-zA-Z0-9_-]{1,64}")

    fun read(assets: AssetManager, root: String, name: String, suffix: String): Map<String, String> = try {
        val manifest = assets.open("$root/$name").bufferedReader().use { reader ->
            val buffer = CharArray(MAX_LENGTH + 1)
            var size = 0
            while (size < buffer.size) {
                val count = reader.read(buffer, size, buffer.size - size)
                if (count == -1) break
                size += count
            }
            require(size <= MAX_LENGTH)
            String(buffer, 0, size)
        }
        decode(manifest, suffix).mapValues { (_, path) -> "$root/$path" }
    } catch (_: FileNotFoundException) {
        emptyMap()
    } catch (error: Exception) {
        AppLogger.w("PackagedAssetCatalog", "Cannot read $name", error)
        emptyMap()
    }

    fun decode(manifest: String, suffix: String): Map<String, String> =
        JsonParser.parseString(manifest).asJsonObject.entrySet().associate { (id, value) ->
            require(idFormat.matches(id) && value.isJsonPrimitive && value.asJsonPrimitive.isString)
            val path = value.asString
            require(path.length <= 512 && path.endsWith(suffix, ignoreCase = true))
            require(path.none { it.isISOControl() || it == '\\' || it == ':' })
            require(path.split('/').none { it.isEmpty() || it == "." || it == ".." })
            id to path
        }
}
