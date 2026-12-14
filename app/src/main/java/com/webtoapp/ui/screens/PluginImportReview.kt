package com.webtoapp.ui.screens

import android.content.Context
import android.net.Uri
import com.google.gson.JsonParser
import com.webtoapp.core.extension.ChromeExtensionParser
import com.webtoapp.core.extension.ExtensionFileManager
import com.webtoapp.core.plugin.*
import com.webtoapp.util.SafeZip
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream
import org.json.JSONObject

internal class PluginImportReview private constructor(
    val plugin: Plugin,
    val chrome: ChromeExtensionParser.ParseResult? = null,
    private val directory: File? = null,
    private val manifest: PluginManifest? = null,
    private val files: Map<String, String> = emptyMap()
) {
    fun discard() {
        directory?.deleteRecursively()
    }

    suspend fun install(context: Context, store: PluginStore) {
        if (chrome != null) {
            val (id, _) = ExtensionFileManager(context).finalizeChromeExtensionDir(requireNotNull(directory))
            check(id == plugin.chromeExtId)
            store.upsertChromeRecord(plugin)
        } else {
            store.installPackage(requireNotNull(manifest), plugin.kind, files).getOrThrow()
        }
    }

    companion object {
        private const val SCRIPT_LIMIT = 8L * 1024 * 1024
        private const val ARCHIVE_LIMIT = 50L * 1024 * 1024

        fun prepare(context: Context, uri: Uri, importer: PluginImporter): PluginImportReview {
            val name = importer.fileNameFor(uri) ?: uri.lastPathSegment.orEmpty()
            val script = name.endsWith(".js", ignoreCase = true)
            val source = requireNotNull(context.contentResolver.openInputStream(uri))
            if (script) {
                val text = source.use { SafeZip.EntryGuard(maxTotalBytes = SCRIPT_LIMIT).readBytes(it) }.toString(Charsets.UTF_8)
                require(text.isNotBlank())
                val manifest = importer.manifestFromUserScript(text, name)
                return packageReview(manifest, PluginKind.USERSCRIPT, mapOf(PluginStore.PLUGIN_FILE to buildPluginHtml(text, "")))
            }
            val archive = File(context.cacheDir, "plugin-${UUID.randomUUID()}.zip")
            val unpacked = File(context.cacheDir, "tmp_${UUID.randomUUID().toString().take(12)}")
            var keepDirectory = false
            try {
                source.use { input ->
                    archive.outputStream().use { SafeZip.EntryGuard(maxTotalBytes = ARCHIVE_LIMIT).copyTo(input, it) }
                }
                val crx = ChromeExtensionParser.isCrxFile(archive)
                if (!crx) {
                    val files = try {
                        importer.unzipPackage(Uri.fromFile(archive))
                    } catch (failure: SafeZip.ZipBombException) {
                        if (name.endsWith(".hcj", true)) throw failure
                        null
                    }
                    if (files != null) {
                        val raw = files.getValue(PluginStore.MANIFEST_FILE)
                        val manifest = requireNotNull(PluginManifest.fromJson(raw))
                        val kind = PluginKind.parse(JsonParser.parseString(raw).asJsonObject.get("kind")?.asString)
                        require(kind != PluginKind.CHROME_EXTENSION)
                        return packageReview(manifest, kind, files - PluginStore.MANIFEST_FILE)
                    }
                    require(!name.endsWith(".hcj", true))
                }
                require(unpacked.mkdirs())
                archive.inputStream().use { input ->
                    if (crx) input.channel.position(ChromeExtensionParser.getCrxZipOffset(archive))
                    ZipInputStream(input.buffered()).use { zip ->
                        SafeZip.extractAll(zip, unpacked, filter = { !it.startsWith("__MACOSX/") && !it.endsWith(".DS_Store") })
                    }
                }
                val root = requireNotNull(unpacked.walkTopDown().maxDepth(4)
                    .filter { it.isDirectory && it.resolve("manifest.json").isFile }
                    .minByOrNull { it.relativeTo(unpacked).path.count { ch -> ch == File.separatorChar } })
                val manifest = JSONObject(root.resolve("manifest.json").readText())
                val id = ChromeExtensionParser.computeExtensionId(manifest) ?: unpacked.name.removePrefix("tmp_")
                val result = ChromeExtensionParser.parseFromDirectory(root, overrideExtensionId = id)
                require(result.isValid)
                val plugin = requireNotNull(chromePluginFromModules(result.modules))
                require(plugin.chromeExtId == id)
                keepDirectory = true
                return PluginImportReview(plugin, result, unpacked)
            } finally {
                archive.delete()
                if (!keepDirectory) unpacked.deleteRecursively()
            }
        }

        private fun packageReview(manifest: PluginManifest, kind: PluginKind, files: Map<String, String>): PluginImportReview {
            require(manifest.name.isNotBlank())
            require(manifest.id.isBlank() || isPluginPackageDirName(manifest.id))
            val preview = Plugin.fromManifest(
                manifest, manifest.id, kind,
                hasPanel = files[PluginStore.PLUGIN_FILE]?.let(::hasPanelMarkup) == true || PluginStore.PANEL_FILE in files,
                hasCss = PluginStore.CSS_FILE in files
            )
            return PluginImportReview(preview, manifest = manifest, files = files)
        }
    }
}
