package com.webtoapp.util

import android.app.DownloadManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.webkit.MimeTypeMap
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.DocumentDownloadPolicy
import com.webtoapp.core.webview.WebDownloadReferrer
import com.webtoapp.data.model.DownloadLocationMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.UnsupportedEncodingException
import java.net.URLDecoder

object DownloadHelper {

    private const val TAG = "DownloadHelper"

    private val DOWNLOAD_ALLOWED_SCHEMES = setOf("http", "https")

    private val RFC5987_REGEX = Regex("""filename\*\s*=\s*([^']*)'([^']*)'([^;]+)""", RegexOption.IGNORE_CASE)
    private val QUOTED_FILENAME_REGEX = Regex("""filename\s*=\s*"([^"]+)""""", RegexOption.IGNORE_CASE)
    private val UNQUOTED_FILENAME_REGEX = Regex("""filename\s*=\s*([^;\s]+)""", RegexOption.IGNORE_CASE)

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun parseFileName(url: String, contentDisposition: String?, mimeType: String?): String {
        var fileName: String? = null

        if (!contentDisposition.isNullOrBlank()) {
            fileName = parseContentDisposition(contentDisposition)
        }

        if (fileName.isNullOrBlank()) {
            fileName = parseFileNameFromUrl(url)
        }

        if (fileName.isNullOrBlank()) {
            fileName = URLUtil.guessFileName(url, contentDisposition, mimeType) ?: "download"
        }

        fileName = ensureExtension(fileName, mimeType)

        return fileName.substringAfterLast('/').substringAfterLast('\\')
            .takeUnless { it.isBlank() || it == "." || it == ".." } ?: "download"
    }

    private fun parseContentDisposition(contentDisposition: String): String? {

        RFC5987_REGEX.find(contentDisposition)?.let { match ->
            val encoding = match.groupValues[1].ifBlank { "UTF-8" }
            val encodedName = match.groupValues[3]
            if (encodedName.isNotBlank()) {
                try {
                    return URLDecoder.decode(encodedName.trim().replace("+", "%2B"), encoding)
                } catch (e: UnsupportedEncodingException) {
                    AppLogger.w(TAG, "Unsupported download filename encoding", e)
                } catch (e: IllegalArgumentException) {
                    AppLogger.w(TAG, "Malformed encoded download filename", e)
                }
            }
        }

        QUOTED_FILENAME_REGEX.find(contentDisposition)?.let { match ->
            val name = match.groupValues[1]
            if (name.isNotBlank()) {
                return decodeFileName(name)
            }
        }

        UNQUOTED_FILENAME_REGEX.find(contentDisposition)?.let { match ->
            val name = match.groupValues[1]
            if (name.isNotBlank()) {
                return decodeFileName(name)
            }
        }

        return null
    }

    private fun decodeFileName(name: String): String {
        var decoded = name
        try {

            if (name.contains("%")) {
                decoded = URLDecoder.decode(name, "UTF-8")
            }
        } catch (e: Exception) {

        }

        return decoded.trim().removeSurrounding("\"").removeSurrounding("'")
    }

    private fun parseFileNameFromUrl(url: String): String? {
        try {
            val uri = Uri.parse(url)
            val path = uri.path ?: return null

            val lastSegment = path.substringAfterLast('/')
            if (lastSegment.isBlank()) return null

            if (lastSegment.contains('.') && !lastSegment.startsWith('.')) {
                val decoded = try {
                    URLDecoder.decode(lastSegment, "UTF-8")
                } catch (e: Exception) {
                    lastSegment
                }

                if (decoded.length <= 255 && !decoded.contains('?') && !decoded.contains('&')) {
                    return decoded
                }
            }
        } catch (e: Exception) {

        }
        return null
    }

    private fun ensureExtension(fileName: String, mimeType: String?): String {

        val lastDot = fileName.lastIndexOf('.')
        if (lastDot > 0 && lastDot < fileName.length - 1) {
            val ext = fileName.substring(lastDot + 1).lowercase()

            if (ext.length in 2..5 && ext != "bin") {
                return fileName
            }
        }

        if (!mimeType.isNullOrBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            if (!ext.isNullOrBlank()) {
                val baseName = if (lastDot > 0) fileName.substring(0, lastDot) else fileName
                return "$baseName.$ext"
            }
        }

        return fileName
    }

    fun handleDownload(
        context: Context,
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        referrer: String? = null,
        showEnhancedNotification: Boolean = true,
        saveToGallery: Boolean = true,
        onBlobDownload: ((blobUrl: String, filename: String) -> Unit)? = null,
        downloadLocationMode: DownloadLocationMode = DownloadLocationMode.SYSTEM_DOWNLOAD,
        customDownloadDirUri: String = "",
        albumName: String = "",
        openDownloadedApks: Boolean = false
    ) {
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            if (onBlobDownload != null) {
                Toast.makeText(context, Strings.blobDownloadProcessing, Toast.LENGTH_SHORT).show()
                onBlobDownload(url, parseFileName(url, contentDisposition, mimeType))
            } else {
                Toast.makeText(context, Strings.blobDownloadFailed, Toast.LENGTH_SHORT).show()
            }
            return
        }

        val safeUrl = sanitizeDownloadUrl(url)
        if (safeUrl.isEmpty()) {
            Toast.makeText(context, Strings.downloadFailed, Toast.LENGTH_SHORT).show()
            return
        }

        val fileName = parseFileName(safeUrl, contentDisposition, mimeType)
        val initialMime = DownloadArtifact.resolvedMimeType(fileName, mimeType.ifBlank {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
                ?: "application/octet-stream"
        })
        val handoff = ApkDownloadHandoff.capture(context, openDownloadedApks)
        val download = HttpDownload(safeUrl, userAgent, referrer, fileName, initialMime, handoff)
        val appContext = context.applicationContext
        val mode = downloadLocationMode
        if (mode == DownloadLocationMode.ASK) {
            downloadInApp(context, download, mode, customDownloadDirUri)
            return
        }

        val gallery = mode == DownloadLocationMode.SYSTEM_DOWNLOAD &&
            saveToGallery && MediaSaver.isMediaFile(mimeType, fileName)
        val cookie = CookieManager.getInstance().getCookie(safeUrl)
        val network = appContext.getSystemService(ConnectivityManager::class.java)
        val capabilities = network?.getNetworkCapabilities(network.activeNetwork)
        val unvalidatedNetwork = capabilities != null &&
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val canSaveDirectly = mode != DownloadLocationMode.SYSTEM_DOWNLOAD ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(appContext, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        val adaptiveHttps = canSaveDirectly && Uri.parse(safeUrl).scheme.equals("https", ignoreCase = true)

        if (adaptiveHttps || gallery || mode == DownloadLocationMode.CUSTOM ||
            DocumentDownloadPolicy.isLoopbackUrl(safeUrl) || unvalidatedNetwork ||
            !cookie.isNullOrBlank() || WebDownloadReferrer.containsPageDetails(referrer)
        ) {
            downloadInApp(context, download, mode, customDownloadDirUri, gallery = gallery, albumName = albumName)
            return
        }

        val id = try {
            val request = DownloadManager.Request(Uri.parse(safeUrl)).apply {
                if (userAgent.isNotBlank()) addRequestHeader("User-Agent", userAgent)
                referrer?.let { addRequestHeader("Referer", it) }
                setNotificationVisibility(
                    if (showEnhancedNotification && canHideDownloadManagerNotification(appContext)) {
                        DownloadManager.Request.VISIBILITY_HIDDEN
                    } else {
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    }
                )
                setTitle(fileName)
                setDescription(Strings.downloadingNotificationText)
                if (mode == DownloadLocationMode.APP_PRIVATE) {
                    setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, fileName)
                } else {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                if (initialMime != "application/octet-stream") setMimeType(initialMime)
            }
            appContext.getSystemService(DownloadManager::class.java).enqueue(request)
        } catch (e: RuntimeException) {
            AppLogger.w(TAG, "System download could not be enqueued", e)
            downloadInApp(context, download, mode, customDownloadDirUri)
            return
        }

        if (showEnhancedNotification || handoff != null) {
            DownloadNotificationManager.getInstance(appContext).trackDownload(id, fileName, initialMime, handoff)
        }
        Toast.makeText(context, Strings.startDownload.replace("%s", fileName), Toast.LENGTH_SHORT).show()
    }

    private fun canHideDownloadManagerNotification(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, "android.permission.DOWNLOAD_WITHOUT_NOTIFICATION") ==
            PackageManager.PERMISSION_GRANTED

    private data class HttpDownload(
        val url: String,
        val userAgent: String,
        val referrer: String?,
        val fileName: String,
        val mimeType: String,
        val handoff: ApkDownloadHandoff?
    )

    private fun downloadInApp(
        context: Context,
        download: HttpDownload,
        mode: DownloadLocationMode,
        customDir: String,
        gallery: Boolean = false,
        albumName: String = ""
    ) {
        val app = context.applicationContext
        val notifications = DownloadNotificationManager.getInstance(app)
        val owner = DownloadSavePrompter.owner(context)
        val storage = DownloadStorage(context, mode, customDir, albumName)
        val notificationId = notifications.showIndeterminateProgress(download.fileName)
        downloadScope.launch {
            try {
                val chosen = if (mode == DownloadLocationMode.ASK) {
                    val choice = DownloadSavePrompter.choose(owner.get() ?: app, download.fileName, download.mimeType)
                    if (choice !is SaveChoice.Document) {
                        storage.report(null, download.fileName, download.mimeType, notificationId, download.handoff)
                        return@launch
                    }
                    choice.uri
                } else null
                val transfer = WebDownloadTransfer(
                    cookieFor = { CookieManager.getInstance().getCookie(it.toString()) },
                    statusError = Strings::httpErrorCode,
                    transferError = Strings.downloadFailed,
                    log = { AppLogger.d(TAG, "Download $notificationId $it") }
                )
                var mime = download.mimeType
                val saved = transfer.open(download.url, download.userAgent, download.referrer).use { input ->
                    val serverMime = input.mime
                    if (mime == "application/octet-stream" && serverMime.isNotBlank()) mime = serverMime
                    val apk = DownloadArtifact.isApk(download.fileName, mime)
                    if (apk && serverMime.equals("text/html", ignoreCase = true)) throw IOException(Strings.downloadFailed)
                    val checked = if (apk) DownloadArtifact.requireContent(input, Strings.notifDownloadEmptyResponse) else input
                    val source = DownloadProgressInput(checked, input.totalBytes) { bytes ->
                        notifications.updateTransferProgress(notificationId, download.fileName, bytes, input.totalBytes)
                    }
                    storage.save(download.fileName, mime, gallery, chosen, replayable = false) { source }
                }
                storage.report(saved, download.fileName, mime, notificationId, download.handoff)
            } catch (e: Exception) {
                val reason = e.message ?: Strings.unknownError
                AppLogger.w(TAG, "In-app download failed", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, Strings.saveFailedWithReason.replace("%s", reason), Toast.LENGTH_SHORT).show()
                    notifications.showSaveFailed(download.fileName, reason, notificationId)
                }
            }
        }
    }

    private class DownloadProgressInput(
        input: InputStream,
        private val totalBytes: Long,
        private val report: (Long) -> Unit
    ) : FilterInputStream(input) {
        private var bytes = 0L
        private var lastUpdate = 0L

        override fun read(): Int = super.read().also { onRead(if (it < 0) -1 else 1) }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, length).also(::onRead)

        private fun onRead(count: Int) {
            if (count <= 0) return
            bytes += count
            val now = SystemClock.elapsedRealtime()
            if (now - lastUpdate >= 500 || bytes == totalBytes) {
                lastUpdate = now
                report(bytes)
            }
        }
    }

    fun openInBrowser(context: Context, url: String) {
        try {
            context.openUrl(url)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Operation failed", e)
            Toast.makeText(context, Strings.cannotOpenBrowser, Toast.LENGTH_SHORT).show()
        }
    }

    private fun sanitizeDownloadUrl(rawUrl: String): String {
        val normalized = normalizeExternalIntentUrl(rawUrl)
        if (normalized.isEmpty()) return ""
        return if (isAllowedUrlScheme(normalized, DOWNLOAD_ALLOWED_SCHEMES)) normalized else ""
    }

    fun guessExtension(url: String, mimeType: String?): String {

        mimeType?.let {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(it)
            if (!ext.isNullOrBlank()) return ".$ext"
        }

        val path = Uri.parse(url).path ?: return ""
        val lastDot = path.lastIndexOf('.')
        if (lastDot >= 0 && lastDot < path.length - 1) {
            val ext = path.substring(lastDot)
            if (ext.length <= 5) return ext
        }

        return ""
    }
}
