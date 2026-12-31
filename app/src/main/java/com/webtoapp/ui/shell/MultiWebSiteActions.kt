package com.webtoapp.ui.shell

import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.WtaAlertDialog
import android.content.ClipData
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.webview.MultiWebResumeStore
import com.webtoapp.core.webview.MultiWebSiteEdit
import kotlinx.coroutines.launch

internal val LocalSiteActions = staticCompositionLocalOf<MultiWebSiteActions> { error("Missing site actions") }

internal class MultiWebSiteActions(
    private val originals: List<MultiWebSiteShellConfig>,
    private val store: MultiWebResumeStore? = null,
    private val key: String = ""
) {
    private val knownIds = originals.map { it.id }.toSet()
    var savedIds by mutableStateOf(store?.savedSiteIds(key).orEmpty().intersect(knownIds))
        private set
    var sites by mutableStateOf(originals.map { site ->
        val edit = store?.siteEdit(key, site.id)
        if (edit == null || edit.name == null && edit.category == null) site
        else site.copy(name = edit.name ?: site.name, category = edit.category ?: site.category)
    })
        private set

    fun setSaved(id: String, saved: Boolean) {
        if (id !in knownIds || (id in savedIds) == saved) return
        savedIds = if (saved) savedIds + id else savedIds - id
        store?.persistSavedSiteIds(key, savedIds)
    }

    fun update(id: String, name: String, category: String, saved: Boolean) {
        val original = originals.find { it.id == id } ?: return
        val edit = MultiWebSiteEdit(
            name.trim().takeUnless { it.isEmpty() || it == original.name },
            category.trim().takeUnless { it == original.category }
        )
        store?.persistSiteEdit(key, id, edit)
        sites = sites.map {
            if (it.id != id) it else original.copy(name = edit.name ?: original.name, category = edit.category ?: original.category)
        }
        setSaved(id, saved)
    }
}

internal fun siteCardGroups(sites: List<MultiWebSiteShellConfig>, savedIds: Set<String>) =
    sites.groupBy { if (it.id in savedIds) null else it.category.trim() }
        .entries.sortedWith(compareBy({ it.key == "" }, { it.key }))

@Composable
internal fun SiteActionProvider(
    actions: MultiWebSiteActions,
    config: MultiWebShellConfig,
    content: @Composable () -> Unit
) {
    var editingId by rememberSaveable(actions) { mutableStateOf<String?>(null) }
    CompositionLocalProvider(
        LocalMultiWebStyle provides config,
        LocalSiteActions provides actions,
        LocalSiteEditor provides { id -> editingId = id }
    ) {
        content()
        val original = config.sites.find { it.id == editingId }
        val site = actions.sites.find { it.id == editingId }
        if (site != null && original != null) {
            key(site.id) {
                SiteEditDialog(site, original, actions) { editingId = null }
            }
        }
    }
}

internal val LocalSiteEditor = staticCompositionLocalOf<(String) -> Unit> { error("Missing site editor") }

@Composable
internal fun SiteEditButton(site: MultiWebSiteShellConfig) {
    val edit = LocalSiteEditor.current
    IconButton(onClick = { edit(site.id) }) {
        Icon(Icons.Outlined.Edit, Strings.multiWebEditSite, Modifier.size(21.dp))
    }
}

internal fun canCopyWebLink(url: String): Boolean {
    val uri = Uri.parse(url)
    return (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank() && uri.userInfo == null
}

@Composable
internal fun CopyWebLinkButton(url: String) {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    IconButton(onClick = {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, url)))
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, Strings.copied, Toast.LENGTH_SHORT).show()
        }
    }) {
        Icon(Icons.Outlined.ContentCopy, Strings.longPressMenuCopyLink, Modifier.size(20.dp))
    }
}

@Composable
private fun SiteEditDialog(
    site: MultiWebSiteShellConfig,
    original: MultiWebSiteShellConfig,
    actions: MultiWebSiteActions,
    dismiss: () -> Unit
) {
    val config = LocalMultiWebStyle.current
    val cards = config.displayMode.equals("CARDS", true)
    val showSaved = cards || config.displayMode.equals("DRAWER", true) && config.appearance?.drawerFavorites != false
    var name by rememberSaveable { mutableStateOf(site.name) }
    var category by rememberSaveable { mutableStateOf(site.category) }
    var saved by rememberSaveable { mutableStateOf(site.id in actions.savedIds) }
    WtaAlertDialog(
        onDismissRequest = dismiss,
        title = Strings.multiWebEditSite,
        icon = Icons.Outlined.Edit,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (site.type == "URL" && canCopyWebLink(site.url)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(extractDomain(site.url), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CopyWebLinkButton(site.url)
                    }
                }
                WtaTextField(name, { name = it }, Modifier.fillMaxWidth(),
                    label = { Text(Strings.name) }, singleLine = true)
                if (cards) {
                    WtaTextField(category, { category = it }, Modifier.fillMaxWidth(),
                        label = { Text(Strings.category) }, singleLine = true)
                }
                if (showSaved) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Strings.multiWebSaveSite, Modifier.weight(1f))
                        SiteSaveButton(saved) { saved = it }
                    }
                }
                if (name != original.name || cards && category != original.category) {
                    TextButton(onClick = { name = original.name; category = original.category }) {
                        Text(Strings.restoreDefault)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                actions.update(site.id, name, category, saved)
                dismiss()
            }, enabled = name.isNotBlank() || original.name.isBlank()) { Text(Strings.btnSave) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(Strings.cancel) } }
    )
}
