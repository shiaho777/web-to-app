package com.webtoapp.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.plugin.*
import com.webtoapp.data.dao.PluginProject
import com.webtoapp.data.dao.PluginProjectDao
import com.webtoapp.ui.plugin.kindLabel
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

internal fun Plugin.libraryMatches(query: String, type: PluginKind?): Boolean {
    if (type != null && type != kind) return false
    val term = query.trim()
    if (term.isEmpty()) return true
    return listOf(name, localizedName(), description, localizedDescription(), authorName, id, homepage,
        versionName, chromeExtId, kindLabel(kind)).any { it.contains(term, true) } ||
        matches.any { it.pattern.contains(term, true) }
}

internal data class PluginLinks(val automatic: List<PluginProject>, val selected: Map<String, List<PluginProject>>) {
    fun projects(id: String) = selected[id].orEmpty() + automatic
    fun count(id: String) = selected[id].orEmpty().size + automatic.size
}

internal fun pluginLinks(projects: List<PluginProject>, canonical: (String) -> String): PluginLinks {
    val automatic = mutableListOf<PluginProject>()
    val selected = mutableMapOf<String, MutableList<PluginProject>>()
    for (project in projects) {
        val ids = resolveAttachedPluginIds(true, project.pluginIds, emptyList()).map(canonical).distinct()
        if (ids.isEmpty()) automatic.add(project)
        else for (id in ids) selected.getOrPut(id) { mutableListOf() }.add(project)
    }
    return PluginLinks(automatic, selected)
}

internal class PluginManagerModel(private val context: Context, dao: PluginProjectDao) : ViewModel() {
    val store = PluginStore.getInstance(context)
    val projects = dao.getPluginProjects()
    private val importer = PluginImporter(context)
    private val notices = Channel<String>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()
    private val orderMutex = Mutex()
    private val orders = mutableStateMapOf<Boolean, List<String>>()
    var busy by mutableStateOf<String?>(null)
        private set
    var failure by mutableStateOf<String?>(null)
    var review by mutableStateOf<PluginImportReview?>(null)
        private set
    var imported by mutableStateOf<String?>(null)
    var share by mutableStateOf<File?>(null)
    var exportId by mutableStateOf<String?>(null)

    fun displayed(plugins: List<Plugin>, builtIn: Boolean): List<Plugin> {
        return orders[builtIn]?.let { orderPluginSubset(plugins, it) } ?: plugins
    }

    fun reorder(ids: List<String>, builtIn: Boolean) {
        orders[builtIn] = ids
        viewModelScope.launch {
            try {
                orderMutex.withLock { store.reorder(ids, builtIn) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.e("Plugins", "Reorder failed", error)
                failure = Strings.saveFailed
            } finally {
                if (orders[builtIn] === ids) orders.remove(builtIn)
            }
        }
    }

    private fun perform(errorText: String, progress: String = Strings.saving, block: suspend () -> Unit) {
        if (busy != null) return
        busy = progress
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.e("Plugins", "Plugin operation failed", error)
                failure = errorText
            } finally {
                busy = null
            }
        }
    }

    fun preview(uri: Uri) = perform(Strings.pluginLibraryBadFile, Strings.importing) {
        var prepared: PluginImportReview? = null
        try {
            store.awaitLoaded()
            withContext(Dispatchers.IO) { prepared = PluginImportReview.prepare(context, uri, importer) }
            review = prepared
        } finally {
            if (review !== prepared) clean(prepared)
        }
    }

    fun cancelImport() {
        if (busy != null) return
        val previous = review
        review = null
        clean(previous)
    }

    fun install() = perform(Strings.pluginLibraryInstallError, Strings.importing) {
        val current = review ?: return@perform
        try {
            withContext(Dispatchers.IO) { current.install(context, store) }
            imported = current.plugin.name
            notices.send(Strings.pluginImportSuccess(current.plugin.name))
        } finally {
            review = null
            clean(current)
        }
    }

    fun saveStyle(plugin: Plugin, entry: PluginEntryStyle, panel: PluginPanelStyle) = perform(Strings.saveFailed) {
        store.setPluginStyle(plugin.id, entry, panel)
        notices.send(Strings.saveSuccess)
    }

    fun remove(plugin: Plugin) = perform(if (plugin.builtIn) Strings.saveFailed else Strings.deleteFailed, Strings.appModifierWorking) {
        if (plugin.builtIn) store.hideBuiltIn(plugin.id) else check(store.removePlugin(plugin.id))
        notices.send(if (plugin.builtIn) "${Strings.pluginLibraryHidden} · ${plugin.localizedName()}" else Strings.pluginLibraryRemoved)
    }

    fun restore(id: String?) = perform(Strings.saveFailed) {
        if (id == null) store.restoreBuiltIns() else store.restoreBuiltIn(id)
        notices.send(Strings.pluginLibraryRestored)
    }

    fun export(plugin: Plugin, destination: Uri? = null) = perform(Strings.pluginLibraryExportError) {
        val file = checkNotNull(importer.exportHcj(plugin))
        if (destination == null) share = file
        else {
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openOutputStream(destination, "wt")).use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                }
            }
            notices.send(Strings.saveSuccess)
        }
    }

    private fun clean(prepared: PluginImportReview?) {
        if (prepared != null) viewModelScope.launch(NonCancellable + Dispatchers.IO) { prepared.discard() }
    }

    override fun onCleared() {
        clean(review)
        notices.close()
    }
}
