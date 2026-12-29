package com.webtoapp.core.desktopbuilder

import okhttp3.HttpUrl
import org.json.JSONException
import org.json.JSONObject

internal class DesktopScriptAssets(
    private val document: HttpUrl,
    private val discover: (HttpUrl, String, Boolean) -> Unit
) {
    private val imports = linkedMapOf<String, HttpUrl>()
    private val scopes = linkedMapOf<String, MutableMap<String, HttpUrl>>()
    private var mappings = 0
    private var references = 0

    private fun address(value: String) = value.startsWith("./") || value.startsWith("../") ||
        value.startsWith('/') || value.startsWith("https://", true) || value.startsWith("http://", true)

    fun importMap(source: String) {
        if (source.length > 262144 || mappings >= 1024) return
        val map = try {
            JSONObject(source)
        } catch (_: JSONException) {
            return
        }
        fun collect(entries: JSONObject?, target: MutableMap<String, HttpUrl>) {
            entries ?: return
            for (key in entries.keys()) {
                if (mappings >= 1024) break
                val value = entries.opt(key) as? String ?: continue
                if (key.isEmpty() || !address(value) || key.endsWith('/') && !value.endsWith('/')) continue
                val normalized = if (address(key)) document.resolve(key)?.toString() ?: continue else key
                if (target.containsKey(normalized)) continue
                target[normalized] = document.resolve(value) ?: continue
                mappings++
            }
        }
        collect(map.optJSONObject("imports"), imports)
        val groups = map.optJSONObject("scopes") ?: return
        for (key in groups.keys()) {
            if (scopes.size >= 128) break
            val scope = document.resolve(key)?.toString() ?: continue
            collect(groups.optJSONObject(key), scopes.getOrPut(scope) { linkedMapOf() })
        }
    }

    private fun resolve(base: HttpUrl, name: String): HttpUrl? {
        val url = if (address(name)) base.resolve(name) else null
        val specifier = url?.toString() ?: name
        fun mapped(entries: Map<String, HttpUrl>): HttpUrl? {
            entries[specifier]?.let { return it }
            val key = entries.keys.filter { it.endsWith('/') && specifier.startsWith(it) }.maxByOrNull { it.length } ?: return null
            val root = entries.getValue(key)
            return root.resolve(specifier.removePrefix(key))?.takeIf { it.toString().startsWith(root.toString()) }
        }
        val referrer = base.toString()
        for (scope in scopes.keys.filter { it == referrer || it.endsWith('/') && referrer.startsWith(it) }.sortedByDescending { it.length }) {
            mapped(scopes.getValue(scope))?.let { return it }
        }
        return mapped(imports) ?: url
    }

    fun scan(base: HttpUrl, source: String) {
        var index = 0
        var previous = ""
        var call = ""
        var declaration = false
        var nesting = 0
        val limit = source.length
        fun space() {
            while (index < limit) {
                when {
                    source[index].isWhitespace() -> index++
                    source.startsWith("//", index) -> index = source.indexOf('\n', index + 2).let { if (it < 0) limit else it + 1 }
                    source.startsWith("/*", index) -> index = source.indexOf("*/", index + 2).let { if (it < 0) limit else it + 2 }
                    else -> return
                }
            }
        }
        fun string(quote: Char): String? {
            val start = index
            var literal = true
            while (index < limit) {
                val ch = source[index++]
                if (ch == quote) return if (literal && index - start <= 8193) source.substring(start, index - 1) else null
                if (ch == '\\') {
                    literal = false
                    if (index < limit) index++
                }
                if (quote == '`' && ch == '$' && source.getOrNull(index) == '{') literal = false
            }
            return null
        }
        while (index < limit && references < 2048) {
            space()
            if (index >= limit) break
            val c = source[index++]
            if (c == '"' || c == '\'' || c == '`') {
                val name = string(c)
                space()
                val next = source.getOrNull(index)
                if (!name.isNullOrBlank()) {
                    if (previous == "import" || previous == "from" && declaration ||
                        previous == "(" && call == "import" && (next == ')' || next == ',')) {
                        references++
                        resolve(base, name)?.let { discover(base, it.toString(), true) }
                        declaration = false
                    } else if (previous == "(" && next == ')' && (call == "fetch" || call == "Worker" || call == "SharedWorker")) {
                        references++
                        discover(document, name, false)
                    } else if (previous == "(" && call == "URL" && next == ',' &&
                        metaUrl.matchAt(source, index + 1) != null) {
                        references++
                        discover(base, name, false)
                    }
                }
                previous = "literal"
                continue
            }
            if (c == '/' && previous in regexPrefixes) {
                var group = false
                while (index < limit) {
                    when (source[index++]) {
                        '\\' -> if (index < limit) index++
                        '[' -> group = true
                        ']' -> group = false
                        '/' -> if (!group) break
                        '\n', '\r' -> break
                    }
                }
                previous = "literal"
                continue
            }
            if (c.isLetterOrDigit() || c == '_' || c == '$') {
                val start = index - 1
                while (index < limit && (source[index].isLetterOrDigit() || source[index] == '_' || source[index] == '$')) index++
                val word = if (index - start <= 16) source.substring(start, index) else "identifier"
                if (nesting == 0 && previous != "." && (word == "import" || word == "export")) declaration = true
                previous = if (previous == "." && word == "import") "property" else word
            } else {
                if (c == '(') {
                    call = previous
                    if (previous == "import") declaration = false
                }
                if (c == '{') nesting++
                if (c == '}' && nesting > 0) nesting--
                if (c == ';' || c == '.' && previous == "import") declaration = false
                previous = c.toString()
            }
        }
    }

    private companion object {
        val metaUrl = Regex("""\s*import\.meta\.url\s*\)""")
        val regexPrefixes = setOf("", "=", "(", "[", "{", ",", ":", "!", "?", ";", "return", "=>")
    }
}
