package com.webtoapp.core.engine.download

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun geckoPrefs(abi: String, marker: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        for (path in GeckoOmni.preferences(abi) + "shared.js") {
            zip.putNextEntry(ZipEntry(path))
            zip.write(marker)
            zip.closeEntry()
        }
    }
    return bytes.toByteArray()
}

internal fun geckoArchive(dir: File, abi: String, marker: Int, complete: Boolean = true, resourceAbi: String = abi): File {
    val file = File.createTempFile("engine", ".aar", dir)
    ZipOutputStream(file.outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry("assets/omni.ja"))
        zip.write(geckoPrefs(resourceAbi, marker))
        zip.closeEntry()
        val libraries = EngineFileManager.requiredGeckoLibraries
        for (name in if (complete) libraries else libraries.dropLast(1)) {
            zip.putNextEntry(ZipEntry("jni/$abi/$name"))
            zip.write(marker)
            zip.closeEntry()
        }
    }
    return file
}
