package com.webtoapp.core.host.html

import android.net.Uri
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.util.HtmlPage
import com.webtoapp.util.HtmlProjectHelper
import com.webtoapp.util.HtmlProjectProcessor
import java.io.File
import org.jsoup.nodes.Element

internal class HtmlAssetLinks(
    private val files: List<HtmlFile>,
    private val entry: String,
    private val previous: List<HtmlFile> = emptyList()
) {
    private val byName = files.associateBy { it.name }
    private val used = mutableSetOf<String>()
    private val previousNames = previous.mapTo(mutableSetOf()) { it.name }
    private val pages = files.filter { it.kind == HtmlFileType.HTML }
    private val legacy = LegacyHtml(previous.ifEmpty { files })
    private var modules = files.any { it.name.endsWith(".mjs", true) }

    fun prepare(): Map<String, String> {
        if (HtmlProjectHelper.exceedsInlineSizeLimit(pages)) return emptyMap()
        val result = mutableMapOf<String, String>()
        val first = pages.firstOrNull { it.name == entry } ?: pages.firstOrNull() ?: return emptyMap()
        for (file in pages.filterNot { it == first } + first) {
            val original = HtmlProjectProcessor.readFileWithEncoding(File(file.path), null)
            val content = legacy.restore(original, file.name)
            val page = HtmlPage(content)
            page.prepareMetadata()
            val hasBase = page.document.selectFirst("base[href]") != null
            val folder = File(file.name).parentFile ?: File("")
            for (tag in page.document.select("[src], [href]")) {
                if (tag.closest("template") != null) continue
                val name = if (tag.hasAttr("src")) "src" else "href"
                val value = tag.attr(name).trim()
                if (tag.hasAttr(managed)) {
                    val target = resolve(folder, value)
                    if (target !in byName && target in previousNames && isDependency(tag)) {
                        page.removeEmptyTag(tag)
                        continue
                    }
                }
                if (value.startsWith("//")) {
                    page.attribute(tag, name) { "https:$it" }
                    continue
                }
                if (hasBase || !local(value)) continue
                val target = resolve(folder, value)
                val path = target.takeIf { it in byName }
                    ?: target.substringAfterLast('/').takeIf { it in byName && isDependency(tag) }
                if (path != null && isDependency(tag)) used += path
                if (path != null && (value.startsWith('/') || path != target)) {
                    page.attribute(tag, name) { raw ->
                        val suffix = raw.dropWhile { it != '?' && it != '#' }
                        relative(folder, path) + suffix
                    }
                }
            }
            if (page.document.select("script").any { it.attr("type").trim().equals("module", true) }) modules = true
            if (file == first && !hasBase) {
                val loose = files.filter { it.name !in used && it.name !in previousNames && '/' !in it.name }
                val styles = loose.filter { it.kind == HtmlFileType.CSS }
                val scripts = loose.filter { it.kind == HtmlFileType.JS && !modules }
                if (styles.isNotEmpty()) page.appendStyles(tags(folder, styles))
                if (scripts.isNotEmpty()) page.appendScripts(tags(folder, scripts))
            }
            result[file.name] = page.render()
        }
        return result
    }

    private fun isDependency(tag: Element) = tag.normalName() == "script" ||
        tag.normalName() == "link" && tag.attr("rel").split(whitespace).any {
            it.equals("stylesheet", true) || it.equals("modulepreload", true)
        }

    private fun resolve(folder: File, value: String): String {
        val path = Uri.decode(value.substringBefore('?').substringBefore('#'))
        val file = if (path.startsWith('/')) File(path.dropWhile { it == '/' }) else folder.resolve(path)
        return file.normalize().invariantSeparatorsPath
    }

    private fun local(value: String) = value.isNotEmpty() && value.first() !in "#?" &&
        !scheme.containsMatchIn(value) && value.none { it in "{}<>\u0060" }

    companion object {
        private const val managed = "data-webtoapp-asset"
        private val scheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
        private val whitespace = Regex("\\s+")

        private fun relative(folder: File, name: String): String {
            val path = File(name).relativeTo(folder).invariantSeparatorsPath
            return Uri.encode(path, "/").replace("'", "%27")
        }

        internal fun tags(folder: File, assets: List<HtmlFile>): String = assets.joinToString("") {
            val path = relative(folder, it.name)
            if (it.kind == HtmlFileType.CSS) """<link rel="stylesheet" href="$path" $managed>"""
            else """<script src="$path" $managed></script>"""
        }
    }
}

internal val HtmlFile.kind: HtmlFileType
    get() = HtmlProjectHelper.detectFileType(name).takeUnless { it == HtmlFileType.OTHER } ?: type
