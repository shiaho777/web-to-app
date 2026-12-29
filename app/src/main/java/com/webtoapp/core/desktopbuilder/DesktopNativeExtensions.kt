package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.CustomPhpExtension
import com.webtoapp.data.model.WebApp
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal class DesktopNativeExtensions(app: WebApp) {
    private data class Module(val name: String, val filename: String, val order: Int, val zend: Boolean = false)

    private val folder = when (app.appType) {
        AppType.NODEJS_APP -> "nodejs_exts"
        AppType.PYTHON_APP -> "python_exts"
        else -> "php_exts"
    }

    private val modules = when (app.appType) {
        AppType.NODEJS_APP -> app.nodejsConfig?.customNodeExtensions.orEmpty().filter { it.enabled }
            .map { Module(it.name, it.effectiveNodeName(), it.loadOrder) }
        AppType.PYTHON_APP -> app.pythonAppConfig?.customPythonExtensions.orEmpty().filter { it.enabled }
            .map { Module(it.name, it.effectiveSoName(), it.loadOrder) }
        AppType.WORDPRESS, AppType.PHP_APP -> {
            val entries = if (app.appType == AppType.WORDPRESS) app.wordpressConfig?.customPhpExtensions
                else app.phpAppConfig?.customPhpExtensions
            entries.orEmpty().filter { it.enabled }.map {
                Module(it.name, it.effectiveSoName(), it.loadOrder, it.kind == CustomPhpExtension.Kind.ZEND_EXTENSION)
            }
        }
        else -> emptyList()
    }.sortedBy { it.order }

    private val php = app.phpAppConfig?.phpExtensions.orEmpty().takeIf { app.appType == AppType.PHP_APP }.orEmpty()
    val names = modules.map { it.name } + php.filterValues { it }.keys

    suspend fun resolve(pack: DesktopEnginePack, sources: MutableMap<String, java.io.File>,
        resolver: DesktopResolver? = null): JSONObject {
        val target = pack.target
        val windows = target == DesktopTarget.WINDOWS_X64
        val suffix = when (folder) {
            "nodejs_exts" -> ".node"
            "python_exts" -> if (windows) ".pyd" else ".so"
            else -> if (windows) ".dll" else ".so"
        }
        val result = JSONArray()
        val ids = mutableSetOf<String>()
        val files = mutableSetOf<String>()
        val companions = mutableSetOf<String>()
        val valid = Regex("[A-Za-z0-9_][A-Za-z0-9_+.-]*")
        val settings = JSONObject()
        val selectedModules = modules.toMutableList()
        val requested = linkedSetOf<String>()
        val flags = php.mapKeys { (key,_) -> key.lowercase().removePrefix("php_").removeSuffix(".so").removeSuffix(".dll") }
        val buildable = setOf("igbinary","msgpack","redis","apcu","yaml","xdebug")
        if (folder == "php_exts") {
            val available = pack.bindings.map { it.substringAfterLast('/').lowercase()
                .removePrefix("php_").removeSuffix(".dll").removeSuffix(".so") }.toSet()
            fun required(manifest: JSONObject) {
                val dependencies = manifest.optJSONObject("require") ?: return
                for (key in dependencies.keys()) {
                    if (!key.startsWith("ext-")) continue
                    val id = key.substringAfter("ext-").lowercase().replace('-', '_')
                    if (id.matches(Regex("[a-z0-9_]+"))) requested.add(id)
                }
            }
            sources["composer.json"]?.let { required(JSONObject(it.readText())) }
            for (path in listOf("composer.lock", "vendor/composer/installed.json")) {
                val file = sources[path] ?: continue
                require(file.length() <= 32L * 1024 * 1024) { Strings.desktopEntryError }
                val text = file.readText().trimStart()
                val packages = if (text.startsWith("[")) JSONArray(text) else JSONObject(text).optJSONArray("packages") ?: continue
                for (index in 0 until packages.length()) required(packages.getJSONObject(index))
            }
            for (id in buildable + requested + flags.keys) {
                require(id.matches(valid) && DesktopProject.portableName(id)) { Strings.desktopEntryError }
                if (flags[id] == false || id !in requested && flags[id] != true ||
                    modules.any { it.name.equals(id,true) }) continue
                if (id in available) settings.put(id,true)
                else if (resolver?.canCompile(id) == true ||
                    sources.keys.any { it == "$folder/$id$suffix" || it == "$folder/php_$id$suffix" }) {
                    selectedModules.add(Module(id,"$id.so",Int.MAX_VALUE,id == "xdebug"))
                } else if (id in buildable && resolver != null && id in requested) {
                    error(Strings.depsInstallFailed + " · ext-" + id + " · " + target.platform)
                }
            }
        }
        for (module in selectedModules) {
            val name = module.name.trim()
            require(name.matches(valid) && DesktopProject.portableName(name) &&
                ids.add(name.lowercase()) && DesktopProject.portableName(module.filename)) { Strings.desktopEntryError }
            val stem = module.filename.substringBeforeLast('.')
            val candidates = buildList {
                if (windows && folder == "php_exts") add("php_" + stem.removePrefix("php_") + suffix)
                add(stem + suffix)
                add(name + suffix)
            }.distinct()
            fun select(paths: Collection<String>): String? {
                val available = paths.filter { it.endsWith(suffix, true) }
                fun unique(matches: List<String>): String? {
                    require(matches.size <= 1) { Strings.desktopEntryError + " · " + matches.take(3).joinToString(" / ") }
                    return matches.singleOrNull()
                }
                for (candidate in candidates) {
                    unique(available.filter { it.substringAfterLast('/').equals(candidate, true) })?.let { return it }
                }
                return unique(available.filter { path ->
                    when (folder) {
                        "python_exts" -> path.substringAfterLast('/').substringBefore('.') == name
                        "nodejs_exts" -> path.startsWith("node_modules/$name/")
                        else -> false
                    }
                })
            }
            val packages = when (folder) {
                "nodejs_exts" -> listOf("node_modules/")
                "python_exts" -> listOf(".pypackages/", "vendor/")
                else -> emptyList()
            }
            val file = select(sources.keys.filter { it.substringBeforeLast('/') == folder })
                ?: select(sources.keys.filter { path -> packages.any { path.startsWith(it) } })
                ?: select(pack.bindings)?.let { "@engine/$it" }
                ?: resolver?.module(name)?.let { built ->
                    val local = File(built,"release")
                    val binaries = local.listFiles().orEmpty()
                    val match = candidates.firstNotNullOfOrNull { expected -> binaries.singleOrNull { it.name.equals(expected,true) } }
                        ?: binaries.singleOrNull { it.extension.equals(suffix.drop(1),true) }
                        ?: error(Strings.desktopCorrupt)
                    val inspector = DesktopDependencies(target,pack.kind)
                    for (item in binaries) {
                        require(item.isFile && DesktopProject.portableName(item.name) && inspector.compatible(item)) {
                            Strings.desktopCorrupt
                        }
                        val sibling = item == match || target != DesktopTarget.WINDOWS_X64
                        val path = if (sibling) folder + "/" + item.name else ".wta/lib/" + item.name
                        if (item != match && sibling) companions.add(path)
                        val prior = sources[path]
                        if (prior == null) sources[path] = item
                        else require(com.webtoapp.core.apkbuilder.BuildFileDigests().hash(prior) ==
                            com.webtoapp.core.apkbuilder.BuildFileDigests().hash(item)) { Strings.fileLibraryInvalidName }
                    }
                    folder + "/" + match.name
                }
            val selected = requireNotNull(file) {
                Strings.readFileFailed + " · .webtoapp/desktop/" + target.name + "/" + folder + "/" + candidates.first()
            }
            require(files.add(selected)) { Strings.desktopEntryError }
            result.put(JSONObject().put("name", name).put("path", selected).put("zend", module.zend))
        }
        sources.keys.removeAll { it.startsWith(folder + "/") && it !in files && it !in companions }
        for ((filename, enabled) in php) {
            val name = filename.lowercase().removePrefix("php_").removeSuffix(".so").removeSuffix(".dll")
            require(name.matches(valid)) { Strings.desktopEntryError }
            if (name !in ids) settings.put(name, enabled)
        }
        return JSONObject().put("modules", result).put("php", settings)
    }
}
