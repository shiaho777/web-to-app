package com.webtoapp.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.MultiWebSiteArtwork
import com.webtoapp.ui.design.*
import com.webtoapp.util.FaviconFetcher
import com.webtoapp.util.WebsiteIcons
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File

internal fun MultiWebSite.canFetchIcon() =
    type == "URL" && appType == "WEB" && WebsiteIcons.pageUrl(url) != null

internal fun MultiWebSite.needsIcon() = enabled && artwork?.icon == null && faviconUrl.isBlank() &&
    iconEmoji.isBlank() && canFetchIcon()

internal fun MultiWebSite.withFetchedIcon(request: MultiWebSite, picture: MultiWebPicture): MultiWebSite {
    if (id != request.id || url != request.url || !needsIcon()) return this
    return copy(artwork = (artwork ?: MultiWebSiteArtwork()).copy(icon = picture))
}

internal class SiteIconRequests(
    private val scope: CoroutineScope,
    private val load: suspend (String) -> MultiWebPicture?,
    private val applyIcon: (MultiWebSite, MultiWebPicture) -> Unit
) {
    private val permits = Semaphore(3)
    private val locks = mutableMapOf<String, Mutex>()
    private val cache = mutableMapOf<String, MultiWebPicture>()
    private val pending = mutableStateMapOf<String, Job>()
    private val failures = mutableStateMapOf<String, String>()
    val remaining get() = pending.size

    suspend fun fetch(url: String, refresh: Boolean = false): MultiWebPicture? =
        locks.getOrPut(url) { Mutex() }.withLock {
            if (!refresh) cache[url]?.let { return it }
            permits.withPermit { load(url) }?.also { cache[url] = it }
        }

    fun fetching(site: MultiWebSite) = site.id in pending

    fun failed(site: MultiWebSite) = failures[site.id] == site.url && site.needsIcon()

    fun cancel(id: String) {
        pending.remove(id)?.cancel()
        failures.remove(id)
    }

    fun stop() = pending.keys.toList().forEach(::cancel)

    fun request(site: MultiWebSite) {
        if (!site.needsIcon() || site.id in pending) return
        failures.remove(site.id)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = fetch(site.url)
                ensureActive()
                if (result != null) applyIcon(site, result) else failures[site.id] = site.url
            } finally {
                if (pending[site.id] === coroutineContext.job) pending.remove(site.id)
            }
        }
        pending[site.id] = job
        job.start()
    }
}

@Composable
internal fun rememberSiteIconRequests(context: Context, applyIcon: (MultiWebSite, MultiWebPicture) -> Unit): SiteIconRequests {
    val scope = rememberCoroutineScope()
    val currentApply by rememberUpdatedState(applyIcon)
    val directory = remember(context) { File(context.cacheDir, "multi_web_icons") }
    LaunchedEffect(directory) {
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 86400000L
            directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        }
    }
    return remember(scope, directory) {
        SiteIconRequests(scope, { url ->
            FaviconFetcher.fetch(url, directory)?.let {
                MultiWebPicture(pickedUri = Uri.fromFile(it).toString(), fetched = true)
            }
        }) { site, picture -> currentApply(site, picture) }
    }
}

@Composable
internal fun SiteIconControls(
    automatic: Boolean?,
    onChange: (Boolean) -> Unit,
    sites: List<MultiWebSite>,
    requests: SiteIconRequests
) {
    val missing = remember(sites) { sites.filter { it.needsIcon() } }
    WtaToggleRow(Strings.multiWebAutoIcons, automatic == true, onChange, enabled = automatic != null)
    if (requests.remaining > 0) {
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = requests::stop) {
                Text("${Strings.stop} · ${Strings.multiWebFetchingIcons} (${requests.remaining})")
            }
        }
    } else if (missing.isNotEmpty()) {
        WtaChoiceRow(Strings.multiWebFetchMissing, missing.size.toString(), icon = Icons.Outlined.Download) {
            missing.forEach(requests::request)
        }
    }
}
