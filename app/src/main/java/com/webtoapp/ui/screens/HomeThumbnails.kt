package com.webtoapp.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.stats.WebsiteScreenshotService
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class HomeThumbnailState(
    val path: String?,
    val version: Int = 0,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val onRefresh: (() -> Unit)? = null
)

@Composable
internal fun rememberHomeThumbnails(
    enabled: Boolean,
    context: Context,
    getApp: suspend (Long) -> WebApp?
): HomeThumbnails? {
    if (!enabled) return null
    val scope = rememberCoroutineScope()
    return remember(context, getApp) { HomeThumbnails(scope, context, getApp) }
}

internal class HomeThumbnails(
    private val scope: CoroutineScope,
    private val context: Context,
    private val getApp: suspend (Long) -> WebApp?
) {
    private val service = WebsiteScreenshotService.getInstance(context)
    private val versions = mutableStateMapOf<Pair<Long, Long>, Int>()
    private val loading = mutableStateMapOf<Long, Boolean>()
    private val failures = mutableStateMapOf<Long, Boolean>()
    private val attempted = mutableMapOf<Long, String>()

    @Composable
    fun thumbnail(app: WebAppSummary): HomeThumbnailState? = key(app.id, app.updatedAt, app.appType, app.url) {
        val spec = if (app.appType == AppType.WEB) {
            AppPreviewSpec(captureUrl = app.url.takeIf { it.startsWith("http") })
        } else {
            val resolved by produceState(AppPreviewSpec()) {
                value = withContext(Dispatchers.IO) {
                    getApp(app.id)?.let { resolveAppPreviewSpec(context, it) } ?: AppPreviewSpec()
                }
            }
            resolved
        }
        val captureKey = spec.captureKey
        if (captureKey == null) {
            spec.previewFilePath?.let { HomeThumbnailState(it) }
        } else {
            screenshot(app, spec, captureKey)
        }
    }

    @Composable
    private fun screenshot(app: WebAppSummary, spec: AppPreviewSpec, captureKey: String): HomeThumbnailState {
        val version = versions[app.id to app.updatedAt] ?: 0
        val path by produceState<String?>(null, version, captureKey) {
            value = withContext(Dispatchers.IO) {
                val file = File(service.getScreenshotPath(app.id))
                file.takeIf { it.isFile && (version > 0 || it.lastModified() >= app.updatedAt) }?.absolutePath
            }
            val request = "${app.updatedAt}:$captureKey"
            if (value == null && attempted[app.id] != request && loading[app.id] != true) {
                attempted[app.id] = request
                capture(app, spec)
            }
        }
        return HomeThumbnailState(
            path = path ?: spec.previewFilePath,
            version = version,
            loading = loading[app.id] == true,
            failed = failures[app.id] == true,
            onRefresh = { capture(app, spec) }
        )
    }

    private fun capture(app: WebAppSummary, spec: AppPreviewSpec) {
        val id = app.id
        if (loading[id] == true) return
        loading[id] = true
        failures.remove(id)
        scope.launch {
            try {
                val path = getApp(id)?.let { captureAppThumbnail(context, service, it, spec) }
                if (path == null) {
                    failures[id] = true
                } else {
                    val key = id to app.updatedAt
                    versions[key] = (versions[key] ?: 0) + 1
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures[id] = true
                AppLogger.e("ScreenshotFlow", "Capture failed for $id", e)
            } finally {
                loading.remove(id)
            }
        }
    }
}
