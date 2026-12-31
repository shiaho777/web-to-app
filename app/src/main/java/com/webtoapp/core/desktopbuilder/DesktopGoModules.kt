package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.download.ArtifactDownload
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.NetworkModule
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.security.MessageDigest
import java.util.zip.ZipFile
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

internal object DesktopGoModules {
    private val module = Regex("[A-Za-z0-9_.~-]+(?:/[A-Za-z0-9_.~-]+)*")
    private val version = Regex("v[0-9]+[.][0-9]+[.][0-9]+(?:-[a-zA-Z0-9.-]+)?(?:[+]incompatible)?")
    private fun escape(value: String) = value.replace(Regex("[A-Z]")) { "!" + it.value.lowercase() }

    suspend fun prepare(stage: File, output: File, preferChina: Boolean) = coroutineScope {
        val entries = linkedSetOf<String>()
        val sums = mutableMapOf<String, String>()
        File(stage, "go.sum").forEachLine { line ->
            if (line.isBlank()) return@forEachLine
            val fields = line.trim().split(Regex("""\s+"""))
            require(fields.size == 3 && fields[2].startsWith("h1:")) { "go.sum" }
            val path = fields[0]
            val tag = fields[1].removeSuffix("/go.mod")
            require(path.matches(module) && tag.matches(version) && path.split('/').all(DesktopProject::portableName)) { "go.sum · $path" }
            val base = escape(path) + "/@v/" + escape(tag)
            entries.add("$base.mod")
            sums[if (tag == fields[1]) "$base.zip" else "$base.mod"] = fields[2]
            if (tag == fields[1]) {
                entries.add("$base.info")
                entries.add("$base.zip")
            }
            require(entries.size <= 6000) { "go.sum" }
        }
        val remaining = AtomicLong(2_147_483_648L)
        for (batch in entries.chunked(5)) {
            batch.map { relative ->
                async(Dispatchers.IO) {
                    val target = File(output, "gomod/$relative")
                    val dir = requireNotNull(target.parentFile)
                    check(dir.mkdirs() || dir.isDirectory) { Strings.desktopCacheError }
                    val sum = sums[relative]
                    val routes = buildList {
                        if (preferChina && sum != null) add("https://goproxy.cn/$relative")
                        add("https://proxy.golang.org/$relative")
                    }
                    val key = relative.encodeUtf8().sha256().hex()
                    val partial = File(stage.parentFile, "$key.part")
                    var counted = 0L
                    ArtifactDownload.fetch(
                        NetworkModule.downloadClient, routes, target,
                        limit = 2_147_483_648L, partial = partial,
                        validate = { file -> sum == null || checksum(file, relative.endsWith(".zip")) == sum }
                    ) {
                        require(remaining.addAndGet(counted - it.received) >= 0) { Strings.desktopCorrupt }
                        counted = it.received
                    }
                }
            }.awaitAll()
        }
    }

    internal fun checksum(file: File, archive: Boolean): String {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        var remaining = 2_147_483_648L
        fun entry(name: String, stream: java.io.InputStream) {
            val digest = MessageDigest.getInstance("SHA-256")
            stream.use {
                require('\n' !in name)
                while (true) {
                    val n = it.read(buffer)
                    if (n < 0) break
                    remaining -= n
                    require(remaining >= 0)
                    digest.update(buffer, 0, n)
                }
            }
            hash.update(("${digest.digest().toByteString().hex()}  $name\n").toByteArray())
        }
        if (archive) {
            ZipFile(file).use { zip ->
                require(zip.size() <= 100000)
                zip.entries().asSequence().sortedBy { it.name.encodeUtf8() }.forEach {
                    entry(it.name, zip.getInputStream(it))
                }
            }
        } else {
            entry("go.mod", file.inputStream())
        }
        return "h1:" + hash.digest().toByteString().base64()
    }
}
