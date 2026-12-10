package com.webtoapp.core.host.files

import android.webkit.MimeTypeMap
import com.webtoapp.core.i18n.Strings
import java.io.File

internal val LibraryArea?.label get() = when (this) {
    LibraryArea.APK -> Strings.fileManagerSectionApk
    LibraryArea.AAB -> Strings.fileManagerSectionAab
    LibraryArea.CLONES -> Strings.fileManagerSectionCloned
    LibraryArea.UPDATES -> Strings.fileManagerSectionUpdateApks
    LibraryArea.LOGS -> Strings.fileManagerSectionLogs
    LibraryArea.PROJECTS -> Strings.depSectionProjects
    LibraryArea.PERSONAL -> Strings.fileManagerSectionUserFiles
    null -> Strings.all
}

internal fun File.documentMime(): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase()) ?: "application/octet-stream"

internal fun File.mime(): String = when (extension.lowercase()) {
    "apk" -> "application/vnd.android.package-archive"
    "log", "txt", "md" -> "text/plain"
    else -> documentMime()
}

internal fun File.isTextDocument() = mime().startsWith("text/") || extension.lowercase() in
    setOf("json", "xml", "yaml", "yml", "js", "ts", "kt", "py", "go", "php", "toml", "ini", "conf", "sh")
