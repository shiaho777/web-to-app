package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.i18n.Strings
import java.io.File
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.json.JSONObject

internal data class NativeRecipe(
    val name: String,
    val sources: List<File>,
    val include: List<File>,
    val defines: List<String> = emptyList(),
    val libraries: List<String> = emptyList()
) {
    init {
        require(name.matches(Regex("[A-Za-z_][A-Za-z0-9_-]{0,120}")) && DesktopProject.portableName(name)) { Strings.desktopEntryError }
        require(sources.size in 1..256 && sources.all { it.isFile && it.extension in setOf("c","cc","cpp","cxx","C") } &&
            sources.sumOf { it.length() } <= 128L * 1024 * 1024) { "$name · sources" }
        require(include.size <= 64 && include.all { it.isDirectory }) { "$name · include" }
        require(defines.size <= 128 && defines.all { it.matches(Regex("""[A-Za-z_]\w*(?:=[A-Za-z0-9_."+-]{1,100})?""")) }) { "$name · defines" }
        require(libraries.size <= 64 && libraries.all { it.matches(Regex("[A-Za-z0-9_+.-]{1,80}")) }) { "$name · libraries" }
    }

    companion object {
        private fun path(root: File, name: String): File {
            val file = File(root,name).canonicalFile
            require(file == root.canonicalFile || file.path.startsWith(root.canonicalPath + "/")) { Strings.desktopEntryError }
            return file
        }

        fun fromJson(root: File, data: JSONObject): NativeRecipe {
            return NativeRecipe(data.getString("name"),data.strings("sources").map { path(root,it) },
                listOf(root) + data.strings("include").map { path(root,it) },data.strings("defines"),data.strings("libraries"))
        }

        fun read(root: File, name: String, kind: String): NativeRecipe {
            val recipe = File(root,"native.json")
            if (recipe.isFile) {
                require(recipe.length() <= 262144)
                return fromJson(root,JSONObject(recipe.readText()))
            }
            val files = root.listFiles().orEmpty().filter { it.extension in setOf("c","cc","cpp","cxx") }
            require(files.size == 1) { "$kind · $name · native.json" }
            return NativeRecipe(name,files,listOf(root))
        }

        suspend fun node(name: String, version: String, root: File, packages: File, target: DesktopTarget): NativeRecipe {
            val label = "$name@$version · binding.gyp"
            fun headers(id: String): File {
                var dir = root
                while (dir.path.startsWith(packages.path)) {
                    val dependency = File(dir,"node_modules/$id")
                    if (dependency.isDirectory) return path(packages,dependency.relativeTo(packages).path)
                    dir = dir.parentFile ?: break
                }
                return path(packages,id)
            }
            val src = File(root,"src")
            if (name == "sqlite3" || name == "better-sqlite3") {
                val deps = File(root,"deps")
                val sqlite = File(deps,"sqlite3").takeIf { File(it,"sqlite3.c").isFile }
                    ?: unpackSqlite(deps)
                val common = listOf("SQLITE_THREADSAFE=1","SQLITE_ENABLE_FTS3","SQLITE_ENABLE_FTS4","SQLITE_ENABLE_FTS5",
                    "SQLITE_ENABLE_RTREE","SQLITE_ENABLE_COLUMN_METADATA")
                val sqliteC = File(sqlite,"sqlite3.c")
                if (name == "better-sqlite3") return NativeRecipe("better_sqlite3",
                    listOf(sqliteC,File(src,"better_sqlite3.cpp")),listOf(root,sqlite,src),common + "SQLITE_ENABLE_DESERIALIZE")
                return NativeRecipe("node_sqlite3",listOf(sqliteC) + listOf("backup","database","node_sqlite3","statement")
                    .map { File(src,"$it.cc") },listOf(root,sqlite,src,headers("node-addon-api")),common + "NAPI_CPP_EXCEPTIONS")
            }
            val gyp = File(root,"binding.gyp")
            require(gyp.isFile && gyp.length() <= 524288) { label }
            val raw = gyp.readText().lineSequence().filterNot { it.trimStart().startsWith('#') }.joinToString("\n")
            val data = JSONObject(raw.replace(Regex(""",\s*(?=[}\]])"""),""))
            val targets = data.getJSONArray("targets")
            val spec = (0 until targets.length()).map { targets.getJSONObject(it) }
                .singleOrNull { it.optString("type","loadable_module") == "loadable_module" } ?: error(label)
            val os = when (target) {
                DesktopTarget.WINDOWS_X64 -> "win"
                DesktopTarget.LINUX_X64 -> "linux"
                DesktopTarget.MACOS_ARM64 -> "mac"
            }
            val arch = if (target == DesktopTarget.MACOS_ARM64) "arm64" else "x64"
            val parts = mutableListOf<JSONObject>()
            fun collect(item: JSONObject, depth: Int) {
                require(depth < 12 && parts.size < 64 && !item.has("actions") && !item.has("rules")) { label }
                parts.add(item)
                val conditions = item.optJSONArray("conditions") ?: return
                for (i in 0 until conditions.length()) {
                    val condition = conditions.getJSONArray(i)
                    val match = Regex("""\s*(OS|target_arch)\s*(==|!=)\s*['"]([\w]+)['"]\s*""")
                        .matchEntire(condition.getString(0)) ?: error(label + " · conditions")
                    val actual = if (match.groupValues[1] == "OS") os else arch
                    val selected = (actual == match.groupValues[3]) == (match.groupValues[2] == "==")
                    condition.optJSONObject(if (selected) 1 else 2)?.let { collect(it,depth+1) }
                }
            }
            data.optJSONObject("target_defaults")?.let { collect(it,0) }
            collect(spec,0)
            fun values(key: String) = parts.flatMap { it.strings(key) }.distinct() - parts.flatMap { it.strings("$key!") }.toSet()
            val includes = values("include_dirs").map {
                when {
                    it.contains("node-addon-api") -> headers("node-addon-api")
                    it.contains("require('nan')") || it.contains("require(\"nan\")") -> headers("nan")
                    else -> path(root,it.removePrefix("<(module_root_dir)/"))
                }
            }
            return NativeRecipe(spec.getString("target_name"),values("sources").filterNot { it.endsWith(".h") || it.endsWith(".hpp") }
                .map { path(root,it.removePrefix("<(module_root_dir)/")) },listOf(root) + includes,
                values("defines"),values("libraries").map { it.removePrefix("-l").removeSuffix(".lib") })
        }

        private suspend fun unpackSqlite(deps: File): File {
            val archive = requireNotNull(deps.listFiles()?.singleOrNull { it.name.startsWith("sqlite-") && it.name.endsWith(".tar.gz") }) {
                "sqlite3.c"
            }
            val output = File(deps,"sqlite-source")
            require(output.mkdir())
            val files = mutableSetOf("sqlite3.c","sqlite3.h","sqlite3ext.h")
            val buffer = ByteArray(65536)
            TarArchiveInputStream(GZIPInputStream(archive.inputStream().buffered())).use { tar ->
                var bytes = 0L
                while (files.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    val entry = tar.nextTarEntry ?: break
                    bytes += entry.size
                    require(bytes <= 128L * 1024 * 1024) { Strings.desktopCorrupt }
                    val name = entry.name.substringAfterLast('/')
                    if (!entry.isFile || !files.remove(name)) continue
                    File(output,name).outputStream().use { stream ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = tar.read(buffer)
                            if (n < 0) break
                            stream.write(buffer,0,n)
                        }
                    }
                }
            }
            require(files.isEmpty()) { Strings.desktopCorrupt }
            return output
        }
    }
}
