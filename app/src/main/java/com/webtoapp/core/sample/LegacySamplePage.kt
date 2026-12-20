package com.webtoapp.core.sample

import android.content.Context
import com.webtoapp.util.sha256
import java.io.File

internal class LegacySamplePage private constructor(
    val file: File,
    val source: String,
    private val original: String
) {
    fun render(colors: SampleColors, stylesheet: String): String {
        val css = colors.variables + stylesheet
        val embedded = if (file.name == "views.py") css.replace("{", "{{").replace("}", "}}") else css
        val block = """<style id="webtoapp-sample-v6" data-sha256="${embedded.sha256()}">$embedded</style>"""
        return original.replaceFirst("</head>", "$block</head>")
    }

    companion object {
        private val style = Regex(
            """<style id="webtoapp-sample-v6" data-sha256="([0-9a-f]{64})">([^<]+)</style>(?=</head>)"""
        )

        private class Manifest(context: Context) {
            val hashes = context.readSampleUi("pages-v6.sha256").lineSequence()
                .filter { it.isNotBlank() }
                .associate { it.substringAfter("  ") to it.substringBefore("  ") }
            val pages = hashes.keys.filterNot { it.endsWith("/style.css") }.groupBy { it.substringAfter('/') }
                .toMutableMap().apply {
                    this["index.html"] = getValue("index.html") + getValue("dist/index.html")
                }
        }

        private var manifest: Manifest? = null

        @Synchronized
        private fun manifest(context: Context) = manifest ?: Manifest(context).also { manifest = it }

        private fun File.readCandidate(): String? {
            if (!isFile || !canRead() || length() !in 1..32768L || canonicalFile != this) return null
            return readText()
        }

        fun find(context: Context, directory: File, current: List<File>): List<LegacySamplePage> {
            val catalog = manifest(context)
            return catalog.pages.mapNotNull { (path, candidates) ->
                val file = File(directory, path)
                if (file in current) return@mapNotNull null
                val source = file.readCandidate() ?: return@mapNotNull null
                val block = style.find(source)
                val original = if (block == null) source else {
                    if (block.groupValues[2].sha256() != block.groupValues[1]) return@mapNotNull null
                    source.removeRange(block.range)
                }
                val digest = original.sha256()
                val entry = candidates.firstOrNull { catalog.hashes[it] == digest } ?: return@mapNotNull null
                val companion = catalog.hashes[entry.substringBeforeLast('/') + "/style.css"]
                if (companion != null && File(file.parentFile, "style.css").readCandidate()?.sha256() != companion) {
                    return@mapNotNull null
                }
                LegacySamplePage(file, source, original)
            }
        }
    }
}
