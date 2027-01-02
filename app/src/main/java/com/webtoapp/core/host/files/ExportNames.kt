package com.webtoapp.core.host.files

import com.webtoapp.core.lightentry.EntryIdentity
import java.io.File

internal object ExportNames {
    private val publication = Regex("""(.+_v[A-Za-z0-9._+-]{1,48})_[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}""")
    private val desktop = Regex("""(.+-[0-9]{1,9}\.[0-9]{1,9}\.[0-9]{1,9}-(?:Windows-x64|macOS-ARM64|Linux-x64))-[0-9a-f]{8}(\.zip|\.tar\.gz)""")
    private val versionCharacters = Regex("[^A-Za-z0-9._+-]")

    fun apk(name: String): String {
        if (!name.endsWith(".apk", ignoreCase = true)) return name
        val stem = name.dropLast(4)
        val base = publication.matchEntire(stem)?.groupValues?.get(1) ?: stem
        return "$base.apk"
    }

    fun apkVersion(name: String, version: String?): String? {
        if (version == null || !name.endsWith("_v$version.APK", true)) return version
        val match = publication.matchEntire(name.dropLast(4)) ?: return version
        return match.groupValues[1].substringAfterLast("_v")
    }

    fun launcherFile(name: String, version: String, id: String): String {
        val base = name.replace(Regex("""[^\p{L}\p{N}._ -]"""), "_").trim('.', ' ').take(48).ifBlank { "App" }
        val safeVersion = version.replace(versionCharacters, "_").take(48)
        return "${base}_v${safeVersion}_$id.apk"
    }

    fun launcher(file: File): String {
        val stem = file.nameWithoutExtension
        if (file.extension != "apk" || EntryIdentity.validId(stem.substringAfterLast('_', "")) == null) return file.name
        return stem.substringBeforeLast('_').ifBlank { "App" } + ".apk"
    }

    fun legacyDesktop(name: String): String {
        val match = desktop.matchEntire(name) ?: return name
        val (base, extension) = match.destructured
        if (base.endsWith("-Linux-x64") != (extension == ".tar.gz")) return name
        return base + extension
    }
}

internal class ExportNameSet(existing: Iterable<String> = emptyList()) {
    private val used = existing.toCollection(sortedSetOf(String.CASE_INSENSITIVE_ORDER))
    private val next = mutableMapOf<String, Int>()

    fun reserve(name: String): String {
        if (used.add(name)) return name
        val split = if (name.endsWith(".tar.gz", true)) name.length - 7
            else name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val stem = name.take(split)
        val suffix = name.drop(split)
        var index = next[name] ?: 1
        while (true) {
            val candidate = "$stem (${index++})$suffix"
            if (used.add(candidate)) {
                next[name] = index
                return candidate
            }
        }
    }
}
