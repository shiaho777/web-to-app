package com.webtoapp.core.apkbuilder

import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.GalleryItem
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.util.NetworkTrustStorage
import java.io.File

data class BuildInputPreflightRequest(
    val appType: String,
    val htmlEntryFile: String = "index.html",
    val mediaContentPath: String? = null,
    val htmlFiles: List<HtmlFile> = emptyList(),
    val galleryItems: List<GalleryItem> = emptyList(),
    val multiWebSites: List<MultiWebSite> = emptyList(),
    val wordPressProjectDir: File? = null,
    val nodejsProjectDir: File? = null,
    val phpAppProjectDir: File? = null,
    val pythonAppProjectDir: File? = null,
    val goAppProjectDir: File? = null,
    val frontendProjectDir: File? = null,
    val multiWebProjectDir: File? = null,
    val networkTrustConfig: NetworkTrustConfig = NetworkTrustConfig(),

    val phpBinaryPath: String? = null,
    val nodeBinaryPath: String? = null,
    val pythonBinaryPath: String? = null,
    val muslLinkerPath: String? = null,
    val builderMuslLinkerPath: String? = null,
    val galleryUsesDeviceFolder: Boolean = false,
    val multiWebSiteSourceDirs: Map<String, File> = emptyMap()
)

data class BuildInputPreflightResult(
    val issues: List<BuildInputIssue>
) {
    val passed: Boolean get() = issues.isEmpty()
}

data class BuildInputIssue(
    val key: String,
    val message: String,
    val path: String? = null
) {
    fun summary(): String {
        return if (path.isNullOrBlank()) "$key: $message" else "$key: $message [$path]"
    }
}

object BuildInputPreflight {

    fun check(request: BuildInputPreflightRequest): BuildInputPreflightResult {
        val issues = mutableListOf<BuildInputIssue>()

        when (request.appType) {
            "IMAGE", "VIDEO" -> {
                issues.requireReadableFile(
                    key = "mediaContentPath",
                    label = "${request.appType.lowercase()} content",
                    path = request.mediaContentPath,
                    requireNonEmpty = true
                )
            }
            "HTML" -> {
                issues.requireHtmlFiles(request.htmlEntryFile, request.htmlFiles)
            }
            "GALLERY" -> {
                if (!request.galleryUsesDeviceFolder) issues.requireGalleryItems(request.galleryItems)
            }
            "FRONTEND" -> {
                if (request.frontendProjectDir?.let { it.exists() && it.isDirectory && it.canRead() } != true) {
                    issues.requireHtmlFiles(
                        entryFile = request.htmlEntryFile,
                        htmlFiles = request.htmlFiles,
                        label = "Frontend app"
                    )
                }
            }
            "WORDPRESS" -> {
                issues.requireReadableDirectory(
                    key = "wordPressProjectDir",
                    label = "WordPress project directory",
                    dir = request.wordPressProjectDir
                )
                issues.requireNativeBinary(
                    key = "phpBinary",
                    label = "PHP runtime (libphp.so)",
                    path = request.phpBinaryPath,
                    minSize = 1024L * 1024L,
                    hint = "PHP runtime not downloaded — go to Settings → Runtime Engines → PHP 8.4 and tap Download. This is required even for built-in sample projects; the sample only provides app code, the PHP interpreter is a separate component."
                )
            }
            "NODEJS_APP" -> {
                issues.requireReadableDirectory(
                    key = "nodejsProjectDir",
                    label = "Node.js project directory",
                    dir = request.nodejsProjectDir
                )
                issues.requireNativeBinary(
                    key = "nodeBinary",
                    label = "Node.js runtime (libnode.so)",
                    path = request.nodeBinaryPath,
                    minSize = 1024L * 1024L,
                    hint = "Node.js runtime not downloaded — go to Settings → Runtime Engines and tap Download for Node.js. This is required even for built-in sample projects; the sample only provides app code, the Node.js interpreter is a separate component."
                )
            }
            "PHP_APP" -> {
                issues.requireReadableDirectory(
                    key = "phpAppProjectDir",
                    label = "PHP app project directory",
                    dir = request.phpAppProjectDir
                )
                issues.requireNativeBinary(
                    key = "phpBinary",
                    label = "PHP runtime (libphp.so)",
                    path = request.phpBinaryPath,
                    minSize = 1024L * 1024L,
                    hint = "PHP runtime not downloaded — go to Settings → Runtime Engines → PHP 8.4 and tap Download. This is required even for built-in sample projects; the sample only provides app code, the PHP interpreter is a separate component."
                )
            }
            "PYTHON_APP" -> {
                issues.requireReadableDirectory(
                    key = "pythonAppProjectDir",
                    label = "Python app project directory",
                    dir = request.pythonAppProjectDir
                )
                issues.requireNativeBinary(
                    key = "pythonBinary",
                    label = "Python runtime (libpython3.so)",
                    path = request.pythonBinaryPath,
                    minSize = 1024L * 1024L,
                    hint = "Python runtime not downloaded — go to Settings → Runtime Engines and tap Download for Python. This is required even for built-in sample projects; the sample only provides app code, the Python interpreter is a separate component."
                )
                issues.requireNativeBinary(
                    key = "muslLinker",
                    label = "musl linker (libmusl-linker.so)",
                    path = request.muslLinkerPath,
                    minSize = 1024L,
                    hint = "Python musl linker missing — re-download Python in Settings → Runtime Engines (the musl linker is packaged with the Python runtime). Required even for built-in sample projects."
                )
                if (request.pythonAppProjectDir.requiresPythonDependencyPrebundle()) {
                    issues.requireNativeBinary(
                        key = "pythonPrebundleMuslLinker",
                        label = "build-time musl linker (executable)",
                        path = request.builderMuslLinkerPath,
                        minSize = 1024L,
                        hint = com.webtoapp.core.i18n.Strings.pyDepsBuilderMissingMusl
                    )
                }
            }
            "GO_APP" -> {
                issues.requireReadableDirectory(
                    key = "goAppProjectDir",
                    label = "Go app project directory",
                    dir = request.goAppProjectDir
                )
                request.goAppProjectDir?.let { dir ->
                    val binaryName = detectGoBinaryName(dir)
                    val binaryPath = binaryName?.let {
                        com.webtoapp.core.golang.GoDependencyManager.findBinaryPath(dir, it)
                    } ?: com.webtoapp.core.golang.GoDependencyManager.detectAnyCompatibleBinary(dir)?.absolutePath

                    issues.requireNativeBinary(
                        key = "goBinary",
                        label = "Go executable binary",
                        path = binaryPath,
                        minSize = 1024L,
                        hint = "GO_APP export now requires a prebuilt binary. Build the target-ABI binary first, then export."
                    )
                }
            }
            "MULTI_WEB" -> {
                issues.requireMultiWebSites(
                    items = request.multiWebSites,
                    projectDir = request.multiWebProjectDir,
                    siteSourceDirs = request.multiWebSiteSourceDirs
                )
            }
        }

        val trust = request.networkTrustConfig
        if (trust.trafficMode == CleartextMode.CUSTOM && CleartextPolicy.parseHosts(trust.trafficHosts) == null) {
            issues.add(BuildInputIssue("network.cleartextHosts", Strings.cleartextInvalid))
        }
        issues.requireCustomCaCertificates(trust)

        return BuildInputPreflightResult(issues)
    }

    private fun MutableList<BuildInputIssue>.requireCustomCaCertificates(config: NetworkTrustConfig) {
        config.customCaCertificates.forEachIndexed { index, cert ->
            val file = File(cert.filePath)
            when {
                cert.filePath.isBlank() -> add(BuildInputIssue("customCa[$index]", "Custom CA path is blank"))
                !file.exists() -> add(BuildInputIssue("customCa[$index]", "Custom CA file does not exist", file.absolutePath))
                !file.isFile -> add(BuildInputIssue("customCa[$index]", "Custom CA path is not a file", file.absolutePath))
                !file.canRead() -> add(BuildInputIssue("customCa[$index]", "Custom CA file cannot be read", file.absolutePath))
                !NetworkTrustStorage.validateCertificateFile(file.absolutePath) -> {
                    add(BuildInputIssue("customCa[$index]", "Custom CA file is not a valid X.509 certificate", file.absolutePath))
                }
            }
        }
    }

    private fun MutableList<BuildInputIssue>.requireHtmlFiles(
        entryFile: String,
        htmlFiles: List<HtmlFile>,
        label: String = "HTML app"
    ) {
        if (htmlFiles.isEmpty()) {
            add(BuildInputIssue("htmlFiles", "$label has no files to embed"))
            return
        }

        val normalizedEntry = normalizeAssetPath(entryFile)
        if (normalizedEntry.isBlank()) {
            add(BuildInputIssue("htmlEntryFile", "HTML entry file is blank"))
        } else {
            val entryFound = htmlFiles.any { normalizeAssetPath(it.name).equals(normalizedEntry, ignoreCase = true) }
            if (!entryFound) {
                add(BuildInputIssue("htmlEntryFile", "HTML entry file is not included in htmlFiles", entryFile))
            }
        }

        htmlFiles.forEachIndexed { index, file ->
            val name = file.name
            if (name.startsWith(".changes/") || name.contains("/.changes/") ||
                name.endsWith(".__deleted__")) return@forEachIndexed
            requireReadableFile(
                key = "htmlFiles[$index]",
                label = "HTML project file '${name.ifBlank { "(unnamed)" }}'",
                path = file.path,
                requireNonEmpty = true
            )
        }
    }

    private fun MutableList<BuildInputIssue>.requireGalleryItems(items: List<GalleryItem>) {
        if (items.isEmpty()) {
            add(BuildInputIssue("galleryItems", "Gallery app has no media items to embed"))
            return
        }

        items.forEachIndexed { index, item ->
            requireReadableFile(
                key = "galleryItems[$index]",
                label = "Gallery item '${item.name.ifBlank { item.id }}'",
                path = item.path,
                requireNonEmpty = true
            )
        }
    }

    private fun MultiWebSite.hasLocalMaterial(): Boolean {
        return localFilePath.isNotBlank() || inlineHtml.isNotBlank()
    }

    private fun MultiWebSite.isUrlOnlySite(): Boolean {
        if (!hasLocalMaterial() && url.isNotBlank()) {
            return true
        }
        return when (type.uppercase()) {
            "URL", "" -> true
            "EXISTING" -> !hasLocalMaterial()
            "LOCAL", "INLINE_HTML" -> !hasLocalMaterial() && url.isNotBlank()
            else -> !hasLocalMaterial() && url.isNotBlank()
        }
    }

    private fun MultiWebSite.requiresLocalFile(): Boolean {
        if (isUrlOnlySite()) return false
        if (type.uppercase() == "INLINE_HTML" && inlineHtml.isNotBlank() && localFilePath.isBlank()) {
            return false
        }
        if (localFilePath.isNotBlank()) return true
        return when (type.uppercase()) {
            "LOCAL", "INLINE_HTML" -> true
            "EXISTING" -> false
            else -> false
        }
    }

    private fun MutableList<BuildInputIssue>.requireMultiWebSites(
        items: List<MultiWebSite>,
        projectDir: File?,
        siteSourceDirs: Map<String, File>
    ) {
        val enabledSites = items.filter { it.enabled }
        if (enabledSites.isEmpty()) {
            add(BuildInputIssue("multiWebSites", "Multi-web app has no enabled sites"))
            return
        }

        var missingCollection = false
        enabledSites.forEachIndexed { index, site ->
            val key = "multiWebSites[$index]"
            when {
                site.isUrlOnlySite() -> {
                    if (site.url.isBlank()) {
                        add(BuildInputIssue(key, "Multi-web URL site is missing its URL"))
                    }
                }
                site.type.uppercase() == "INLINE_HTML" &&
                    site.inlineHtml.isBlank() &&
                    site.localFilePath.isBlank() -> {
                    add(BuildInputIssue(key, "Multi-web inline site is missing HTML content"))
                }
                site.requiresLocalFile() && site.localFilePath.isBlank() -> {
                    add(BuildInputIssue(key, "Multi-web local site is missing its file path"))
                }
                site.localFilePath.isNotBlank() && site.id !in siteSourceDirs && projectDir == null -> {
                    missingCollection = true
                }
            }
        }

        if (missingCollection) {
            add(BuildInputIssue("multiWebProjectDir", "Multi-web local site directory was not resolved"))
        }

        enabledSites.forEachIndexed { index, site ->
            if (site.isUrlOnlySite() || site.localFilePath.isBlank()) return@forEachIndexed
            val source = siteSourceDirs[site.id]
            val expectedFile = when {
                source != null -> File(source, site.entryInSource())
                projectDir != null -> File(projectDir, site.localFilePath.trimStart('/'))
                else -> return@forEachIndexed
            }
            val key = "multiWebSites[$index]"
            when {
                !expectedFile.exists() -> add(
                    BuildInputIssue(
                        key,
                        "Multi-web local site file does not exist",
                        expectedFile.absolutePath
                    )
                )
                !expectedFile.isFile -> add(
                    BuildInputIssue(
                        key,
                        "Multi-web local site path is not a file",
                        expectedFile.absolutePath
                    )
                )
                !expectedFile.canRead() -> add(
                    BuildInputIssue(
                        key,
                        "Multi-web local site file cannot be read",
                        expectedFile.absolutePath
                    )
                )
                expectedFile.length() == 0L -> add(
                    BuildInputIssue(
                        key,
                        "Multi-web local site file is empty",
                        expectedFile.absolutePath
                    )
                )
            }
        }
    }

    private fun MutableList<BuildInputIssue>.requireReadableFile(
        key: String,
        label: String,
        path: String?,
        requireNonEmpty: Boolean
    ) {
        val trimmedPath = path?.trim().orEmpty()
        if (trimmedPath.isBlank()) {
            add(BuildInputIssue(key, "$label path is blank"))
            return
        }

        val file = File(trimmedPath)
        when {
            !file.exists() -> add(BuildInputIssue(key, "$label does not exist", file.absolutePath))
            !file.isFile -> add(BuildInputIssue(key, "$label is not a file", file.absolutePath))
            !file.canRead() -> add(BuildInputIssue(key, "$label cannot be read", file.absolutePath))
            requireNonEmpty && file.length() == 0L -> add(BuildInputIssue(key, "$label is empty", file.absolutePath))
        }
    }

    private fun MutableList<BuildInputIssue>.requireNativeBinary(
        key: String,
        label: String,
        path: String?,
        minSize: Long,
        hint: String
    ) {
        val trimmed = path?.trim().orEmpty()
        if (trimmed.isBlank()) {
            add(BuildInputIssue(key, "$label not available — $hint"))
            return
        }
        val file = File(trimmed)
        when {
            !file.exists() -> add(BuildInputIssue(key, "$label not installed — $hint", file.absolutePath))
            !file.isFile -> add(BuildInputIssue(key, "$label path is not a file — $hint", file.absolutePath))
            !file.canRead() -> add(BuildInputIssue(key, "$label cannot be read — $hint", file.absolutePath))
            file.length() < minSize -> add(
                BuildInputIssue(
                    key,
                    "$label is smaller than expected (${file.length()} bytes); likely corrupted — $hint",
                    file.absolutePath
                )
            )
        }
    }

    private fun MutableList<BuildInputIssue>.requireReadableDirectory(
        key: String,
        label: String,
        dir: File?
    ) {
        when {
            dir == null -> add(BuildInputIssue(key, "$label was not resolved"))
            !dir.exists() -> add(BuildInputIssue(key, "$label does not exist", dir.absolutePath))
            !dir.isDirectory -> add(BuildInputIssue(key, "$label is not a directory", dir.absolutePath))
            !dir.canRead() -> add(BuildInputIssue(key, "$label cannot be read", dir.absolutePath))
        }
    }

    private fun File?.requiresPythonDependencyPrebundle(): Boolean {
        if (this == null || !exists() || !isDirectory) return false
        val requirements = File(this, "requirements.txt")
        if (!com.webtoapp.core.python.PythonDependencyManager.hasInstallableRequirements(requirements)) return false
        return !com.webtoapp.core.python.PythonDependencyManager.hasCurrentDependencies(this)
    }

    private fun detectGoBinaryName(projectDir: File): String? {
        val goMod = File(projectDir, "go.mod")
        if (goMod.exists()) {
            goMod.readLines().firstOrNull { it.startsWith("module ") }
                ?.substringAfter("module ")
                ?.trim()
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return projectDir.name.takeIf { it.isNotBlank() }
    }

    private fun normalizeAssetPath(value: String): String {
        return value.trim().replace('\\', '/').trimStart('/')
    }
}
