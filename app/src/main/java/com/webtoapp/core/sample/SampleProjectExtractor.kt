package com.webtoapp.core.sample

import android.content.Context
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

data class TypedSampleProject(
    val id: String,
    val name: String,
    val description: String,
    val frameworkName: String,
    val icon: String,
    val tags: List<String>,
    val brandColor: Long
)

object SampleProjectExtractor {

    private const val TAG = "SampleProjectExtractor"
    private const val SAMPLES_DIR = "sample_projects"

    private const val SAMPLE_CONTENT_VERSION = 7

    private val extractionLocks = ConcurrentHashMap<String, Mutex>()
    private val hiddenAssetsLock = Any()
    private val hiddenAssetsCache = mutableMapOf<String, Set<String>>()

    fun getLanguageSuffix(): String {
        return when (Strings.currentLanguage.value) {
            AppLanguage.CHINESE -> ""
            AppLanguage.ENGLISH -> "-en"
            AppLanguage.ARABIC -> "-ar"
            AppLanguage.PORTUGUESE -> "-en"
            AppLanguage.SPANISH -> "-en"
            AppLanguage.FRENCH -> "-en"
            AppLanguage.GERMAN -> "-en"
            AppLanguage.RUSSIAN -> "-en"
            AppLanguage.JAPANESE -> "-en"
            AppLanguage.KOREAN -> "-en"
        }
    }

    suspend fun extractSampleProject(
        context: Context,
        projectId: String,
        forceRefresh: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val page = SamplePage(projectId)
            extractionLocks.getOrPut(projectId) { Mutex() }.withLock {
                Result.success(extract(context, projectId, page, forceRefresh).absolutePath)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "解压示例项目失败: $projectId", e)
            Result.failure(e)
        }
    }

    private suspend fun extract(context: Context, projectId: String, page: SamplePage, forceRefresh: Boolean): File {
        val outputDir = File(context.filesDir, "$SAMPLES_DIR/v$SAMPLE_CONTENT_VERSION/$projectId")

        val versionFile = File(outputDir, ".version")
        val cached = versionFile.isFile && versionFile.readText() == SAMPLE_CONTENT_VERSION.toString()
        if (!forceRefresh && cached && page.isComplete(outputDir)) {
            return outputDir
        }
        if (forceRefresh) check(outputDir.deleteRecursively())
        outputDir.mkdirs()
        versionFile.delete()

        val assetPath = "$SAMPLES_DIR/${page.id}"
        if (!page.pageOnly) copyAssetFolder(context, assetPath, outputDir)
        page.write(outputDir) { path ->
            context.assets.open("$SAMPLES_DIR/ui/$path").bufferedReader().use { it.readText() }
        }
        check(page.isComplete(outputDir)) { "Incomplete sample $projectId" }
        ensureSharedSampleAssets(context, projectId, outputDir)

        versionFile.writeText(SAMPLE_CONTENT_VERSION.toString())

        AppLogger.i(TAG, "示例项目已解压: ${outputDir.absolutePath}")
        return outputDir
    }

    private fun copyAssetFolder(context: Context, assetPath: String, targetDir: File) {
        val assetManager = context.assets

        val files = checkNotNull(assetManager.list(assetPath))

        if (files.isEmpty()) {
            assetManager.open(assetPath).use { input ->
                checkNotNull(targetDir.parentFile).mkdirs()
                targetDir.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            targetDir.mkdirs()
            for (file in files) {
                copyAssetFolder(context, "$assetPath/$file", File(targetDir, file))
            }

            supplementHiddenAssetsFromApk(context, assetPath, targetDir, visibleNames = files.toSet())
        }
    }

    private fun supplementHiddenAssetsFromApk(
        context: Context,
        assetPath: String,
        targetDir: File,
        visibleNames: Set<String>,
    ) {
        val hiddenChildren = synchronized(hiddenAssetsLock) {
            hiddenAssetsCache[assetPath]?.let { cached ->
                cached - visibleNames
            } ?: run {
                val sourceApk = context.applicationInfo?.sourceDir?.takeIf { it.isNotBlank() }
                val apkFile = sourceApk?.let { File(it) }
                if (apkFile == null || !apkFile.exists() || !apkFile.isFile) {
                    hiddenAssetsCache[assetPath] = emptySet()
                    emptySet()
                } else {
                    val prefix = "assets/${assetPath.trimStart('/')}/"
                    val collected = mutableSetOf<String>()
                    try {
                        ZipFile(apkFile).use { zip ->
                            val entries = zip.entries()
                            while (entries.hasMoreElements()) {
                                val name = entries.nextElement().name
                                if (!name.startsWith(prefix)) continue
                                val rel = name.removePrefix(prefix)
                                if (rel.isEmpty()) continue
                                val firstSeg = rel.substringBefore('/')
                                if (firstSeg.startsWith(".")) {
                                    collected.add(firstSeg)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "扫描 APK 隐藏 assets 失败: $assetPath", e)
                    }
                    hiddenAssetsCache[assetPath] = collected
                    collected - visibleNames
                }
            }
        }

        if (hiddenChildren.isEmpty()) return
        AppLogger.i(TAG, "APK 隐藏 assets 兜底复制 ${hiddenChildren.size} 项: $hiddenChildren under $assetPath")
        for (childName in hiddenChildren) {
            val childAssetPath = "$assetPath/$childName"
            val childTarget = File(targetDir, childName)

            val ok = copyAssetFolderFromApk(context, childAssetPath, childTarget)
            if (!ok) {
                AppLogger.w(TAG, "APK 兜底复制失败: $childAssetPath")
            }
        }
    }

    private suspend fun ensureSharedSampleAssets(
        context: Context,
        projectId: String,
        outputDir: File
    ) {
        val shared = when {
            projectId.startsWith("python-fastapi") -> "python-fastapi-shared" to ".pypackages"
            projectId.startsWith("python-django") -> "python-django-shared" to ".pypackages"
            projectId.startsWith("python-flask") -> "python-flask-shared" to ".pypackages"
            projectId.startsWith("go-gin") -> "go-gin-shared" to "vendor"
            projectId.startsWith("go-echo") -> "go-echo-shared" to "vendor"
            projectId.startsWith("go-fiber") -> "go-fiber-shared" to "vendor"
            else -> null
        } ?: return
        val (packName, subDir) = shared
        val target = File(outputDir, subDir)

        if (bundledPackExists(context, packName)) {
            copyShared(context, "$SAMPLES_DIR/$packName/$subDir", target)
        } else {
            val packDir = SampleSharedPackManager.ensurePack(context, packName)
            val src = packDir?.let { File(it, subDir) }
            if (src != null && src.isDirectory) {
                AppLogger.i(TAG, "复制已下载共享依赖: ${src.absolutePath} -> ${target.absolutePath}")
                copyDirectory(src, target)
            }
        }
        if (subDir == ".pypackages") {
            com.webtoapp.core.python.PythonDependencyManager.markBundledDependencies(outputDir)
        }
        if (!target.walkTopDown().any { it.isFile }) {
            AppLogger.w(TAG, "共享 sample 依赖不可用: $packName（运行时回退到在线依赖安装）")
        }
    }

    private fun bundledPackExists(context: Context, packName: String): Boolean {
        val sourceApk = context.applicationInfo?.sourceDir?.takeIf { it.isNotBlank() }
            ?.let { File(it) } ?: return false
        if (!sourceApk.isFile) return false
        val prefix = "assets/$SAMPLES_DIR/$packName/"
        return try {
            ZipFile(sourceApk).use { zip ->
                zip.entries().asSequence().any { it.name.startsWith(prefix) }
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "检测内置共享依赖失败: $packName", e)
            false
        }
    }

    private fun copyDirectory(src: File, dst: File) {
        src.walkTopDown().filter { it.isFile }.forEach { file ->
            val out = File(dst, file.relativeTo(src).path)
            out.parentFile?.mkdirs()
            file.inputStream().use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun copyShared(context: Context, assetPath: String, target: File) {
        AppLogger.i(TAG, "复制共享 sample 依赖: $assetPath -> ${target.absolutePath}")
        copyAssetFolder(context, assetPath, target)
        if (!target.walkTopDown().any { it.isFile }) {
            AppLogger.w(TAG, "共享 sample 依赖为空: $assetPath（如果是 Go vendor 还没预生成可忽略）")
        }
    }

    private fun copyAssetFolderFromApk(
        context: Context,
        assetPath: String,
        targetDir: File
    ): Boolean {
        val sourceApk = context.applicationInfo?.sourceDir?.takeIf { it.isNotBlank() } ?: return false
        val apkFile = File(sourceApk)
        if (!apkFile.exists() || !apkFile.isFile) return false

        val prefix = "assets/${assetPath.trimStart('/')}/"
        var copiedAny = false
        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || !entry.name.startsWith(prefix)) continue
                val relativePath = entry.name.removePrefix(prefix)
                if (relativePath.isBlank()) continue
                val targetFile = File(targetDir, relativePath)
                targetFile.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    targetFile.outputStream().use { output -> input.copyTo(output) }
                }
                copiedAny = true
            }
        }
        return copiedAny
    }

    fun clearExtractedProjects(context: Context) {
        val samplesDir = File(context.filesDir, "sample_projects")
        if (samplesDir.exists()) {
            samplesDir.deleteRecursively()
        }
        SampleSharedPackManager.clearPacks(context)
    }
}
