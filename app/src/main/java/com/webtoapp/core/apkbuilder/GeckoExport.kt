package com.webtoapp.core.apkbuilder

import android.content.Context
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.engine.download.DownloadState
import com.webtoapp.core.engine.download.EngineFileManager
import com.webtoapp.core.engine.download.GeckoEngineDownloader
import com.webtoapp.core.engine.download.GeckoOmni
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.io.IOException
import java.util.zip.ZipOutputStream

internal class GeckoExport private constructor(
    val nativeLibs: Map<String, List<File>>,
    val omniJa: File
) {
    fun write(out: ZipOutputStream, logger: BuildLogger) {
        for ((abi, files) in nativeLibs) {
            for (file in files) {
                val path = "lib/$abi/${file.name}"
                logger.log("Injecting: $path (${file.length() / 1024} KB)")
                ZipUtils.writeEntryDeflatedStreaming(out, path, file)
            }
        }
        ZipUtils.writeEntryDeflatedStreaming(out, "assets/omni.ja", omniJa)
        logger.logKeyValue("geckoNativeLibsInjected", nativeLibs.values.sumOf { it.size })
        logger.logKeyValue("geckoOmniJaInjected", true)
    }

    companion object {
        private val type = EngineType.GECKOVIEW

        suspend fun ensure(context: Context, abis: List<String>, progress: (Int, String) -> Unit) {
            if (!type.supported) throw IOException(Strings.engineGeckoNotDownloaded)
            val files = EngineFileManager(context)
            val downloader = GeckoEngineDownloader(context, files)
            downloader.migrateLegacyOmni()
            installMissing(files, abis) { abi ->
                progress(18, "${Strings.engineDownloading} GeckoView · $abi")
                if (!downloader.download(abi)) {
                    val error = downloader.downloadState.value as? DownloadState.Error
                    throw IOException(Strings.downloadFailed("GeckoView · $abi", error?.message ?: Strings.downloadFailed))
                }
            }
        }

        suspend fun installMissing(files: EngineFileManager, abis: List<String>, install: suspend (String) -> Unit) {
            for (abi in abis.ifEmpty { GeckoEngineDownloader.SUPPORTED_ABIS }) {
                if (files.getDownloadedVersion(type) != GeckoEngineDownloader.DEFAULT_VERSION ||
                    !files.isAbiDownloaded(type, abi)) install(abi)
            }
        }

        fun resolve(context: Context, filters: List<String>): GeckoExport {
            val files = EngineFileManager(context)
            val abis = filters.ifEmpty { GeckoEngineDownloader.SUPPORTED_ABIS }
            val libraries = files.listEngineNativeLibs(type)
            val omni = files.getOmniJaFile(type)
            val resources = GeckoOmni.installed(omni)
            val missing = abis.filterNot { it in libraries && it in resources }
            if (files.getDownloadedVersion(type) != GeckoEngineDownloader.DEFAULT_VERSION || missing.isNotEmpty()) {
                throw IOException("${Strings.engineGeckoNotDownloaded} · ${missing.ifEmpty { abis }.joinToString()}")
            }
            return GeckoExport(abis.associateWith { libraries.getValue(it) }, omni)
        }
    }
}
