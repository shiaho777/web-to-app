package com.webtoapp.core.host.files

import com.webtoapp.core.lightentry.EntryOutput
import java.io.File
import java.io.OutputStream
import java.io.Serializable

internal data class DocumentSource(val file: File, val bytes: Long, val modified: Long, val displayName: String = file.name) : Serializable {
    constructor(file: File, displayName: String = file.name) : this(file, file.length(), file.lastModified(), displayName)
    constructor(entry: LibraryEntry) : this(entry.file, entry.bytes, entry.modified, entry.name)

    fun matchesFile(): Boolean = file.isFile && file.length() == bytes && file.lastModified() == modified

    fun checkCurrent(library: ManagedFileLibrary) {
        val entry = library.entry(file)
        if (entry.directory || entry.bytes != bytes || entry.modified != modified) {
            throw LibraryException(FileProblem.CHANGED, file)
        }
    }

    fun copyTo(
        library: ManagedFileLibrary,
        open: () -> OutputStream,
        launcherCache: File? = null,
        onProgress: (Long) -> Unit
    ) {
        fun verifySource() {
            if (launcherCache == null || !EntryOutput.owns(launcherCache, file)) {
                checkCurrent(library)
                return
            }
            if (!file.exists()) throw LibraryException(FileProblem.MISSING, file)
            if (bytes <= 0 || !matchesFile()) throw LibraryException(FileProblem.CHANGED, file)
        }
        verifySource()
        file.inputStream().use { input ->
            open().use { output ->
                val buffer = ByteArray(128 * 1024)
                var copied = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    copied += count
                    if (copied > bytes) throw LibraryException(FileProblem.CHANGED, file)
                    output.write(buffer, 0, count)
                    onProgress(copied)
                }
                if (copied != bytes) throw LibraryException(FileProblem.CHANGED, file)
                verifySource()
            }
        }
    }
}
