package com.webtoapp.util

import org.jsoup.nodes.Element
import org.jsoup.nodes.Range
import org.jsoup.parser.Parser

internal class HtmlPage(private val source: String) {
    val document = Parser.htmlParser().setTrackPosition(true).parseInput(source, "")
    private data class Edit(val start: Int, val end: Int, val text: String)
    private val edits = mutableListOf<Edit>()

    private fun replace(range: Range, text: String) {
        if (range.isTracked && !range.isImplicit) edits += Edit(range.startPos(), range.endPos(), text)
    }

    fun removeEmptyTag(tag: Element) {
        val start = tag.sourceRange()
        if (!start.isTracked || start.isImplicit || tag.childNodeSize() != 0) return
        val end = tag.endSourceRange().takeIf { it.isTracked && !it.isImplicit } ?: start
        edits += Edit(start.startPos(), end.endPos(), "")
    }

    fun attribute(tag: Element, name: String, change: (String) -> String) {
        val range = tag.attributes().sourceRange(name).valueRange()
        if (!range.isTracked || range.isImplicit) return
        val original = source.substring(range.startPos(), range.endPos())
        val updated = change(original)
        if (original != updated) replace(range, updated)
    }

    fun prepareMetadata(viewport: Boolean = true) {
        var hasViewport = false
        for (meta in document.select("meta")) {
            if (meta.closest("template") != null) continue
            if (meta.hasAttr("charset")) attribute(meta, "charset") { "utf-8" }
            if (meta.attr("http-equiv").equals("Content-Type", true)) {
                attribute(meta, "content") { charset.replace(it, "charset=utf-8") }
            }
            if (meta.attr("name").equals("viewport", true)) {
                hasViewport = true
                if (viewport && meta.attr("content") == legacyViewport) attribute(meta, "content") { defaultViewport }
            }
        }
        if (viewport && !hasViewport) {
            val head = document.head().sourceRange()
            val at = if (head.isTracked && !head.isImplicit) head.endPos() else startOfHead()
            edits += Edit(at, at, """<meta name="viewport" content="$defaultViewport">""")
        }
    }

    private fun startOfHead(): Int {
        val html = document.selectFirst("html")?.sourceRange()
        if (html != null && html.isTracked && !html.isImplicit) return html.endPos()
        val doctype = document.documentType()?.sourceRange()
        return if (doctype != null && doctype.isTracked) doctype.endPos() else if (source.startsWith('\uFEFF')) 1 else 0
    }

    fun appendStyles(links: String) {
        val at = document.head().endSourceRange().explicitStart()
            ?: document.body().sourceRange().explicitStart()
            ?: document.body().childNodes().firstNotNullOfOrNull { it.sourceRange().explicitStart() }
            ?: document.head().sourceRange().takeIf { it.isTracked && !it.isImplicit }?.endPos()
            ?: startOfHead()
        edits += Edit(at, at, links)
    }

    fun appendScripts(scripts: String) {
        val at = document.body().endSourceRange().explicitStart()
            ?: document.selectFirst("html")?.endSourceRange()?.explicitStart()
            ?: source.length
        edits += Edit(at, at, scripts)
    }

    private fun Range.explicitStart() = startPos().takeIf { isTracked && !isImplicit }

    fun render(): String {
        if (edits.isEmpty()) return source
        return buildString(source.length) {
            var cursor = 0
            for (edit in edits.sortedWith(compareBy(Edit::start, Edit::end))) {
                if (edit.start < cursor) continue
                append(source, cursor, edit.start)
                append(edit.text)
                cursor = edit.end
            }
            append(source, cursor, source.length)
        }
    }

    private companion object {
        val charset = Regex("""charset\s*=\s*[^"'\s;>]+""", RegexOption.IGNORE_CASE)
        const val defaultViewport = "width=device-width, initial-scale=1.0"
        const val legacyViewport = "$defaultViewport, maximum-scale=1.0, user-scalable=no"
    }
}
