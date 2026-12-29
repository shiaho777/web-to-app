package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.NetworkModule
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Request

internal object DesktopGoModules {
    private val module = Regex("[A-Za-z0-9_.~-]+(?:/[A-Za-z0-9_.~-]+)*")
    private val version = Regex("v[0-9]+[.][0-9]+[.][0-9]+(?:-[a-zA-Z0-9.-]+)?(?:[+]incompatible)?")
    private fun escape(value: String) = value.replace(Regex("[A-Z]")) { "!" + it.value.lowercase() }

    suspend fun prepare(stage: File, output: File) = coroutineScope {
        val entries = linkedSetOf<String>()
        File(stage, "go.sum").forEachLine { line ->
            if (line.isBlank()) return@forEachLine
            val fields = line.trim().split(Regex("""\s+"""))
            require(fields.size == 3 && fields[2].startsWith("h1:")) { "go.sum" }
            val path = fields[0]
            val tag = fields[1].removeSuffix("/go.mod")
            require(path.matches(module) && tag.matches(version) && path.split('/').all(DesktopProject::portableName)) { "go.sum · $path" }
            val base = escape(path) + "/@v/" + escape(tag)
            entries.add("$base.mod")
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
                    val request = Request.Builder().url("https://proxy.golang.org/$relative").build()
                    NetworkModule.downloadClient.newCall(request).execute().use { response ->
                        check(response.isSuccessful) { "$relative · HTTP " + response.code }
                        val input = requireNotNull(response.body).byteStream()
                        target.outputStream().buffered().use { out ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                require(remaining.addAndGet(-n.toLong()) >= 0) { Strings.desktopCorrupt }
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                }
            }.awaitAll()
        }
    }
}
