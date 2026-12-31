package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaSearchField
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaScreen
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.Alignment
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebStorage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.scraper.OfflinePackPreviewSite
import com.webtoapp.ui.viewmodel.OfflinePackDraft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OfflinePackPreviewScreen(
    draft: OfflinePackDraft,
    onClose: () -> Unit,
    onSave: () -> Unit
) {
    val site = remember(draft) { OfflinePackPreviewSite(draft.result) }
    val missing by site.missing.collectAsStateWithLifecycle()
    var browser by remember { mutableStateOf<WebView?>(null) }
    var showMissing by remember { mutableStateOf(false) }
    val back = {
        val view = browser
        if (view?.canGoBack() == true) view.goBack() else onClose()
    }
    BackHandler(onBack = back)
    WtaScreen(
        title = Strings.offlinePackPreviewTitle, onBack = back,
        actions = { WtaButton(onSave, Strings.btnSave, Modifier.padding(end = 12.dp), size = WtaButtonSize.Small) }
    ) {
        Column(Modifier.fillMaxSize()) {
            val notice = if (missing.isEmpty()) Strings.offlinePackNoMissingResources
                else Strings.offlinePackMissingResources.format(missing.size)
            WtaSettingRow(
                title = notice,
                icon = if (missing.isEmpty()) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                onClick = if (missing.isEmpty()) null else ({ showMissing = true })
            ) {
                if (missing.isNotEmpty()) Icon(Icons.Outlined.ExpandMore, null)
            }

            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                site.intercept(request.url, request.method)

                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (site.allowsNavigation(request.url)) return false
                                site.noteMissing(request.url)
                                return true
                            }
                        }
                        browser = this
                        loadUrl(site.entryUrl)
                    }
                },
                onRelease = { view ->
                    browser = null
                    view.stopLoading()
                    view.destroy()
                    WebStorage.getInstance().deleteOrigin(site.origin)
                }
            )
        }
    }
    if (showMissing) {
        HostModalSheet(onDismiss = { showMissing = false }) { close ->
            var query by rememberSaveable { mutableStateOf("") }
            val addresses = remember(missing, query) { missing.filter { it.contains(query.trim(), true) }.sorted() }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.offlinePackMissingResources.format(missing.size), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { close { showMissing = false } }) { Icon(Icons.Outlined.Close, Strings.close) }
                }
                if (missing.size > 5 || query.isNotEmpty()) WtaSearchField(query, { query = it })
                if (addresses.isEmpty()) Text(Strings.noSearchResult, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(addresses) { address ->
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            SelectionContainer {
                                Text(address, Modifier.fillMaxWidth().padding(14.dp),
                                    style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}
