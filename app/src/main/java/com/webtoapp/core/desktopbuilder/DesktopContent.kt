package com.webtoapp.core.desktopbuilder

import com.webtoapp.data.model.displaySettings
import com.webtoapp.data.model.pageScale
import com.webtoapp.data.model.fixedViewportWidth
import com.webtoapp.data.model.resolvedDisplaySettings
import com.webtoapp.data.model.popupPolicy
import com.webtoapp.data.model.JsOpenWindowsPolicy
import android.content.Context
import android.net.Uri
import android.system.Os
import android.system.OsConstants
import android.text.TextUtils
import android.util.Base64
import android.webkit.MimeTypeMap
import com.webtoapp.core.apkbuilder.ApkBuildInputs
import com.webtoapp.core.apkbuilder.entryInSource
import com.webtoapp.core.apkbuilder.orderedBgmTracks
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.linux.PerformanceOptimizerApk
import com.webtoapp.core.shell.findStaticDocumentRoot
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.PresetLrcThemes
import com.webtoapp.data.repository.WebAppRepository
import org.koin.java.KoinJavaComponent
import com.webtoapp.data.model.SplashType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.Normalizer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject

internal class DesktopContent(
    private val context: Context,
    private val project: DesktopProject,
    runtime: File,
    private val protection: DesktopProtection?
) {
    private val app = project.app
    private val inputs = ApkBuildInputs(context, app)
    private val optimizer = app.apkExportConfig?.takeIf { it.performanceOptimization }?.performanceConfig
        ?.toOptimizerConfig()?.let { it.copy(imageQuality = it.imageQuality.coerceIn(1, 100)) }
    private val maxOptimizeBytes = minOf(8L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 48)
    private val www = File(runtime, "www")
    private val paths = mutableSetOf<String>()
    private val assets = mutableMapOf<String, String>()
    private var inlineRemaining = (Runtime.getRuntime().maxMemory() / 32).coerceAtMost(32L * 1024 * 1024)
    private val root = File(context.filesDir, "html_projects").canonicalFile

    private fun reserve(name: String): File {
        require(name.split('/').all { DesktopProject.portableName(it) }) { Strings.desktopEntryError }
        val key = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFC)
        require(paths.add(key)) { Strings.fileLibraryInvalidName }
        return File(www, name)
    }

    private fun write(name: String, data: InputStream) {
        val file = reserve(name)
        if (protection == null) {
            check(file.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
            file.outputStream().buffered().use { data.copyTo(it) }
        } else protection.copy(data, file, name)
    }

    private fun text(name: String, data: String) {
        data.byteInputStream().use { write(name, it) }
    }

    private suspend fun tree(source: File?, prefix: String = "", nodeStatic: Boolean = false) {
        val parent = if (nodeStatic) NodeDependencyManager.getNodeProjectsDir(context).canonicalFile else root
        require(source != null && source.isDirectory && source.canonicalFile.parentFile == parent &&
            DesktopProject.portableName(source.name) && !OsConstants.S_ISLNK(Os.lstat(source.path).st_mode)) { Strings.desktopEntryError }
        val directory = if (nodeStatic) requireNotNull(findStaticDocumentRoot(source, includeWeb = true)) {
            Strings.desktopEntryError
        } else source
        require(directory.canonicalFile.startsWith(source.canonicalFile)) { Strings.desktopEntryError }
        val files = directory.walkTopDown().onEnter { dir ->
            require(!OsConstants.S_ISLNK(Os.lstat(dir.path).st_mode)) { Strings.desktopEntryError }
            dir == directory || dir.name != ".git" && (!nodeStatic ||
                dir.name !in setOf("node_modules", ".cache", ".idea", ".vscode", ".github", ".npm", ".ssh"))
        }.onFail { _, error -> throw error }.drop(1)
        val preserveBytes = optimizer != null && files.any {
            currentCoroutineContext().ensureActive()
            it.extension.lowercase() in setOf("htm", "html", "xhtml") &&
                OsConstants.S_ISREG(Os.lstat(it.path).st_mode) &&
                (it.length() > maxOptimizeBytes || it.readText().contains("integrity", ignoreCase = true))
        }
        files.forEach { file ->
            currentCoroutineContext().ensureActive()
            if (file.parentFile == directory && file.name in setOf("game.android.pck", "game.windows.pck", "game.macos.pck", "game.linux.pck")) return@forEach
            if (nodeStatic && (file.name.startsWith(".env") || file.name in setOf(
                ".npmrc", ".yarnrc", ".yarnrc.yml", ".gitignore", ".gitmodules", "package-lock.json", "yarn.lock", "pnpm-lock.yaml"
            ) || file.extension.lowercase() in setOf("pem", "key", "p12", "pfx", "jks", "keystore", "node", "so"))) return@forEach
            val name = prefix + file.relativeTo(directory).invariantSeparatorsPath
            if (optimizer?.removeUnusedResources == true && file.name in setOf(".DS_Store", "Thumbs.db", "desktop.ini")) return@forEach
            val mode = Os.lstat(file.path).st_mode
            when {
                OsConstants.S_ISREG(mode) -> {
                    val ext = file.extension.lowercase()
                    if (optimizer != null && !preserveBytes && ext in setOf("png", "jpg", "jpeg", "js", "css", "svg") &&
                        file.length() in 1L..maxOptimizeBytes) {
                        val original = file.readBytes()
                        val bytes = optimize(name, original, allowWebP = false)
                        write(name, bytes.inputStream())
                    } else file.inputStream().use { write(name, it) }
                }
                OsConstants.S_ISDIR(mode) -> reserve(name)
                else -> error(Strings.desktopEntryError)
            }
        }
    }

    private val mediaDirectories = setOf("media_apps", "gallery_apps", "splash_media", "app_icons", "bgm", "thumbnails",
        "icon_library", "backup_icons", "backup_splash", "backup_bgm", "backup_bgm_cover", "backup_media", "backup_gallery",
        "backup_announcement", "error_page_media", "html_projects")

    private fun open(path: String): InputStream {
        val uri = Uri.parse(path)
        return when (uri.scheme) {
            "content" -> requireNotNull(context.contentResolver.openInputStream(uri)) { Strings.readFileFailed }
            "asset" -> {
                val key = uri.path.orEmpty().trimStart('/')
                require(key.startsWith("bgm/") && uri.authority.isNullOrEmpty() && key.split('/').all { DesktopProject.portableName(it) }) { Strings.readFileFailed }
                context.assets.open(key)
            }
            "file", null -> {
                val file = if (uri.scheme == null) File(path) else File(requireNotNull(uri.path))
                require(file.isAbsolute && file.isFile && OsConstants.S_ISREG(Os.lstat(file.path).st_mode)) { Strings.readFileFailed }
                val canonical = file.canonicalFile
                val base = context.filesDir.canonicalFile
                val relative = canonical.relativeToOrNull(base)
                val internal = relative != null && relative.invariantSeparatorsPath.substringBefore('/') in mediaDirectories
                val external = context.getExternalFilesDirs(null).filterNotNull().any { canonical.startsWith(it.canonicalFile) }
                require(internal || external) { Strings.readFileFailed }
                canonical.inputStream()
            }
            else -> error(Strings.readFileFailed)
        }
    }

    private fun inline(input: InputStream, mime: String): String {
        val data = ByteArrayOutputStream()
        val buffer = ByteArray(65536)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            inlineRemaining -= count
            require(inlineRemaining >= 0) { Strings.desktopMediaLimit }
            data.write(buffer, 0, count)
        }
        require(data.size() > 0) { Strings.readFileFailed }
        return "data:$mime;base64," + Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP)
    }

    private fun url(path: String): String {
        val address = requireNotNull(path.trim().toHttpUrlOrNull()) { Strings.desktopUrlError }
        require(address.username.isEmpty() && address.password.isEmpty()) { Strings.desktopUrlError }
        require(project.cleartext.permits(address.toString())) { Strings.cleartextBlocked }
        return address.toString()
    }

    private suspend fun optimize(name: String, data: ByteArray, allowWebP: Boolean): ByteArray {
        val options = optimizer ?: return data
        if (name.substringAfterLast('.').lowercase() in setOf("png", "jpg", "jpeg")) {
            val bounds = com.webtoapp.util.BoundedBitmaps.imageBounds(data)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                bounds.outWidth.toLong() * bounds.outHeight > Runtime.getRuntime().maxMemory() / 24) return data
            val header = String(data, 0, minOf(data.size, 65536), Charsets.ISO_8859_1)
            when (bounds.outMimeType) {
                "image/png" -> if ("acTL" in header || "IDAT" !in header) return data
                "image/jpeg" -> if ("Exif" in header) return data
                else -> return data
            }
        }
        return PerformanceOptimizerApk.optimizeBytesForApk(context, name, data,
            options.copy(convertToWebP = allowWebP && options.convertToWebP))
    }

    private suspend fun media(path: String, kind: String): String {
        if (path.toHttpUrlOrNull() != null) return url(path)
        val key = "$kind:$path"
        return assets.getOrPut(key) {
            val uri = Uri.parse(path)
            val types = MimeTypeMap.getSingleton()
            val provided = if (uri.scheme == "content") context.contentResolver.getType(uri) else null
            val extension = (uri.lastPathSegment ?: path).substringAfterLast('.', "").lowercase()
            val known = types.getMimeTypeFromExtension(extension)
            val candidate = provided?.takeUnless { it == "application/octet-stream" } ?: known
            require(candidate == null || candidate.startsWith("$kind/")) { Strings.readFileFailed }
            val mime = candidate?.takeIf { it.startsWith("$kind/") && it.matches(Regex("[a-z]+/[a-z0-9.+-]+")) }
                ?: when (kind) {
                    "video" -> "video/mp4"
                    "audio" -> "audio/mpeg"
                    else -> "image/jpeg"
                }
            val suffix = types.getExtensionFromMimeType(mime) ?: mime.substringAfter('/').substringBefore('+')
            open(path).buffered().use { input ->
                input.mark(1)
                require(input.read() >= 0) { Strings.readFileFailed }
                input.reset()
                val optimized = if (optimizer?.compressImages == true && mime in setOf("image/png", "image/jpeg")) {
                    val limit = maxOptimizeBytes.toInt() + 1
                    input.mark(limit + 1)
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(65536)
                    while (buffer.size() < limit) {
                        val n = input.read(chunk, 0, minOf(chunk.size, limit - buffer.size()))
                        if (n < 0) break
                        buffer.write(chunk, 0, n)
                    }
                    if (buffer.size() == limit) {
                        input.reset()
                        null
                    } else optimize("image.$suffix", buffer.toByteArray(), allowWebP = true)
                } else null
                val webp = optimized != null && optimized.size >= 12 && String(optimized, 8, 4, Charsets.US_ASCII) == "WEBP"
                val stream = optimized?.inputStream() ?: input
                if (project.entry == null) inline(stream, if (webp) "image/webp" else mime)
                else {
                    val relative = "_wta/media/${assets.size}.${if (webp) "webp" else suffix}"
                    write(relative, stream)
                    require(File(www, relative).length() > 0) { Strings.readFileFailed }
                    "/$relative"
                }
            }
        }
    }

    private suspend fun gallery(source: WebApp = app): JSONObject {
        val gallery = requireNotNull(source.galleryConfig)
        val selection = if (source === app) inputs.galleryItems else ApkBuildInputs(context, source).galleryItems
        return JSONObject().put("device", gallery.useDeviceFolder)
            .put("mode", gallery.playMode.name).put("interval", gallery.imageInterval.coerceAtLeast(1))
            .put("loop", gallery.loop).put("autoplay", gallery.autoPlay).put("shuffle", gallery.shuffleOnLoop)
            .put("columns", gallery.gridColumns.coerceIn(1, 12)).put("view", gallery.defaultView.name)
            .put("thumbs", gallery.showThumbnailBar).put("info", gallery.showMediaInfo)
            .put("audio", gallery.enableAudio).put("autoNext", gallery.videoAutoNext).put("remember", gallery.rememberPosition)
            .put("sort", gallery.sortOrder.name)
            .put("categories", JSONArray(gallery.categories.sortedBy { it.sortIndex }.map {
                JSONObject().put("id", it.id).put("name", it.name)
            }))
            .put("items", JSONArray(selection.map { item ->
                val kind = item.type.name.lowercase()
                JSONObject().put("id", item.id).put("src", media(item.path, kind))
                    .put("type", kind).put("category", item.categoryId).put("name", item.name)
                    .put("date", item.createdAt).put("duration", item.formattedDuration)
                    .put("thumbnail", item.thumbnailPath?.takeIf { it.isNotBlank() }?.let { media(it, "image") })
            }))
    }

    private suspend fun siteSource(site: MultiWebSite, index: Int): String {
        val prefix = "sites/$index/"
        val source = inputs.multiWebSiteSourceDirs[site.id]
        val path = when {
            source != null -> {
                tree(source, prefix)
                prefix + site.entryInSource().ifBlank { site.htmlConfig?.getValidEntryFile().orEmpty() }
            }
            site.type == "INLINE_HTML" && site.inlineHtml.isNotBlank() -> {
                text(prefix + "index.html", site.inlineHtml)
                prefix + "index.html"
            }
            site.localFilePath.isNotBlank() -> "local/" + site.localFilePath.replace('\\', '/').trimStart('/')
            else -> return url(site.url)
        }
        require(path.split('/').all { DesktopProject.portableName(it) } && File(www, path).isFile) { Strings.desktopEntryError }
        return "/" + path.split('/').joinToString("/") { Uri.encode(it) }
    }

    private suspend fun picture(value: MultiWebPicture?): JSONObject? {
        if (value == null || !value.hasStoredAsset()) return null
        val directory = requireNotNull(inputs.multiWebProjectDir) { Strings.desktopEntryError }
        val folder = File(directory, MultiWebPicture.DIRECTORY)
        require(directory.canonicalFile.parentFile == root && folder.canonicalFile.parentFile == directory.canonicalFile) {
            Strings.desktopEntryError
        }
        val file = value.file(directory)
        require(file.canonicalFile.parentFile == folder.canonicalFile) { Strings.desktopEntryError }
        return JSONObject().put("src", media(file.path, "image"))
            .put("x", value.focusX.coerceIn(0f, 1f).toDouble()).put("y", value.focusY.coerceIn(0f, 1f).toDouble())
    }

    private suspend fun singleMedia(source: WebApp): JSONObject {
        val options = source.mediaConfig
        val kind = source.appType.name.lowercase()
        val path = options?.mediaPath?.takeIf { it.isNotBlank() } ?: source.url
        return JSONObject().put("src", media(path, kind)).put("type", source.appType.name)
            .put("audio", options?.enableAudio ?: true).put("loop", options?.loop ?: true)
            .put("autoplay", options?.autoPlay ?: true).put("fill", options?.fillScreen ?: true)
    }

    private suspend fun sites(): JSONObject {
        val multi = requireNotNull(app.multiWebConfig)
        if (project.sites.any { it.localFilePath.isNotBlank() && it.id !in inputs.multiWebSiteSourceDirs && it.inlineHtml.isBlank() }) {
            tree(inputs.multiWebProjectDir, "local/")
        }
        val sites = JSONArray()
        val appearance = multi.appearance ?: MultiWebAppearance()
        val top = multi.displayMode == "TOP_TABS"
        val style = JSONObject()
            .put("picture", picture(appearance.background)).put("background", appearance.backgroundColor)
            .put("domains", appearance.showDomains).put("content", appearance.contentMode(multi.showSiteIcons))
            .put("pageColor", appearance.backgroundMode(top) == "PAGE")
            .put("tabWidth", appearance.tabWidth).put("indicator", appearance.indicator(top))
            .put("swipe", appearance.canSwipe(top)).put("loop", appearance.loopTabs)
            .put("animation", appearance.animation(top)).put("reselect", appearance.reselectAction)
            .put("radius", appearance.cardRadius.coerceIn(0, 100)).put("gap", appearance.cardSpacing.coerceIn(0, 80))
            .put("cover", appearance.coverPercent.coerceIn(1, 100)).put("scale", appearance.coverScale)
            .put("cardTitle", appearance.cardTitle).put("shadow", appearance.cardShadow.coerceIn(0, 64))
            .put("border", appearance.cardBorder).put("opacity", appearance.cardOpacity.coerceIn(0, 100))
            .put("end", appearance.drawerEnd).put("width", appearance.drawerWidth.takeIf { it > 0 }?.coerceIn(200, 420))
            .put("search", appearance.drawerSearch).put("favorites", appearance.drawerFavorites)
            .put("gesture", appearance.drawerGesture)
        project.sites.forEachIndexed { index, item ->
            val source = if (item.sourceAppId > 0 && item.appType in setOf("GALLERY", "IMAGE", "VIDEO")) {
                requireNotNull(KoinJavaComponent.get<WebAppRepository>(WebAppRepository::class.java).getWebApp(item.sourceAppId)) {
                    Strings.desktopEntryError
                }.also {
                    require(it.appType.name == item.appType && !it.activationEnabled && it.apkExportConfig?.encryptionConfig?.enabled != true) {
                        Strings.desktopProtected
                    }
                }
            } else null
            val embedded = when (source?.appType) {
                AppType.GALLERY -> gallery(requireNotNull(source)).put("type", "GALLERY")
                AppType.IMAGE, AppType.VIDEO -> singleMedia(requireNotNull(source))
                else -> null
            }
            val address = if (embedded == null) siteSource(item, index) else null
            val web = item.webViewConfig?.takeIf { multi.sitesUseOwnConfig } ?: app.webViewConfig
            val savedDisplay = if (multi.sitesUseOwnConfig && item.sourceAppId > 0 && source == null && item.sourceAppId != app.id) {
                KoinJavaComponent.get<WebAppRepository>(WebAppRepository::class.java)
                    .getWebApp(item.sourceAppId)?.takeIf { it.appType.name == item.appType }?.webViewConfig?.displaySettings
            } else null
            val display = (savedDisplay?.applyTo(web) ?: web).resolvedDisplaySettings()
            sites.put(JSONObject().put("src", address).put("id", item.id.ifBlank { index.toString() })
                .put("name", item.name.ifBlank { source?.name ?: address?.toHttpUrlOrNull()?.host ?: (index + 1).toString() })
                .put("category", item.category).put("emoji", item.iconEmoji.takeIf { multi.showSiteIcons })
                .put("icon", if (multi.showSiteIcons) picture(item.artwork?.icon) else null)
                .put("cover", picture(item.artwork?.cover)).put("accent", item.artwork?.accent?.ifBlank { item.themeColor } ?: item.themeColor)
                .put("embedded", embedded).put("script", web.javaScriptEnabled && item.htmlConfig?.enableJavaScript != false)
                .put("download", web.downloadEnabled).put("popup", web.popupPolicy == JsOpenWindowsPolicy.ALLOW && !web.popupBlockerEnabled)
                .put("storage", web.domStorageEnabled && item.htmlConfig?.enableLocalStorage != false)
                .put("zoom", display.pageScale / 100.0)
                .put("viewportWidth", display.fixedViewportWidth)
                .put("text", display.textZoomPercent))
        }
        return JSONObject().put("items", sites).put("mode", multi.displayMode).put("style", style)
            .put("columns", multi.cardColumns.coerceIn(1, 8)).put("drawerColumns", multi.drawerColumns.coerceIn(1, 6))
            .put("ratio", multi.cardAspectRatio.coerceIn(.5f, 3f).toDouble())
            .put("refresh", multi.refreshInterval.coerceAtLeast(0)).put("start", multi.startTab)
            .put("selected", multi.startSiteId).put("isolated", multi.independentSessions)
    }

    suspend fun write(page: JSONObject) {
        if (project.generated) {
            val message = TextUtils.htmlEncode(Strings.loadFailed)
            val retry = TextUtils.htmlEncode(Strings.retry)
            text("index.html", """
                <!doctype html><html><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <style>
                #wta-startup{position:fixed;inset:0;display:grid;place-content:center;gap:1em;text-align:center;font:16px system-ui;color-scheme:light dark;background:Canvas;color:CanvasText;animation:waiting 1s step-end}
                @keyframes waiting{from{visibility:hidden}to{visibility:visible}}
                </style></head><body>
                <section role="alert" id="wta-startup">$message<a href="index.html">$retry</a></section>
                </body></html>
            """.trimIndent())
            val content = when (app.appType) {
                AppType.MULTI_WEB -> sites()
                AppType.GALLERY -> gallery()
                else -> singleMedia(app)
            }
            page.put("content", content.put("type", app.appType.name).put("name", project.name)
                .put("background", project.background?.joinToString(",", "rgb(", ")")))
        } else if (project.entry != null) {
            tree(inputs.projectDir, nodeStatic = app.appType == AppType.NODEJS_APP)
            require(File(www, project.entry).isFile) { Strings.desktopEntryError }
        }
        if (!project.javaScript) return
        val recovery = page.optJSONObject("recovery")
        if (recovery?.optString("mode") == "CUSTOM_MEDIA") {
            inputs.errorPageMediaPath?.takeIf { it.isNotBlank() }?.let { path ->
                val video = Uri.parse(path).lastPathSegment?.substringAfterLast('.')?.lowercase() in setOf("mp4", "webm", "mov", "m4v")
                recovery.put("video", video).put("media", media(path, if (video) "video" else "image"))
            }
        }
        val splash = app.splashConfig
        val splashPath = inputs.splashMediaPath
        if (splash != null && !splashPath.isNullOrBlank()) {
            require(splash.type != SplashType.LOTTIE) { Strings.lottieDesktop }
            val video = splash.type == SplashType.VIDEO
            page.put("splash", JSONObject().put("video", video).put("src", media(splashPath, if (video) "video" else "image"))
                .put("duration", splash.duration.coerceAtLeast(1)).put("skip", splash.clickToSkip)
                .put("countdown", splash.showCountdown).put("fill", splash.fillScreen).put("audio", splash.enableAudio)
                .put("from", splash.videoStartMs.coerceAtLeast(0)).put("to", splash.videoEndMs))
        }
        app.bgmConfig?.takeIf { app.bgmEnabled && it.playlist.isNotEmpty() }?.let { audio ->
            page.put("player", JSONObject().put("mode", audio.playMode.name)
                .put("volume", audio.volume.coerceIn(0f, 1f).toDouble()).put("autoplay", audio.autoPlay)
                .put("floating", audio.showFloatingPlayer != false).put("session", audio.showNotificationPlayer != false)
                .put("theme", PresetLrcThemes.resolve(audio.lrcTheme).takeIf { audio.showLyrics }?.let {
                    val preset = PresetLrcThemes.getById(it.id)
                    val followsTheme = preset != null && it.textColor == preset.textColor &&
                        it.backgroundColor == preset.backgroundColor && it.highlightColor == preset.highlightColor
                    JSONObject().put("id", it.id).put("followsTheme", followsTheme).put("size", it.fontSize.toDouble()).put("family", it.fontFamily)
                        .put("color", it.textColor).put("accent", it.highlightColor).put("background", it.backgroundColor)
                        .put("stroke", it.strokeColor).put("width", it.strokeWidth.toDouble()).put("shadow", it.shadowEnabled)
                        .put("motion", it.animationType.name).put("position", it.position.name).put("translation", it.showTranslation)
                })
                .put("tracks", JSONArray(app.orderedBgmTracks().map { track ->
                    JSONObject().put("name", track.name).put("src", media(track.path, "audio"))
                        .put("cover", track.coverPath?.takeIf { it.isNotBlank() }?.let { media(it, "image") })
                        .put("lyrics", if (audio.showLyrics) track.lrcData?.lines?.let { lines ->
                            JSONArray(lines.map { JSONArray(listOf(it.startTime, it.endTime, it.text, it.translation.orEmpty())) })
                        } else null)
                })))
        }
        page.optJSONObject("announcement")?.takeIf { it.optBoolean("showIcon") }?.let { note ->
            inputs.announcementIconPath?.let { note.put("icon", media(it, "image")) }
        }
    }
}
