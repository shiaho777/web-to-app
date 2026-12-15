package com.webtoapp.ui.screens

import android.content.Context
import com.webtoapp.core.golang.GoDependencyManager
import com.webtoapp.core.golang.GoToolchainManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.LocalBuildEnvironment
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager.Component
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val runtimeFiles = Mutex()

internal enum class RuntimeKind(val component: Component? = null) {
    PHP(Component.PHP),
    WORDPRESS(Component.CORE),
    SQLITE(Component.SQLITE),
    NODE,
    PYTHON,
    GO;

    val title: String get() = when (this) {
        PHP -> Strings.depPhpRuntime
        WORDPRESS -> Strings.depWpCore
        SQLITE -> Strings.depSqlitePlugin
        NODE -> Strings.depNodeRuntime
        PYTHON -> Strings.depPythonRuntime
        GO -> Strings.runtimeGoTools
    }

    private suspend fun download(context: Context): Boolean = when (this) {
        PHP, WORDPRESS, SQLITE -> WordPressDependencyManager.downloadComponent(context, requireNotNull(component))
        NODE -> NodeDependencyManager.downloadNodeRuntime(context)
        PYTHON -> PythonDependencyManager.downloadPythonRuntime(context)
        GO -> GoToolchainManager.installGoToolchain(context)
    }

    private fun directory(context: Context): File = when (this) {
        PHP, WORDPRESS, SQLITE -> File(WordPressDependencyManager.getDepsDir(context), requireNotNull(component).folder)
        NODE -> NodeDependencyManager.getDepsDir(context)
        PYTHON -> PythonDependencyManager.getDepsDir(context)
        GO -> GoToolchainManager.getToolchainRoot(context)
    }

    fun files(context: Context): List<File> {
        val dir = directory(context)
        if (this == GO) return listOf(dir, GoDependencyManager.getBinDir(context), File(context.filesDir, "go_deps"))
        if (component == null) return listOf(dir)
        return listOf(dir, File(dir.parentFile, component.archive), File(dir.parentFile, component.archive + ".tmp"))
    }

    private fun recover(current: File) {
        val previous = File(current.parentFile, ".${current.name}.previous")
        if (previous.exists()) {
            LocalBuildEnvironment.deleteBuildDirectory(current)
            if (!previous.renameTo(current)) throw IOException(Strings.runtimeReplaceFailed)
        }
        val retired = File(current.parentFile, ".${current.name}.retired")
        if (retired.exists()) LocalBuildEnvironment.deleteBuildDirectory(retired)
    }

    fun recoverInterruptedInstall(context: Context) = recover(directory(context))

    fun inspect(context: Context, abi: String): RuntimeItem {
        val ready = ready(context)
        return RuntimeItem(
            this, ready, ready || supported(abi),
            files(context).sumOf { LocalBuildEnvironment.buildDirectoryBytes(it) },
            partials(context).sumOf { it.length() }
        )
    }

    suspend fun apply(context: Context, action: RuntimeOperation): Boolean = withContext(Dispatchers.IO) {
        runtimeFiles.withLock {
            when (action) {
                RuntimeOperation.INSTALL -> download(context) && ready(context)
                RuntimeOperation.REINSTALL -> replace(context) { download(context) && ready(context) }
                RuntimeOperation.REMOVE -> {
                    remove(context)
                    true
                }
                RuntimeOperation.DISCARD -> {
                    partials(context).forEach(LocalBuildEnvironment::deleteBuildDirectory)
                    true
                }
            }
        }
    }

    internal suspend fun replace(context: Context, install: suspend () -> Boolean): Boolean {
        val current = directory(context)
        recover(current)
        val previous = File(current.parentFile, ".${current.name}.previous")
        val retired = File(current.parentFile, ".${current.name}.retired")
        if (!current.renameTo(previous)) throw IOException(Strings.runtimeReplaceFailed)
        try {
            val installed = install()
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (installed && !previous.renameTo(retired)) throw IOException(Strings.runtimeReplaceFailed)
            return installed
        } finally {
            recover(current)
        }
    }

    fun remove(context: Context) {
        files(context).forEach(LocalBuildEnvironment::deleteBuildDirectory)
    }
}

internal data class RuntimeItem(
    val kind: RuntimeKind,
    val ready: Boolean,
    val supported: Boolean,
    val bytes: Long,
    val partial: Long
) {
    val installable get() = supported && !ready
}

internal data class RuntimeInventory(
    val items: List<RuntimeItem>,
    val projects: List<Pair<String, Int>>,
    val freeSpace: Long,
    val abi: String
) {
    val ready = items.count { it.ready }
    val totalBytes = items.sumOf { it.bytes }
    val partialBytes = items.sumOf { it.partial }
    val missing = items.filter { it.installable }.map { it.kind }
    val wordpress = missing.filter { it.component != null }
    val removable = items.filter { it.bytes > 0 }.map { it.kind }
}

internal fun RuntimeKind.partials(context: Context): List<File> {
    val paths = files(context)
    return if (component != null) paths.filter { it.name.endsWith(".tmp") && it.isFile }
    else paths.first().listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".tmp") }
}

internal suspend fun readRuntimeInventory(context: Context): RuntimeInventory = runtimeFiles.withLock {
    val abi = NodeDependencyManager.getDeviceAbi()
    val items = RuntimeKind.entries.map {
        it.recoverInterruptedInstall(context)
        it.inspect(context, abi)
    }
    fun count(dir: File) = dir.listFiles().orEmpty().count { it.isDirectory && !it.name.startsWith(".") }
    RuntimeInventory(
        items,
        listOf(
            Strings.appTypePhp to count(File(context.filesDir, "php_projects")),
            Strings.appTypeWordPress to count(WordPressDependencyManager.getWordPressProjectsDir(context)),
            Strings.appTypeNodeJs to count(NodeDependencyManager.getNodeProjectsDir(context)),
            Strings.appTypePython to count(PythonDependencyManager.getProjectsDir(context)),
            Strings.appTypeGo to count(File(context.filesDir, "go_projects")),
            Strings.depDocsProjects to count(File(context.filesDir, "docs_projects"))
        ),
        context.filesDir.usableSpace,
        abi
    )
}
