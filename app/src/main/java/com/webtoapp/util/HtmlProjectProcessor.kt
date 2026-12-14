package com.webtoapp.util

import com.webtoapp.core.logging.AppLogger
import android.util.LruCache
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.nio.charset.Charset

object HtmlProjectProcessor {

    private const val TAG = "HtmlProjectProcessor"

    private const val MAX_ANALYZE_FILE_SIZE = 5L * 1024 * 1024

    private val encodingCache = LruCache<String, String>(50)

    private val cssLinkRegex = Regex("""<link[^>]*\shref\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val jsScriptRegex = Regex("""<script[^>]*\ssrc\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val imgSrcRegex = Regex("""<img[^>]*\ssrc\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val absolutePathRegex = Regex("""(\s)(href|src)\s*=\s*(["'])(/(?!/)[^"']+)\3""", RegexOption.IGNORE_CASE)
    private val protocolRelativeRegex = Regex("""(\s)(href|src)\s*=\s*(["'])(//[^"']+)\3""", RegexOption.IGNORE_CASE)

    private val localCssRegex = Regex("""<link[^>]*\shref\s*=\s*(["'])([^"']*\.css(?:[?#][^"']*)?)\1[^>]*>""", RegexOption.IGNORE_CASE)

    private val localJsRegex = Regex("""(?s)<script[^>]*\ssrc\s*=\s*(["'])([^"']*\.m?js(?:[?#][^"']*)?)\1[^>]*>.*?</script>""", RegexOption.IGNORE_CASE)
    private val inlinedCssBlockRegex = Regex("""(?s)<style>\s*/\* Inlined CSS \*/.*?</style>\s*""", RegexOption.IGNORE_CASE)
    private val inlinedJsBlockRegex = Regex("""(?s)<script>\s*/\* Inlined JS \*/.*?</script>\s*""", RegexOption.IGNORE_CASE)
    private val inlinedMarkerCommentRegex = Regex("""<!-- (CSS|JS) inlined -->\s*""", RegexOption.IGNORE_CASE)
    private val charsetRegex = Regex("""charset=["']?([^"'\s>]+)""", RegexOption.IGNORE_CASE)
    private val metaCharsetTagRegex = Regex("""<meta\s+charset\s*=\s*(["']?)[^"'\s>]+\1""", RegexOption.IGNORE_CASE)
    private val httpEquivCharsetRegex = Regex("""(<meta[^>]*content\s*=\s*["'][^"']*?)charset=[^"'\s;>]+(["'])""", RegexOption.IGNORE_CASE)
    private val referenceSchemeRegex = Regex("""^[a-z][a-z0-9+.-]*:""", RegexOption.IGNORE_CASE)
    private val dynamicReferenceMarkers = listOf("${'$'}{", "{{", "}}", "<%", "%>", "||", "&&")

    private val closeHeadRegex = Regex("</head>", RegexOption.IGNORE_CASE)
    private val openBodyRegex = Regex("<body", RegexOption.IGNORE_CASE)
    private val openHtmlTagRegex = Regex("<html[^>]*>", RegexOption.IGNORE_CASE)

    private val closeBodyRegex = Regex("</body>", RegexOption.IGNORE_CASE)
    private val closeHtmlRegex = Regex("</html>", RegexOption.IGNORE_CASE)

    private val openHeadRegex = Regex("<head>", RegexOption.IGNORE_CASE)

    private val legacyInjectedViewportRegex = Regex(
        """<meta\s+name\s*=\s*["']viewport["']\s+content\s*=\s*["']width=device-width,\s*initial-scale=1\.0,\s*maximum-scale=1\.0,\s*user-scalable=no["']\s*/?>""",
        RegexOption.IGNORE_CASE
    )

    data class ProjectAnalysis(
        val htmlFiles: List<FileInfo>,
        val cssFiles: List<FileInfo>,
        val jsFiles: List<FileInfo>,
        val otherFiles: List<FileInfo>,
        val issues: List<ProjectIssue>,
        val suggestions: List<String>
    )

    data class FileInfo(
        val name: String,
        val path: String,
        val size: Long,
        val encoding: String?,
        val references: List<ResourceReference> = emptyList()
    )

    data class ResourceReference(
        val type: ReferenceType,
        val originalPath: String,
        val resolvedPath: String?,
        val isValid: Boolean,
        val issue: String? = null
    )

    enum class ReferenceType {
        CSS_LINK,
        JS_SCRIPT,
        IMAGE,
        CSS_IMPORT,
        CSS_URL,
        OTHER
    }

    data class ProjectIssue(
        val severity: IssueSeverity,
        val type: IssueType,
        val message: String,
        val file: String? = null,
        val suggestion: String? = null
    )

    enum class IssueSeverity {
        ERROR,
        WARNING,
        INFO
    }

    enum class IssueType {
        MISSING_FILE,
        ABSOLUTE_PATH,
        ENCODING_ISSUE,
        STRUCTURE_ISSUE,
        SYNTAX_ERROR,
        EXTERNAL_RESOURCE
    }

    fun analyzeProject(
        htmlFilePath: String?,
        cssFilePath: String?,
        jsFilePath: String?,
        additionalFiles: List<String> = emptyList(),
        projectFiles: Map<String, String>? = null
    ): ProjectAnalysis {
        val issues = mutableListOf<ProjectIssue>()
        val suggestions = mutableListOf<String>()

        val htmlFiles = mutableListOf<FileInfo>()
        val cssFiles = mutableListOf<FileInfo>()
        val jsFiles = mutableListOf<FileInfo>()
        val otherFiles = mutableListOf<FileInfo>()

        htmlFilePath?.let { path ->
            val file = File(path)
            if (file.exists()) {
                val encoding = detectEncoding(file)

                val references = if (file.length() <= MAX_ANALYZE_FILE_SIZE) {
                    val content = readFileWithEncoding(file, encoding)
                    val pageName = projectFiles?.entries?.firstOrNull { it.value == path }?.key ?: file.name
                    val parent = File(pageName).parentFile
                    val extraPaths = additionalFiles.associateBy { File(it).name }
                    analyzeHtmlReferences(content) { reference ->
                        val relative = File(parent, reference).normalize().invariantSeparatorsPath
                        if (projectFiles != null) {
                            projectFiles[relative]?.let(::File)
                        } else {
                            extraPaths[relative]?.let(::File) ?: File(file.parentFile, reference)
                        }
                    }
                } else {
                    issues.add(ProjectIssue(
                        severity = IssueSeverity.INFO,
                        type = IssueType.STRUCTURE_ISSUE,
                        message = Strings.htmlFileTooLarge.replace("%s", (file.length() / 1024 / 1024).toString()),
                        file = file.name
                    ))
                    emptyList()
                }

                htmlFiles.add(FileInfo(
                    name = file.name,
                    path = path,
                    size = file.length(),
                    encoding = encoding,
                    references = references
                ))

                references.forEach { ref ->
                    if (!ref.isValid) {
                        issues.add(ProjectIssue(
                            severity = IssueSeverity.WARNING,
                            type = if (ref.originalPath.startsWith("/")) IssueType.ABSOLUTE_PATH else IssueType.MISSING_FILE,
                            message = ref.issue ?: "${Strings.resourceReferenceIssue}: ${ref.originalPath}",
                            file = file.name,
                            suggestion = when {
                                ref.originalPath.startsWith("/") -> Strings.suggestUseRelativePath
                                else -> Strings.suggestEnsureFileImported.replace("%s", ref.originalPath)
                            }
                        ))
                    }
                }
            } else {
                issues.add(ProjectIssue(
                    severity = IssueSeverity.ERROR,
                    type = IssueType.MISSING_FILE,
                    message = "${Strings.htmlFileNotFound}: $path"
                ))
            }
        }

        cssFilePath?.let { path ->
            val file = File(path)
            if (file.exists()) {
                val encoding = detectEncoding(file)
                cssFiles.add(FileInfo(
                    name = file.name,
                    path = path,
                    size = file.length(),
                    encoding = encoding
                ))

                if (encoding != "UTF-8" && encoding != null) {
                    issues.add(ProjectIssue(
                        severity = IssueSeverity.WARNING,
                        type = IssueType.ENCODING_ISSUE,
                        message = Strings.cssEncodingWarning.replace("%s", encoding ?: "unknown"),
                        file = file.name,
                        suggestion = Strings.suggestSaveAsUtf8
                    ))
                }
            }
        }

        jsFilePath?.let { path ->
            val file = File(path)
            if (file.exists()) {
                val encoding = detectEncoding(file)

                jsFiles.add(FileInfo(
                    name = file.name,
                    path = path,
                    size = file.length(),
                    encoding = encoding
                ))

                if (file.length() <= MAX_ANALYZE_FILE_SIZE) {
                    val content = readFileWithEncoding(file, encoding)

                    checkJsIssues(content, file.name, issues)
                }
            }
        }

        if (htmlFiles.isNotEmpty()) {
            val references = htmlFiles.flatMap { it.references }
            val needsCss = cssFiles.isEmpty() && references.any { it.type == ReferenceType.CSS_LINK }
            val needsJs = jsFiles.isEmpty() && references.any { it.type == ReferenceType.JS_SCRIPT }
            if (needsCss || needsJs) {
                suggestions.add(Strings.suggestExternalFilesDetected)
            }
        }

        if (issues.any { it.type == IssueType.ABSOLUTE_PATH }) {
            suggestions.add(Strings.suggestUseRelativePathsForAll)
        }

        return ProjectAnalysis(
            htmlFiles = htmlFiles,
            cssFiles = cssFiles,
            jsFiles = jsFiles,
            otherFiles = otherFiles,
            issues = issues,
            suggestions = suggestions
        )
    }

    fun processHtmlContent(
        htmlContent: String,
        cssContent: String?,
        jsContent: String?,
        fixPaths: Boolean = true,
        removeLocalRefs: Boolean = true
    ): String {
        var result = htmlContent

        if (fixPaths) {
            result = fixResourcePaths(result)
        }

        if (removeLocalRefs) {
            result = removeLocalResourceReferences(result,
                hasCssContent = !cssContent.isNullOrBlank(),
                hasJsContent = !jsContent.isNullOrBlank())
        }

        if (!cssContent.isNullOrBlank()) {
            result = inlineCss(result, cssContent)
        }

        if (!jsContent.isNullOrBlank()) {
            result = inlineJs(result, jsContent)
        }

        result = legacyInjectedViewportRegex.replace(result, """<meta name="viewport" content="width=device-width, initial-scale=1.0">""")

        if (!result.contains("viewport", ignoreCase = true)) {
            result = addViewportMeta(result)
        }

        result = rewriteCharsetDeclaration(result)

        return result
    }

    fun rewriteCharsetDeclaration(html: String): String {
        var result = metaCharsetTagRegex.replace(html) { match ->
            val quote = match.groupValues[1]
            "<meta charset=${quote}utf-8${quote}"
        }
        result = httpEquivCharsetRegex.replace(result) { match ->
            val prefix = match.groupValues[1]
            val quote = match.groupValues[2]
            "${prefix}charset=utf-8${quote}"
        }
        return result
    }

    private fun fixResourcePaths(html: String): String {
        var result = html

        result = protocolRelativeRegex.replace(result) { match ->
            val prefix = match.groupValues[1]
            val attr = match.groupValues[2]
            val quote = match.groupValues[3]
            val path = match.groupValues[4]
            if (isDynamicReference(path)) match.value else "$prefix$attr=${quote}https:$path$quote"
        }

        result = absolutePathRegex.replace(result) { match ->
            val prefix = match.groupValues[1]
            val attr = match.groupValues[2]
            val quote = match.groupValues[3]
            val path = match.groupValues[4]
            if (isDynamicReference(path)) match.value else "$prefix$attr=$quote.$path$quote"
        }

        return result
    }

    private fun removeLocalResourceReferences(
        html: String,
        hasCssContent: Boolean = true,
        hasJsContent: Boolean = true
    ): String {
        var result = html

        if (hasCssContent) {
            result = inlinedCssBlockRegex.replace(result, "")
            result = localCssRegex.replace(result) { match ->
                if (shouldAnalyzeLocalReference(match.groupValues[2])) "<!-- CSS inlined -->" else match.value
            }
        }

        if (hasJsContent) {
            result = inlinedJsBlockRegex.replace(result, "")
            result = inlinedMarkerCommentRegex.replace(result, "")
            result = localJsRegex.replace(result) { match ->
                if (shouldAnalyzeLocalReference(match.groupValues[2])) "<!-- JS inlined -->" else match.value
            }
        }

        return result
    }

    private fun inlineCss(html: String, css: String): String {
        val styleTag = "<style>\n/* Inlined CSS */\n$css\n</style>"
        val escapedStyleTag = Regex.escapeReplacement(styleTag)

        return when {
            html.contains("</head>", ignoreCase = true) -> {
                html.replaceFirst(closeHeadRegex, "$escapedStyleTag\n</head>")
            }
            html.contains("<body", ignoreCase = true) -> {
                html.replaceFirst(openBodyRegex, "$escapedStyleTag\n<body")
            }
            html.contains("<html", ignoreCase = true) -> {
                val match = openHtmlTagRegex.find(html)
                if (match != null) {
                    html.substring(0, match.range.last + 1) +
                        "\n<head>\n$styleTag\n</head>" +
                        html.substring(match.range.last + 1)
                } else {
                    "$styleTag\n$html"
                }
            }
            else -> "$styleTag\n$html"
        }
    }

    private fun inlineJs(html: String, js: String): String {
        val wrappedJs = wrapJsForSafeExecution(js)
        val scriptTag = "<script>\n/* Inlined JS */\n$wrappedJs\n</script>"
        val escapedScriptTag = Regex.escapeReplacement(scriptTag)

        return when {
            html.contains("</body>", ignoreCase = true) -> {
                html.replaceFirst(closeBodyRegex, "$escapedScriptTag\n</body>")
            }
            html.contains("</html>", ignoreCase = true) -> {
                html.replaceFirst(closeHtmlRegex, "$escapedScriptTag\n</html>")
            }
            else -> "$html\n$scriptTag"
        }
    }

    private fun wrapJsForSafeExecution(js: String): String {
        val trimmed = js.trim()
        if (trimmed.isEmpty()) return ""

        val hasWrapper = trimmed.contains("DOMContentLoaded", ignoreCase = true) ||
                        trimmed.contains("window.onload", ignoreCase = true) ||
                        trimmed.contains("addEventListener('load'", ignoreCase = true) ||
                        trimmed.contains("addEventListener(\"load\"", ignoreCase = true) ||
                        trimmed.contains("\$(document).ready", ignoreCase = true) ||
                        trimmed.contains("\$(function()", ignoreCase = true)

        return if (hasWrapper) {
            trimmed
        } else {
            """
(function() {
    'use strict';

    function initApp() {
        try {
$trimmed
        } catch (e) {
            console.error('[WebToApp] JS execution error:', e);
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initApp);
    } else {
        initApp();
    }
})();
            """.trimIndent()
        }
    }

    private fun addViewportMeta(html: String): String {
        val viewportMeta = """<meta name="viewport" content="width=device-width, initial-scale=1.0">"""

        return when {
            html.contains("<head>", ignoreCase = true) -> {
                html.replaceFirst(openHeadRegex, "<head>\n$viewportMeta")
            }
            html.contains("<html", ignoreCase = true) -> {
                val match = openHtmlTagRegex.find(html)
                if (match != null) {
                    html.substring(0, match.range.last + 1) +
                        "\n<head>\n$viewportMeta\n</head>" +
                        html.substring(match.range.last + 1)
                } else {
                    "$viewportMeta\n$html"
                }
            }
            else -> "$viewportMeta\n$html"
        }
    }

    private fun analyzeHtmlReferences(
        html: String,
        resolve: (String) -> File?
    ): List<ResourceReference> {
        val references = mutableListOf<ResourceReference>()

        cssLinkRegex.findAll(html).forEach { match ->
            val path = match.groupValues[1]
            if (shouldAnalyzeLocalReference(path) && stripReferenceSuffix(path).endsWith(".css", ignoreCase = true)) {
                references.add(analyzeReference(path, ReferenceType.CSS_LINK, resolve))
            }
        }

        jsScriptRegex.findAll(html).forEach { match ->
            val path = match.groupValues[1]
            if (shouldAnalyzeLocalReference(path)) {
                references.add(analyzeReference(path, ReferenceType.JS_SCRIPT, resolve))
            }
        }

        imgSrcRegex.findAll(html).forEach { match ->
            val path = match.groupValues[1]
            if (shouldAnalyzeLocalReference(path)) {
                references.add(analyzeReference(path, ReferenceType.IMAGE, resolve))
            }
        }

        return references
    }

    private fun analyzeReference(
        path: String,
        type: ReferenceType,
        resolve: (String) -> File?
    ): ResourceReference {
        val localPath = stripReferenceSuffix(path)
        val absolute = localPath.startsWith("/")
        val resolved = if (absolute) null else resolve(localPath.removePrefix("./"))
        val issue = when {
            absolute -> Strings.absolutePathWarning
            resolved?.isFile != true -> Strings.referencedFileNotExist
            else -> null
        }
        return ResourceReference(
            type = type,
            originalPath = path,
            resolvedPath = resolved?.absolutePath,
            isValid = issue == null,
            issue = issue
        )
    }

    private fun shouldAnalyzeLocalReference(rawPath: String): Boolean {
        val path = rawPath.trim()
        if (path.isBlank() || path.startsWith("#") || path.startsWith("//")) return false
        if (referenceSchemeRegex.containsMatchIn(path)) return false
        if (isDynamicReference(path)) return false
        if (path.any { it == '{' || it == '}' || it == '<' || it == '>' || it == '`' }) return false
        val localPath = stripReferenceSuffix(path)
        if (localPath.isBlank() || localPath.endsWith("/")) return false
        return true
    }

    private fun isDynamicReference(path: String): Boolean {
        return dynamicReferenceMarkers.any { path.contains(it) } ||
            path.any { it == '{' || it == '}' || it == '<' || it == '>' || it == '`' }
    }

    private fun stripReferenceSuffix(path: String): String {
        return path.trim().substringBefore("#").substringBefore("?")
    }

    private fun detectEncoding(file: File): String? {
        val cacheKey = file.absolutePath + "_" + file.lastModified()

        encodingCache.get(cacheKey)?.let { return it }

        return try {

            val bytes = ByteArray(minOf(1000, file.length().toInt().coerceAtLeast(0)))
            val bytesRead = file.inputStream().use { it.read(bytes) }
            val header = if (bytesRead < bytes.size) bytes.copyOf(bytesRead) else bytes

            val encoding = when {

                header.size >= 3 && header[0] == 0xEF.toByte() && header[1] == 0xBB.toByte() && header[2] == 0xBF.toByte() -> "UTF-8"
                header.size >= 2 && header[0] == 0xFE.toByte() && header[1] == 0xFF.toByte() -> "UTF-16BE"
                header.size >= 2 && header[0] == 0xFF.toByte() && header[1] == 0xFE.toByte() -> "UTF-16LE"
                else -> {

                    val content = String(header, Charsets.ISO_8859_1)
                    charsetRegex.find(content)?.groupValues?.get(1)?.uppercase() ?: "UTF-8"
                }
            }

            encodingCache.put(cacheKey, encoding)
            encoding
        } catch (e: Exception) {
            AppLogger.e(TAG, "检测编码失败: ${file.path}", e)
            "UTF-8"
        }
    }

    fun clearEncodingCache() {
        encodingCache.evictAll()
    }

    fun readFileWithEncoding(file: File, encoding: String?): String {
        return try {
            val resolved = encoding ?: detectEncoding(file)
            val charset = when (resolved?.uppercase()) {
                "UTF-8", "UTF8" -> Charsets.UTF_8
                "GBK", "GB2312", "GB18030" -> Charset.forName("GBK")
                "UTF-16", "UTF-16BE" -> Charsets.UTF_16BE
                "UTF-16LE" -> Charsets.UTF_16LE
                "ISO-8859-1", "LATIN1" -> Charsets.ISO_8859_1
                else -> Charsets.UTF_8
            }
            file.readText(charset)
        } catch (e: Exception) {
            AppLogger.e(TAG, "读取文件失败: ${file.path}", e)

            try {
                file.readText(Charsets.UTF_8)
            } catch (e2: Exception) {
                file.readText(Charsets.ISO_8859_1)
            }
        }
    }

    private fun checkJsIssues(content: String, fileName: String, issues: MutableList<ProjectIssue>) {

        if (content.contains("document.write", ignoreCase = true)) {
            issues.add(ProjectIssue(
                severity = IssueSeverity.WARNING,
                type = IssueType.SYNTAX_ERROR,
                message = Strings.documentWriteWarning,
                file = fileName,
                suggestion = Strings.suggestUseDomMethods
            ))
        }

        val unclosedBraces = content.count { it == '{' } - content.count { it == '}' }
        if (unclosedBraces != 0) {
            issues.add(ProjectIssue(
                severity = IssueSeverity.WARNING,
                type = IssueType.SYNTAX_ERROR,
                message = Strings.possiblyUnclosedBraces,
                file = fileName,
                suggestion = Strings.suggestCheckBracesPaired
            ))
        }
    }
}
