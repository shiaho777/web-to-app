package com.webtoapp.core.host.html

import android.content.Context
import android.util.AtomicFile
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.HtmlPage
import com.webtoapp.util.HtmlProjectHelper
import com.webtoapp.util.HtmlProjectProcessor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.buffer
import okio.source

internal class LegacyHtml(private val files: List<HtmlFile>) {
    private val styles by lazy { block(HtmlFileType.CSS, styleStart, "</style>") }
    private val scripts by lazy { block(HtmlFileType.JS, scriptStart, "</script>") }

    private class Block(val assets: List<HtmlFile>, val variants: List<String>)

    private fun block(type: HtmlFileType, prefix: String, end: String): Block? {
        val assets = files.filter { it.kind == type }
        if (assets.isEmpty() || HtmlProjectHelper.exceedsInlineSizeLimit(assets)) return null
        if (assets.any { !File(it.path).isFile }) return null
        val content = assets.joinToString("\n\n") { HtmlProjectProcessor.readFileWithEncoding(File(it.path), null) }
        if (content.isBlank()) return null
        val variants = if (type == HtmlFileType.CSS) listOf(content) else {
            val script = content.trim()
            listOf(script, "$wrapperStart$script$wrapperEnd")
        }
        return Block(assets, variants.map { "$prefix$it\n$end" })
    }

    fun restore(source: String, name: String): String {
        if (scriptStart !in source && styleStart !in source) return source
        val folder = File(name).parentFile ?: File("")
        var result = source
        for (start in listOf(styleStart, scriptStart)) {
            if (start !in result) continue
            val block = (if (start == styleStart) styles else scripts) ?: continue
            val tag = if (start == styleStart) "style" else "script"
            val matches = HtmlPage(result).document.select(tag).map { it.sourceRange().startPos() }
                .filter { it >= 0 && result.startsWith(start, it) }
            var linked = false
            for (at in matches.asReversed()) {
                val text = block.variants.firstOrNull { result.startsWith(it, at) } ?: continue
                val end = "</$tag>"
                val tail = text.substringAfter(end, "").trimStart()
                var from = at
                if (tail.endsWith(end) && tail.length > end.length) {
                    while (from >= tail.length) {
                        var before = from
                        while (before > 0 && result[before - 1].isWhitespace()) before--
                        if (before < tail.length || !result.startsWith(tail, before - tail.length)) break
                        from = before - tail.length
                    }
                }
                val links = if (linked) "" else HtmlAssetLinks.tags(folder, block.assets)
                result = result.replaceRange(from, at + text.length, links)
                linked = true
            }
        }
        return result
    }

    companion object {
        private val marker = "/* Inlined ".encodeUtf8()
        private const val styleStart = "<style>\n/* Inlined CSS */\n"
        private const val scriptStart = "<script>\n/* Inlined JS */\n"
        private const val wrapperStart = "(function() {\n    'use strict';\n\n    function initApp() {\n        try {\n"
        private const val wrapperEnd = """
        } catch (e) {
            console.error('[WebToApp] JS execution error:', e);
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initApp);
    } else {
        initApp();
    }
})();"""

        suspend fun repair(context: Context, app: WebApp) {
            if (app.appType != AppType.HTML) return
            val config = app.htmlConfig ?: return
            if (config.projectId.isBlank()) return
            withContext(Dispatchers.IO) {
                if (config.files.none { it.kind == HtmlFileType.CSS || it.kind == HtmlFileType.JS }) return@withContext
                val root = File(context.filesDir, "html_projects").canonicalFile
                val project = File(root, config.projectId).canonicalFile
                if (project.parentFile != root || !project.isDirectory) return@withContext
                val files = config.files.map { it.copy(path = File(project, it.name).absolutePath) }
                val pages = files.filter { it.kind == HtmlFileType.HTML }
                if (pages.any { !File(it.path).canonicalFile.startsWith(project) }) return@withContext
                HtmlHistory.lock.withLock {
                    val legacy = LegacyHtml(files)
                    for (page in pages) {
                        val file = File(page.path)
                        if (!file.isFile || file.length() > 7L * 1024 * 1024) continue
                        val bytes = file.source().buffer().use {
                            if (it.indexOf(marker) < 0) null else it.readByteArray()
                        } ?: continue
                        val source = bytes.toString(Charsets.UTF_8)
                        if (files.any { !File(it.path).canonicalFile.startsWith(project) }) return@withLock
                        val restored = legacy.restore(source, page.name)
                        if (restored == source || !source.toByteArray().contentEquals(bytes)) continue
                        val output = AtomicFile(file)
                        val stream = output.startWrite()
                        try {
                            stream.write(restored.toByteArray())
                            output.finishWrite(stream)
                        } catch (failure: Throwable) {
                            output.failWrite(stream)
                            throw failure
                        }
                    }
                }
            }
        }
    }
}
