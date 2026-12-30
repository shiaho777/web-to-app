package com.webtoapp.core.engine.download

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.webtoapp.core.engine.EngineType
import java.io.File
import java.io.IOException

class EngineFileManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "engine_manager"
        private const val KEY_VERSION_PREFIX = "engine_version_"
        private const val KEY_DOWNLOAD_TIME_PREFIX = "engine_download_time_"

        private const val GECKO_ENGINE_DIR = "gecko_engine"

        const val GECKO_OMNI_JA = "omni.ja"
        internal val requiredGeckoLibraries = listOf(
            "libxul.so", "libmozglue.so", "libnss3.so", "libfreebl3.so", "libsoftokn3.so",
            "libgkcodecs.so", "liblgpllibs.so", "libmozavcodec.so", "libmozavutil.so",
            "libplugin-container.so", "libcrashhelper.so", "libminidump_analyzer.so"
        )
    }

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getEngineDir(type: EngineType): File {
        val dirName = when (type) {
            EngineType.GECKOVIEW -> GECKO_ENGINE_DIR
            else -> return File(context.filesDir, "engines")
        }
        return File(context.filesDir, dirName).apply { mkdirs() }
    }

    fun getAbiDir(type: EngineType, abi: String): File {
        return File(getEngineDir(type), "lib/$abi").apply { mkdirs() }
    }

    fun isEngineDownloaded(type: EngineType, requiredVersion: String? = null): Boolean {
        if (!type.requiresDownload) return true
        if (requiredVersion != null && getDownloadedVersion(type) != requiredVersion) return false
        return isAbiDownloaded(type, getDevicePrimaryAbi())
    }

    private fun validLibraries(dir: File): Boolean = requiredGeckoLibraries.all { name ->
        val file = File(dir, name)
        file.isFile && file.length() > 0
    }

    fun isAbiDownloaded(type: EngineType, abi: String): Boolean {
        val abiDir = File(getEngineDir(type), "lib/$abi")
        if (type == EngineType.GECKOVIEW) {
            return abi in GeckoEngineDownloader.SUPPORTED_ABIS && validLibraries(abiDir) &&
                abi in GeckoOmni.installed(getOmniJaFile(type))
        }
        return abiDir.listFiles()?.any { it.isFile && it.extension == "so" && it.length() > 0 } == true
    }

    fun getOmniJaFile(type: EngineType): File {
        return File(getEngineDir(type), GECKO_OMNI_JA)
    }

    fun isOmniJaDownloaded(type: EngineType): Boolean {
        return getOmniJaFile(type).let { it.isFile && it.length() > 0 }
    }

    fun getDevicePrimaryAbi(): String {
        val processAbis = if (android.os.Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        return processAbis.firstOrNull() ?: Build.SUPPORTED_ABIS.first()
    }

    fun getDownloadedVersion(type: EngineType): String? {
        return prefs.getString("${KEY_VERSION_PREFIX}${type.name}", null)
    }

    fun getDownloadTime(type: EngineType): Long? =
        prefs.getLong("${KEY_DOWNLOAD_TIME_PREFIX}${type.name}", 0L).takeIf { it > 0L }

    fun setDownloadedVersion(type: EngineType, version: String) {
        val saved = prefs.edit()
            .putString("${KEY_VERSION_PREFIX}${type.name}", version)
            .putLong("${KEY_DOWNLOAD_TIME_PREFIX}${type.name}", System.currentTimeMillis())
            .commit()
        if (!saved) throw IOException(PREFS_NAME)
    }

    fun getEngineSize(type: EngineType): Long {
        val dir = getEngineDir(type)
        if (!dir.exists()) return 0
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun deleteEngineFiles(type: EngineType): Boolean {
        val dir = getEngineDir(type)
        if (!dir.deleteRecursively()) return false
        return prefs.edit()
            .remove("${KEY_VERSION_PREFIX}${type.name}")
            .remove("${KEY_DOWNLOAD_TIME_PREFIX}${type.name}")
            .commit()
    }

    fun listEngineNativeLibs(type: EngineType): Map<String, List<File>> {
        val result = mutableMapOf<String, List<File>>()
        val libDir = File(getEngineDir(type), "lib")
        if (!libDir.exists()) return result

        libDir.listFiles()?.filter { it.isDirectory }?.forEach { abiDir ->
            if (type == EngineType.GECKOVIEW &&
                (abiDir.name !in GeckoEngineDownloader.SUPPORTED_ABIS || !validLibraries(abiDir))) return@forEach
            val soFiles = abiDir.listFiles().orEmpty().filter { it.isFile && it.extension == "so" }.sortedBy { it.name }
            if (soFiles.isNotEmpty()) {
                result[abiDir.name] = soFiles
            }
        }
        return result
    }
}
