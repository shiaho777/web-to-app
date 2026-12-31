package com.webtoapp.core.apkbuilder

import android.content.Context
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.data.model.HtmlConfig
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request

internal object GodotAndroidExport {
    const val packEntry = "assets/" + GodotAndroidRuntime.assetPath
    const val noticeEntry = "assets/wta_godot/NOTICE.txt"
    const val runtimeSha256 = "9c4bc60f915095a4f75f306340023c4519a1975e7886ffd5cdccb9a594fadd81"
    private const val runtimeSize = 103_241_219L
    private val runtimeLock = Mutex()
    val runtimeEntries = listOf("libgodot_android.so", "libc++_shared.so").map { "lib/${GodotAndroidRuntime.abi}/$it" }

    fun findPack(context: Context, htmlConfig: HtmlConfig?): File? {
        val directory = htmlConfig?.projectId?.takeIf(String::isNotBlank)?.let { File(context.filesDir, "html_projects/$it") }
        return findPack(directory)
    }

    fun findPack(directory: File?): File? {
        if (directory == null) return null
        val pack = File(directory, GodotAndroidRuntime.packName)
        return pack.takeIf(File::isFile)
    }

    fun packMatchesRuntime(pack: File): Boolean {
        val header = ByteArray(20)
        return pack.inputStream().use { input ->
            var read = 0
            while (read < header.size) {
                val size = input.read(header, read, header.size - read)
                if (size == -1) return@use false
                read += size
            }
            val values = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val magic = values.int
            val format = values.int
            val major = values.int
            val minor = values.int
            val patch = values.int
            magic == 0x43504447 && format in 2..4 && major == 4 && minor == 7 && patch in 0..1
        }
    }

    suspend fun embedRuntime(context: Context, apk: ZipOutputStream) {
        val archive = runtimeLock.withLock { prepareRuntime(context) }
        ZipFile(archive).use { runtime ->
            for (path in runtimeEntries) {
                val entry = runtime.getEntry("jni/" + path.removePrefix("lib/"))
                    ?: error("Missing $path in Godot ${GodotAndroidRuntime.version}")
                apk.putNextEntry(ZipEntry(path))
                runtime.getInputStream(entry).use { it.copyTo(apk, 64 * 1024) }
                apk.closeEntry()
            }
        }
    }

    fun embedNotice(context: Context, apk: ZipOutputStream) {
        apk.putNextEntry(ZipEntry(noticeEntry))
        context.assets.open("godot_android/NOTICE.txt").use { it.copyTo(apk) }
        apk.closeEntry()
    }

    private suspend fun prepareRuntime(context: Context): File {
        val directory = File(context.cacheDir, "godot_android_runtime")
        check(directory.isDirectory || directory.mkdirs())
        val version = GodotAndroidRuntime.version
        val archive = File(directory, "godot-$version.aar")
        if (archive.length() == runtimeSize &&
            archive.inputStream().buffered().use(::hashRuntime) == runtimeSha256
        ) return archive

        com.webtoapp.core.download.RuntimeDownloadConsent.requireDownload("Godot $version")
        val download = File.createTempFile("godot-", ".aar", directory)
        try {
            val url = "https://repo.maven.apache.org/maven2/org/godotengine/godot/$version/godot-$version.aar"
            val request = Request.Builder().url(url).build()
            NetworkModule.downloadClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Godot download HTTP ${response.code}" }
                val body = checkNotNull(response.body)
                val digest = MessageDigest.getInstance("SHA-256")
                val length = body.byteStream().use { input ->
                    download.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            copied += read
                            check(copied <= runtimeSize) { "Unexpected Godot download size" }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                        copied
                    }
                }
                check(length == runtimeSize && digest.digest().toHexString() == runtimeSha256) {
                    "Godot runtime checksum mismatch"
                }
            }
            check(download.renameTo(archive)) { "Could not install the Godot runtime cache" }
            return archive
        } finally {
            download.delete()
        }
    }

    private fun hashRuntime(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            digest.update(buffer, 0, count)
        }
        return digest.digest().toHexString()
    }
}
