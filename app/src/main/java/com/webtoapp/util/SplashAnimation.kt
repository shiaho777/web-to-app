package com.webtoapp.util

import android.content.Context
import android.util.Base64
import com.airbnb.lottie.LottieDrawable
import com.airbnb.lottie.LottieCompositionFactory
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.data.model.SplashType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

internal object SplashAnimation {
    const val MAX_BYTES = 8 * 1024 * 1024
    enum class Problem { SIZE, ASSET, EXPRESSION, INVALID }
    class Invalid(val problem: Problem) : IllegalArgumentException(problem.name)

    fun read(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val count = input.read(chunk)
            if (count < 0) return output.toByteArray()
            if (output.size() + count > MAX_BYTES) throw Invalid(Problem.SIZE)
            output.write(chunk, 0, count)
        }
    }

    fun validate(document: String) {
        val root = JsonParser.parseString(document).asJsonObject
        fun checkProperties(value: com.google.gson.JsonElement, depth: Int) {
            require(depth < 96)
            when {
                value.isJsonObject -> value.asJsonObject.entrySet().forEach { (key, child) ->
                    if (key == "x" && child.isJsonPrimitive && child.asJsonPrimitive.isString) {
                        throw Invalid(Problem.EXPRESSION)
                    }
                    checkProperties(child, depth + 1)
                }
                value.isJsonArray -> value.asJsonArray.forEach { checkProperties(it, depth + 1) }
            }
        }
        checkProperties(root, 0)
        fun number(key: String) = root.get(key).asDouble.also { require(it.isFinite()) }
        require(number("w") in 1.0..16384.0 && number("h") in 1.0..16384.0)
        val frameRate = number("fr")
        require(frameRate > 0 && (number("op") - number("ip")) / frameRate in 0.001..300.0)
        require(root.getAsJsonArray("layers").size() > 0)
        var pixels = 0L
        val assets = mutableMapOf<String, JsonObject>()
        root.getAsJsonArray("assets")?.forEach { element ->
            val asset = element.asJsonObject
            val id = asset.get("id").asString
            require(assets.put(id, asset) == null)
            val image = asset.get("p")?.asString ?: return@forEach
            if (!image.startsWith("data:image/") || !image.contains(";base64,")) throw Invalid(Problem.ASSET)
            val data = Base64.decode(image.substringAfter(";base64,"), Base64.DEFAULT)
            val bounds = BoundedBitmaps.imageBounds(data)
            val width = asset.get("w").asLong
            val height = asset.get("h").asLong
            require(bounds.outWidth > 0 && bounds.outHeight > 0 && width in 1..8192 && height in 1..8192)
            pixels += maxOf(bounds.outWidth.toLong() * bounds.outHeight, width * height)
            if (pixels > 4_194_304) throw Invalid(Problem.SIZE)
        }
        var count = 0
        fun checkLayers(composition: JsonObject, depth: Int) {
            require(depth < 32)
            val layers = composition.getAsJsonArray("layers")
            val parents = mutableMapOf<Long, Long>()
            layers.forEach { layer ->
                val item = layer.asJsonObject
                val id = item.get("ind")?.asLong ?: return@forEach
                item.get("parent")?.let { parents[id] = it.asLong }
            }
            for (id in parents.keys) {
                var current = id
                var hops = 0
                while (true) {
                    current = parents[current] ?: break
                    require(++hops <= 128 && current != id)
                }
            }
            layers.forEach { layer ->
                require(++count <= 4096)
                val item = layer.asJsonObject
                val type = item.get("ty").asInt
                if (type == 0 || type == 2) {
                    val child = assets[item.get("refId")?.asString] ?: throw Invalid(Problem.ASSET)
                    if (type == 0) checkLayers(child, depth + 1) else require(child.has("p"))
                }
            }
        }
        checkLayers(root, 0)
    }

    fun parse(bytes: ByteArray): LottieDrawable {
        if (bytes.size > MAX_BYTES) throw Invalid(Problem.SIZE)
        val document = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        validate(document)
        val result = LottieCompositionFactory.fromJsonStringSync(document, null)
        val composition = result.value ?: throw Invalid(Problem.INVALID)
        require(composition.duration.isFinite() && composition.duration in 1f..300000f && composition.layers.isNotEmpty())
        if (composition.warnings.any { it.contains("expression", ignoreCase = true) }) throw Invalid(Problem.EXPRESSION)
        return LottieDrawable().apply {
            setSafeMode(true)
            setComposition(composition)
        }
    }

    fun load(context: Context, path: String?): LottieDrawable {
        val bytes = if (path != null) {
            File(path).inputStream().use(::read)
        } else {
            val asset = SplashType.assetPath(SplashType.LOTTIE.name)
            val decryptor = AssetDecryptor(context)
            if (decryptor.isEncrypted(asset)) decryptor.loadAsset(asset) else context.assets.open(asset).use(::read)
        }
        return parse(bytes)
    }
}
