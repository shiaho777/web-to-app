package com.webtoapp.core.desktopbuilder

import android.content.Context
import android.net.Uri
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.text.Normalizer
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal object DesktopArchive {
    suspend fun extract(context: Context, uri: Uri, target: DesktopTarget, output: File) {
        require(uri.scheme == "content") { Strings.readFileFailed }
        val input = requireNotNull(context.contentResolver.openInputStream(uri)) { Strings.readFileFailed }
        extract(input, target, output)
    }

    suspend fun extract(input: java.io.InputStream, target: DesktopTarget, output: File, toolchain: Boolean = false) {
        val names = hashSetOf<String>()
        var count = 0
        var total = 0L
        val buffer = ByteArray(131072)
        val platforms = DesktopTarget.entries.map { it.name }
        ZipInputStream(input.buffered()).use { archive ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val entry = archive.nextEntry ?: break
                require(++count <= 100000 && entry.name.length <= 2048) { Strings.desktopCorrupt }
                val parts = entry.name.removeSuffix("/").split('/')
                require(parts.size <= 96 && parts.all { part ->
                    if (toolchain) part.isNotEmpty() && part != "." && part != ".." && '\\' !in part && '\u0000' !in part
                    else DesktopProject.portableName(part)
                }) { Strings.fileLibraryInvalidName }
                val offset = when {
                    toolchain -> -1
                    parts.first() in platforms -> 0
                    parts.take(2) == listOf(".webtoapp","desktop") -> 2
                    else -> -1
                }
                val drop = if (offset < 0) 0 else offset + 1
                val skip = entry.isDirectory || parts.first() == "__MACOSX" || parts.last() == ".DS_Store" ||
                    offset >= 0 && parts.getOrNull(offset) != target.name
                val file = if (skip) null else {
                    val path = parts.drop(drop).joinToString("/")
                    require(parts.size > drop + 1 && names.add(if (toolchain) path else Normalizer.normalize(path.lowercase(), Normalizer.Form.NFC))) {
                        Strings.fileLibraryInvalidName + " · " + path
                    }
                    File(output, path).also {
                        val parent = requireNotNull(it.parentFile)
                        check((parent.isDirectory || parent.mkdirs()) && it.createNewFile()) { Strings.fileLibraryInvalidName }
                    }
                }
                file?.outputStream()?.buffered().use { sink ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = archive.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= 2_147_483_648L) { Strings.desktopCorrupt }
                        sink?.write(buffer, 0, n)
                    }
                }
            }
        }
        require(names.isNotEmpty()) { Strings.readFileFailed + " · " + target.name }
    }
}
