package com.webtoapp.ui.shell

import com.webtoapp.core.share.SharedContentInbox
import com.webtoapp.core.share.SharedItem
import com.webtoapp.core.webview.FileChooserLifetime
import com.webtoapp.data.model.ShareDeliveryMode
import com.webtoapp.data.model.asDownloadLocation
import com.webtoapp.data.model.DownloadLocationMode
import com.webtoapp.core.shell.WebViewShellConfig
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.webview.mimeTypeForFileExtension
import com.webtoapp.util.DownloadHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val KEY_PENDING_CAMERA_PHOTO = "wta_pending_camera_photo"

class ShellPermissionDelegate(
    private val activity: AppCompatActivity,
    private val webSettings: () -> WebViewShellConfig?
) {

    private val capturePermission = com.webtoapp.core.webview.CapturePermissionBridge()
    private var pendingGeolocationOrigin: String? = null
    private var pendingGeolocationCallback: GeolocationPermissions.Callback? = null
    private val pendingLocationAccessCallbacks = mutableListOf<(Boolean) -> Unit>()

    private val pendingDownloads = ArrayDeque<() -> Unit>()

    private var cameraPhotoUri: Uri? = null

    private var pendingFilePathCallback: android.webkit.ValueCallback<Array<Uri>>? = null

    fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_PENDING_CAMERA_PHOTO, cameraPhotoUri?.toString())
    }

    fun onRestoreInstanceState(state: Bundle?) {
        val uri = state?.getString(KEY_PENDING_CAMERA_PHOTO)?.let(Uri::parse) ?: return
        if (FileChooserLifetime.isOpen()) {
            FileChooserLifetime.holdCamera(uri)
            cameraPhotoUri = uri
            return
        }
        com.webtoapp.core.webview.CameraCaptureIntents.revokeOutput(activity, uri)
        runCatching { activity.contentResolver.delete(uri, null, null) }
    }

    private val fileChooserActivityLauncher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val photoUri = cameraPhotoUri
            ?: FileChooserLifetime.cameraUri()
        val callback = pendingFilePathCallback
            ?: FileChooserLifetime.callback()
        try {
            if (callback == null) {
                AppLogger.w("ShellPermission", "fileChooserActivityLauncher: no pending callback")
                return@registerForActivityResult
            }

            if (result.resultCode == android.app.Activity.RESULT_OK) {
                val resultUris = mutableListOf<Uri>()

                val data = result.data
                if (data == null || (data.data == null && data.clipData == null)) {

                    photoUri?.let { resultUris.add(it) }
                } else {

                    data.data?.let { uri -> resultUris.add(uri) }
                    data.clipData?.let { clipData ->
                        for (i in 0 until clipData.itemCount) {
                            clipData.getItemAt(i).uri?.let { resultUris.add(it) }
                        }
                    }
                }

                AppLogger.d("ShellPermission", "File chooser result: ${resultUris.size} files")
                callback.onReceiveValue(resultUris.toTypedArray())
            } else {

                AppLogger.d("ShellPermission", "File chooser cancelled")
                callback.onReceiveValue(null)
            }
        } catch (e: Exception) {
            AppLogger.e("ShellPermission", "File chooser result failed", e)
            try {
                callback?.onReceiveValue(null)
            } catch (deliverError: Exception) {
                AppLogger.w("ShellPermission", "file chooser callback failed: ${deliverError.message}")
            }
        } finally {
            com.webtoapp.core.webview.CameraCaptureIntents.revokeOutput(activity, photoUri)
            pendingFilePathCallback = null
            cameraPhotoUri = null
            FileChooserLifetime.markClosed()
        }
    }

    private var pendingFileChooserParams: WebChromeClient.FileChooserParams? = null
    private val cameraForFileChooserPermLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->

        launchFileChooserIntent(pendingFileChooserParams)
        pendingFileChooserParams = null
    }

    fun handleFileChooser(
        filePathCallback: android.webkit.ValueCallback<Array<Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?
    ): Boolean {

        pendingFilePathCallback?.onReceiveValue(null)
        pendingFilePathCallback = filePathCallback
        FileChooserLifetime.holdCallback(filePathCallback)

        if (filePathCallback == null) return false

        if (tryUseSharedContent(fileChooserParams)) return true

        continueWithSystemPicker(fileChooserParams)

        return true
    }

    private fun continueWithSystemPicker(fileChooserParams: WebChromeClient.FileChooserParams?) {
        FileChooserLifetime.markOpen()
        val needsCamera = isCameraRequired(fileChooserParams)
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            activity, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (needsCamera && !hasCameraPermission) {
            pendingFileChooserParams = fileChooserParams
            try {
                cameraForFileChooserPermLauncher.launch(Manifest.permission.CAMERA)
            } catch (e: Exception) {
                AppLogger.e("ShellPermission", "Camera permission request failed", e)
                pendingFileChooserParams = null
                launchFileChooserIntent(fileChooserParams)
            }
        } else {
            launchFileChooserIntent(fileChooserParams)
        }
    }

    private fun tryUseSharedContent(fileChooserParams: WebChromeClient.FileChooserParams?): Boolean {
        val callback = pendingFilePathCallback ?: return false
        val wv = webSettings() ?: return false
        if (!wv.receiveShareImages && !wv.receiveShareText && !wv.openWithEnabled) return false
        if (wv.shareDeliveryMode == ShareDeliveryMode.JS_EVENT.name) return false
        if (fileChooserParams?.isCaptureEnabled == true) return false
        val mode = fileChooserParams?.mode
        if (mode != null && mode != WebChromeClient.FileChooserParams.MODE_OPEN &&
            mode != WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) return false
        activity.lifecycleScope.launch {
            val item = try {
                SharedContentInbox.findForFileChooser(
                    activity, fileChooserParams?.acceptTypes?.filterNotNull(),
                    allowText = wv.receiveShareText, allowImages = wv.receiveShareImages, allowFiles = wv.openWithEnabled
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("ShellPermission", "Cannot read shared content", e)
                null
            }
            if (pendingFilePathCallback !== callback) return@launch
            if (item == null) {
                continueWithSystemPicker(fileChooserParams)
            } else if (!wv.sharePromptBeforeUse) {
                answerWithSharedContent(item, fileChooserParams)
            } else {
                androidx.appcompat.app.AlertDialog.Builder(activity)
                    .setTitle(Strings.shareReceivedPickTitle)
                    .setMessage(if (item.name.isBlank()) Strings.shareReceivedPickMessage
                        else Strings.shareReceivedPickMessageNamed(item.name))
                    .setPositiveButton(Strings.shareReceivedPickUse) { _, _ ->
                        if (pendingFilePathCallback === callback) answerWithSharedContent(item, fileChooserParams)
                    }
                    .setNegativeButton(Strings.shareReceivedPickChoose) { _, _ ->
                        if (pendingFilePathCallback === callback) continueWithSystemPicker(fileChooserParams)
                    }
                    .setOnCancelListener {
                        if (pendingFilePathCallback === callback) {
                            pendingFilePathCallback = null
                            FileChooserLifetime.markClosed()
                            callback.onReceiveValue(null)
                        }
                    }
                    .show()
            }
        }
        return true
    }

    private fun answerWithSharedContent(item: SharedItem, params: WebChromeClient.FileChooserParams?) {
        val callback = pendingFilePathCallback ?: return
        activity.lifecycleScope.launch {
            val uri = try {
                SharedContentInbox.claimForUpload(activity, item.id)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("ShellPermission", "Cannot prepare shared upload", e)
                null
            }
            if (pendingFilePathCallback !== callback) return@launch
            if (uri == null) {
                continueWithSystemPicker(params)
                return@launch
            }
            pendingFilePathCallback = null
            cameraPhotoUri = null
            FileChooserLifetime.markClosed()
            callback.onReceiveValue(arrayOf(uri))
        }
    }

    private fun isCameraRequired(params: WebChromeClient.FileChooserParams?): Boolean {
        if (params == null) return false

        if (params.isCaptureEnabled) return true

        val acceptTypes = params.acceptTypes
        if (acceptTypes == null || acceptTypes.isEmpty() || (acceptTypes.size == 1 && acceptTypes[0].isNullOrBlank())) {

            return true
        }

        for (type in acceptTypes) {
            if (type.isNullOrBlank()) continue
            val lower = type.lowercase()

            if (lower.startsWith("image/") || lower.startsWith("video/")) return true

            if (lower in setOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".heif",
                    ".bmp", ".svg", ".mp4", ".mov", ".avi", ".mkv", ".webm", ".3gp")) return true
        }

        return false
    }

    private fun launchFileChooserIntent(params: WebChromeClient.FileChooserParams?) {
        try {
            val hasCameraPermission = ContextCompat.checkSelfPermission(
                activity, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

            if (params?.isCaptureEnabled == true && hasCameraPermission) {
                val acceptTypes = params.acceptTypes ?: arrayOf("image/*")
                val isVideo = acceptTypes.any {
                    it?.lowercase()?.startsWith("video/") == true
                }
                val captureAction = if (isVideo) MediaStore.ACTION_VIDEO_CAPTURE else MediaStore.ACTION_IMAGE_CAPTURE
                val captureIntent = Intent(captureAction)
                if (captureAction == MediaStore.ACTION_IMAGE_CAPTURE) {
                    try {
                        val photoFile = createImageFile()
                        val output = FileProvider.getUriForFile(
                            activity,
                            "${activity.packageName}.fileprovider",
                            photoFile
                        )
                        cameraPhotoUri = output
                        FileChooserLifetime.holdCamera(output)
                        com.webtoapp.core.webview.CameraCaptureIntents.attachOutput(
                            activity, captureIntent, output
                        )
                    } catch (e: Exception) {
                        AppLogger.e("ShellPermission", "Camera capture file creation failed", e)
                        cameraPhotoUri = null
                    }
                }
                if (captureIntent.resolveActivity(activity.packageManager) != null) {
                    try {
                        fileChooserActivityLauncher.launch(captureIntent)
                        AppLogger.d("ShellPermission", "Direct camera capture launched: action=$captureAction")
                        return
                    } catch (e: Exception) {
                        AppLogger.e("ShellPermission", "Direct camera capture failed", e)
                    }
                }
            }

            val extraIntents = mutableListOf<Intent>()

            if (hasCameraPermission) {
                try {
                    com.webtoapp.core.webview.CameraCaptureIntents.revokeOutput(activity, cameraPhotoUri)
                    val photoFile = createImageFile()
                    val output = FileProvider.getUriForFile(
                        activity,
                        "${activity.packageName}.fileprovider",
                        photoFile
                    )
                    cameraPhotoUri = output
                    FileChooserLifetime.holdCamera(output)

                    val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        com.webtoapp.core.webview.CameraCaptureIntents.attachOutput(
                            activity, this, output
                        )
                    }

                    if (cameraIntent.resolveActivity(activity.packageManager) != null) {
                        extraIntents.add(cameraIntent)
                    }

                    val videoIntent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
                    if (videoIntent.resolveActivity(activity.packageManager) != null) {
                        extraIntents.add(videoIntent)
                    }
                } catch (e: Exception) {
                    AppLogger.e("ShellPermission", "Camera intent creation failed", e)
                }
            }

            val rawAcceptTypes = params?.acceptTypes ?: arrayOf("*/*")

            val resolvedMimeTypes = rawAcceptTypes
                .filter { !it.isNullOrBlank() }
                .map { type ->
                    if (type.startsWith(".")) {

                        extensionToMimeType(type.lowercase())
                    } else {
                        type
                    }
                }
                .distinct()

            val mimeType = when {
                resolvedMimeTypes.isEmpty() -> "*/*"
                resolvedMimeTypes.size == 1 -> resolvedMimeTypes[0]
                else -> "*/*"
            }

            val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mimeType

                if (params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }

                if (resolvedMimeTypes.size > 1) {
                    putExtra(Intent.EXTRA_MIME_TYPES, resolvedMimeTypes.toTypedArray())
                    type = "*/*"
                }
            }

            val chooserIntent = Intent.createChooser(contentIntent, null).apply {
                if (extraIntents.isNotEmpty()) {
                    putExtra(Intent.EXTRA_INITIAL_INTENTS, extraIntents.toTypedArray())
                }
            }

            fileChooserActivityLauncher.launch(chooserIntent)
            AppLogger.d("ShellPermission", "File chooser launched: mimeType=$mimeType, camera=${extraIntents.isNotEmpty()}")

        } catch (e: Exception) {
            AppLogger.e("ShellPermission", "Failed to launch file chooser", e)
            pendingFilePathCallback?.onReceiveValue(null)
            pendingFilePathCallback = null
            FileChooserLifetime.markClosed()
        }
    }

    private fun createImageFile(): File {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val imageDir = File(activity.cacheDir, "camera_photos").apply { mkdirs() }
        return File.createTempFile("IMG_${timestamp}_", ".jpg", imageDir)
    }

    private fun extensionToMimeType(ext: String): String = mimeTypeForFileExtension(ext)

    private val storagePermissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val downloads = pendingDownloads.toList()
        pendingDownloads.clear()
        if (permissions[Manifest.permission.WRITE_EXTERNAL_STORAGE] == true) {
            downloads.forEach { it() }
        } else {
            Toast.makeText(activity, Strings.storagePermissionRequired, Toast.LENGTH_SHORT).show()
        }
    }

    private val permissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        FileChooserLifetime.endPermissionDialog()
        AppLogger.d("ShellActivity", "Permission result received: $permissions")
        val allGranted = permissions.isNotEmpty() && permissions.values.all { it }
        AppLogger.d("ShellActivity", "All permissions granted: $allGranted")
        if (capturePermission.onRuntimeResult(allGranted)) {
            AppLogger.d("ShellActivity", "Capture request died during the dialog; reloading")
            reloadAfterCaptureGrant()
        }
    }

    fun onCapturePermissionCanceled(request: PermissionRequest) {
        capturePermission.onCanceled(request)
    }

    private fun reloadAfterCaptureGrant() {
        val reload = { (activity as? ShellActivity)?.reloadForCapturePermission() }
        val decor = try {
            activity.window.decorView
        } catch (e: Exception) {
            null
        }
        if (decor != null) decor.post { reload() } else reload()
    }

    private var pendingAndroidPermissionsCallback: ((Boolean) -> Unit)? = null

    private val androidPermissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        FileChooserLifetime.endPermissionDialog()
        val allGranted = permissions.values.all { it }
        AppLogger.d("ShellActivity", "Android permissions (engine) result: $permissions allGranted=$allGranted")
        val callback = pendingAndroidPermissionsCallback
        pendingAndroidPermissionsCallback = null
        callback?.invoke(allGranted)
    }

    fun requestAndroidPermissions(permissions: Array<String>, onResult: (Boolean) -> Unit) {
        val notGranted = permissions.filter {
            ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (notGranted.isEmpty()) {
            onResult(true)
            return
        }
        val previous = pendingAndroidPermissionsCallback
        if (previous != null) {
            pendingAndroidPermissionsCallback = { granted ->
                previous(granted)
                onResult(granted)
            }
            return
        }
        pendingAndroidPermissionsCallback = onResult
        val launched = FileChooserLifetime.runPermissionDialog {
            androidPermissionLauncher.launch(notGranted.toTypedArray())
        }
        if (!launched) {
            pendingAndroidPermissionsCallback = null
            onResult(false)
        }
    }

    private val locationPermissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        if (pendingLocationAccessCallbacks.isNotEmpty()) {
            if (granted && isSystemLocationEnabled()) settleLocationAccess(true)
            else if (granted) showLocationSettingsDialog()
            else settleLocationAccess(false)
            return@registerForActivityResult
        }
        if (granted && pendingGeolocationOrigin != null) {
            GeolocationPermissionsSingleton.addAllowedOrigin(pendingGeolocationOrigin!!)
            if (isSystemLocationEnabled()) {
                pendingGeolocationCallback?.invoke(pendingGeolocationOrigin, true, false)
                pendingGeolocationOrigin = null
                pendingGeolocationCallback = null
            } else {
                showLocationSettingsDialog()
            }
        } else {
            pendingGeolocationCallback?.invoke(pendingGeolocationOrigin, granted, false)
            pendingGeolocationOrigin = null
            pendingGeolocationCallback = null
        }
    }

    private val locationSettingsLauncher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (pendingLocationAccessCallbacks.isNotEmpty()) {
            settleLocationAccess(isSystemLocationEnabled())
            return@registerForActivityResult
        }
        val origin = pendingGeolocationOrigin
        val cb = pendingGeolocationCallback
        if (origin != null && cb != null && isSystemLocationEnabled()) {
            cb.invoke(origin, true, false)
        } else {
            cb?.invoke(origin, false, false)
        }
        pendingGeolocationOrigin = null
        pendingGeolocationCallback = null
    }

    private fun isSystemLocationEnabled(): Boolean {
        val lm = activity.getSystemService(android.content.Context.LOCATION_SERVICE)
            as? android.location.LocationManager ?: return false
        return lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
    }

    private fun showLocationSettingsDialog() {
        androidx.appcompat.app.AlertDialog.Builder(activity)
            .setTitle(Strings.geolocationLocationOffTitle)
            .setMessage(Strings.geolocationLocationOffMessage)
            .setPositiveButton(Strings.geolocationLocationOffOpenSettings) { _, _ ->
                try {
                    locationSettingsLauncher.launch(
                        android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                } catch (e: Exception) {
                    AppLogger.w("ShellPermission", "location settings intent failed: ${e.message}")
                    settleLocationAccess(false)
                    pendingGeolocationCallback?.invoke(pendingGeolocationOrigin, false, false)
                    pendingGeolocationOrigin = null
                    pendingGeolocationCallback = null
                }
            }
            .setNegativeButton(Strings.geolocationLocationOffCancel) { _, _ ->
                settleLocationAccess(false)
                pendingGeolocationCallback?.invoke(pendingGeolocationOrigin, false, false)
                pendingGeolocationOrigin = null
                pendingGeolocationCallback = null
            }
            .setCancelable(false)
            .show()
    }

    fun requestLocationAccess(accuracy: String, onResult: (Boolean) -> Unit) {
        val perms = if (accuracy.equals("FINE", ignoreCase = true)) {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        } else {
            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        val notGranted = perms.filter {
            ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (notGranted.isEmpty()) {
            if (isSystemLocationEnabled()) {
                onResult(true)
            } else {
                pendingLocationAccessCallbacks.add(onResult)
                showLocationSettingsDialog()
            }
            return
        }
        pendingLocationAccessCallbacks.add(onResult)
        locationPermissionLauncher.launch(notGranted.toTypedArray())
    }

    private fun settleLocationAccess(granted: Boolean) {
        val callbacks = pendingLocationAccessCallbacks.toList()
        pendingLocationAccessCallbacks.clear()
        callbacks.forEach { it(granted) }
    }

    fun handlePermissionRequest(request: PermissionRequest) {
        val resources = request.resources
        val androidPermissions = mutableListOf<String>()

        AppLogger.d("ShellActivity", "handlePermissionRequest called, resources: ${resources.joinToString()}")

        resources.forEach { resource ->
            AppLogger.d("ShellActivity", "Processing resource: $resource")
            when (resource) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                    androidPermissions.add(Manifest.permission.CAMERA)
                    AppLogger.d("ShellActivity", "Added CAMERA permission request")
                }
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {

                    androidPermissions.add(Manifest.permission.RECORD_AUDIO)
                    AppLogger.d("ShellActivity", "Added RECORD_AUDIO permission request (MODIFY_AUDIO_SETTINGS is normal, auto-granted)")
                }
                PermissionRequest.RESOURCE_MIDI_SYSEX -> {

                    AppLogger.d("ShellActivity", "MIDI_SYSEX resource, no Android permission needed")
                }
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> {

                    AppLogger.d("ShellActivity", "PROTECTED_MEDIA_ID resource, no Android permission needed")
                }
                else -> {
                    AppLogger.d("ShellActivity", "Unknown resource: $resource, will grant directly")
                }
            }
        }

        val uniquePermissions = androidPermissions.distinct()

        AppLogger.d("ShellActivity", "Android permissions to request: ${uniquePermissions.joinToString()}")

        if (uniquePermissions.isEmpty()) {

            AppLogger.d("ShellActivity", "No Android permissions needed, granting WebView request directly")
            com.webtoapp.core.webview.WebPermissionRequests.settle(request, true)
            return
        }

        val notGranted = uniquePermissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(
                activity, it
            ) != PackageManager.PERMISSION_GRANTED
        }

        if (notGranted.isEmpty()) {

            AppLogger.d("ShellActivity", "All permissions already granted, granting WebView request directly")
            com.webtoapp.core.webview.WebPermissionRequests.settle(request, true)
        } else {

            AppLogger.d("ShellActivity", "Requesting Android permissions: ${notGranted.joinToString()}")
            capturePermission.remember(request)
            val launched = FileChooserLifetime.runPermissionDialog {
                permissionLauncher.launch(notGranted.toTypedArray())
            }
            if (!launched) {
                capturePermission.clear()
                com.webtoapp.core.webview.WebPermissionRequests.settle(request, false)
            }
        }
    }

    fun handleGeolocationPermission(
        origin: String?,
        callback: GeolocationPermissions.Callback?,
        policy: String = "ALWAYS_ASK",
        accuracy: String = "COARSE"
    ) {
        when (policy.uppercase()) {
            "DENY_ALL" -> {
                AppLogger.d("ShellActivity", "Geolocation denied by policy DENY_ALL for origin: $origin")
                callback?.invoke(origin, false, false)
                return
            }
            "REMEMBER_PER_HOST" -> {
                val remembered = GeolocationPermissionsSingleton.getAllowedOrigins()
                val isAllowed = remembered.any { origin != null && it == origin }
                if (isAllowed) {
                    callback?.invoke(origin, true, false)
                    return
                }
            }
        }

        pendingGeolocationOrigin = origin
        pendingGeolocationCallback = callback
        val perms = if (accuracy.equals("FINE", ignoreCase = true)) {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        } else {
            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        locationPermissionLauncher.launch(perms)
    }

    fun handleDownloadWithPermission(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        referrer: String?,
        webView: android.webkit.WebView?
    ) {

        val onBlobDownload: ((String, String) -> Unit) = { blobUrl, filename ->
            val safeBlobUrl = org.json.JSONObject.quote(blobUrl)
            val safeFilename = org.json.JSONObject.quote(filename)

            webView?.evaluateJavascript("""
                (function() {
                    try {
                        const blobUrl = $safeBlobUrl;
                        let filename = $safeFilename;
                        const LARGE_FILE_THRESHOLD = 10 * 1024 * 1024;
                        const CHUNK_SIZE = 512 * 1024;

                        if (window.__wtaBlobNameMap) {
                            var cachedName = window.__wtaBlobNameMap.get(blobUrl);
                            if (cachedName) filename = cachedName;
                        }

                        function uint8ToBase64(u8) {
                            const S = 8192; const p = [];
                            for (let i = 0; i < u8.length; i += S) p.push(String.fromCharCode.apply(null, u8.subarray(i, i + S)));
                            return btoa(p.join(''));
                        }

                        function processChunked(blob, fname) {
                            const mimeType = blob.type || 'application/octet-stream';
                            if (!window.AndroidDownload || !window.AndroidDownload.startChunkedDownload) {
                                processSmall(blob, fname); return;
                            }
                            const did = window.AndroidDownload.startChunkedDownload(fname, mimeType, blob.size);
                            let off = 0, ci = 0; const tc = Math.ceil(blob.size / CHUNK_SIZE);
                            function next() {
                                if (off >= blob.size) { window.AndroidDownload.finishChunkedDownload(did); return; }
                                blob.slice(off, off + CHUNK_SIZE).arrayBuffer().then(function(ab) {
                                    window.AndroidDownload.appendChunk(did, uint8ToBase64(new Uint8Array(ab)), ci, tc);
                                    off += CHUNK_SIZE; ci++;
                                    setTimeout(next, 0);
                                });
                            }
                            next();
                        }

                        function processSmall(blob, fname) {
                            const reader = new FileReader();
                            reader.onloadend = function() {
                                const base64Data = reader.result.split(',')[1];
                                const mimeType = blob.type || 'application/octet-stream';
                                if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                                    window.AndroidDownload.saveBase64File(base64Data, fname, mimeType);
                                }
                            };
                            reader.readAsDataURL(blob);
                        }

                        if (blobUrl.startsWith('data:')) {
                            const parts = blobUrl.split(',');
                            const meta = parts[0];
                            const base64Data = parts[1];
                            const mimeMatch = meta.match(/data:([^;]+)/);
                            const mimeType = mimeMatch ? mimeMatch[1] : 'application/octet-stream';
                            if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                                window.AndroidDownload.saveBase64File(base64Data, filename, mimeType);
                            }
                        } else if (blobUrl.startsWith('blob:')) {
                            const cachedBlob = window.__wtaBlobMap && window.__wtaBlobMap.get(blobUrl);
                            function dispatch(blob) {
                                if (blob.size > LARGE_FILE_THRESHOLD) {
                                    processChunked(blob, filename);
                                } else {
                                    processSmall(blob, filename);
                                }
                            }
                            function reportFailure(err) {
                                console.error('[DownloadHelper] Blob fetch failed:', err);
                                if (window.AndroidDownload && window.AndroidDownload.showToast) {
                                    window.AndroidDownload.showToast('${Strings.downloadFailedPrefix}' + (err && err.message ? err.message : 'blob unavailable'));
                                }
                            }
                            if (cachedBlob) {
                                dispatch(cachedBlob);
                            } else if (window.__wtaResolveBlob) {
                                window.__wtaResolveBlob(blobUrl)
                                    .then(function(blob) {
                                        if (blob) dispatch(blob);
                                        else reportFailure(new Error('blob not resolvable'));
                                    })
                                    .catch(reportFailure);
                            } else {
                                fetch(blobUrl)
                                    .then(function(r) { return r.blob(); })
                                    .then(dispatch)
                                    .catch(reportFailure);
                            }
                        }
                    } catch(e) {
                        console.error('[DownloadHelper] Error:', e);
                    }
                })();
            """.trimIndent(), null)
        }

        val settings = webSettings()?.takeIf { it.downloadEnabled } ?: return
        val downloadLocationMode = settings.downloadLocationMode.asDownloadLocation()
        val customDownloadDirUri = settings.customDownloadDirUri
        val requiresLegacyAccess = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            (downloadLocationMode == DownloadLocationMode.SYSTEM_DOWNLOAD ||
                (downloadLocationMode == DownloadLocationMode.CUSTOM && customDownloadDirUri.startsWith("/")))
        val save: () -> Unit = {
            DownloadHelper.handleDownload(
                context = activity,
                url = url,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                mimeType = mimeType,
                referrer = referrer,
                onBlobDownload = onBlobDownload,
                downloadLocationMode = downloadLocationMode,
                customDownloadDirUri = customDownloadDirUri,
                albumName = settings.mediaAlbumName,
                openDownloadedApks = settings.openDownloadedApks
            )
        }
        if (!requiresLegacyAccess || ContextCompat.checkSelfPermission(
                activity, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            save()
        } else {
            pendingDownloads.addLast(save)
            if (pendingDownloads.size == 1) {
                storagePermissionLauncher.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
            }
        }
    }
}

internal object GeolocationPermissionsSingleton {
    private val allowedOrigins = mutableSetOf<String>()

    fun getAllowedOrigins(): Set<String> = synchronized(allowedOrigins) { allowedOrigins.toSet() }

    fun addAllowedOrigin(origin: String) {
        synchronized(allowedOrigins) { allowedOrigins.add(origin) }
    }

    fun clear() {
        synchronized(allowedOrigins) { allowedOrigins.clear() }
    }
}
