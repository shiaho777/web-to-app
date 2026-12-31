package com.webtoapp.core.host.files

import java.io.File

internal data class DocumentMatch(val line: Long, val text: String, val start: Int, val end: Int)
internal data class DocumentMatches(
    val hits: List<DocumentMatch>,
    val truncated: Boolean,
    val excerpts: List<DocumentMatch> = emptyList()
)

internal fun ManagedFileLibrary.findText(file: File, query: String, limit: Int = 100, includeContext: Boolean = false): DocumentMatches {
    require(query.isNotEmpty() && '\n' !in query && '\r' !in query && limit > 0)
    entry(file)
    val hits = mutableListOf<DocumentMatch>()
    val excerpts = mutableListOf<DocumentMatch>()
    val context = 90
    val margin = if (includeContext) 1200 else context
    val buffer = CharArray(maxOf(8192, query.length))
    var line = 1L
    var cursor = 0
    var window = ""
    file.bufferedReader().use { reader ->
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val read = reader.read(buffer)
            if (read > 0) window += String(buffer, 0, read)
            val scanEnd = if (read < 0) window.length else window.length - query.length - margin
            while (cursor < scanEnd) {
                val found = window.indexOf(query, cursor, ignoreCase = true)
                val matched = found in cursor until scanEnd
                val next = if (matched) found else scanEnd
                for (index in cursor until next) {
                    val char = window[index]
                    if (char == '\n' || char == '\r' && window.getOrNull(index + 1) != '\n') line++
                }
                cursor = next
                if (!matched) break
                if (hits.size == limit) return DocumentMatches(hits, true, excerpts)
                val end = found + query.length
                var left = found
                var right = end
                while (left > 0 && found - left < context && !window[left - 1].isLineBreak()) left--
                while (right < window.length && right - end < context && !window[right].isLineBreak()) right++
                if (window[left].isLowSurrogate() && left > 0) left--
                if (window.getOrNull(right)?.isLowSurrogate() == true) right++
                val prefix = if (left > 0 && !window[left - 1].isLineBreak()) "…" else ""
                val suffix = if (right < window.length && !window[right].isLineBreak()) "…" else ""
                val start = prefix.length + found - left
                hits += DocumentMatch(line, prefix + window.substring(left, right) + suffix, start, start + query.length)
                if (includeContext) {
                    var first = (found - margin).coerceAtLeast(0)
                    var last = (end + margin).coerceAtMost(window.length)
                    if (first > 0 && window[first].isLowSurrogate()) first--
                    if (window.getOrNull(last)?.isLowSurrogate() == true) last++
                    excerpts += DocumentMatch(line, window.substring(first, last), found - first, end - first)
                }
                cursor = end
            }
            if (read < 0) break
            val discard = (cursor - margin - 2).coerceAtLeast(0)
            window = window.substring(discard)
            cursor -= discard
        }
    }
    return DocumentMatches(hits, false, excerpts)
}

private fun Char.isLineBreak() = this == '\n' || this == '\r'
