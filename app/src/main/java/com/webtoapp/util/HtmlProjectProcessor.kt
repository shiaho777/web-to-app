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

    private val charsetRegex = Regex("""charset=["']?([^"'\s>]+)""", RegexOption.IGNORE_CASE)
    private val referenceSchemeRegex = Regex("""^[a-z][a-z0-9+.-]*:""", RegexOption.IGNORE_CASE)
    private val dynamicReferenceMarkers = listOf("${'$'}{", "{{", "}}", "<%", "%>", "||", "&&")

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

    fun processHtmlContent(htmlContent: String): String =
        HtmlPage(htmlContent).apply { prepareMetadata() }.render()

    fun rewriteCharsetDeclaration(html: String): String =
        HtmlPage(html).apply { prepareMetadata(viewport = false) }.render()

    private fun analyzeHtmlReferences(
        html: String,
        resolve: (String) -> File?
    ): List<ResourceReference> = HtmlPage(html).document.select("link[href], script[src], img[src]").mapNotNull { tag ->
        val path = tag.attr(if (tag.normalName() == "link") "href" else "src")
        if (!shouldAnalyzeLocalReference(path)) return@mapNotNull null
        val type = when (tag.normalName()) {
            "script" -> ReferenceType.JS_SCRIPT
            "img" -> ReferenceType.IMAGE
            else -> if (stripReferenceSuffix(path).endsWith(".css", true)) ReferenceType.CSS_LINK else return@mapNotNull null
        }
        analyzeReference(path, type, resolve)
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
