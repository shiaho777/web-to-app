package com.webtoapp.ui.viewmodel

import android.app.Application
import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.extension.ModuleSourceType
import com.webtoapp.core.extension.UserScriptParser
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.market.*
import com.webtoapp.core.plugin.PluginImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ModuleMarketViewModel(application: Application) : AndroidViewModel(application) {
    val repository = ModuleMarketRepository.getInstance(application)
    private val saved = application.getSharedPreferences("plugin_market_bookmarks", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val favorites = MutableStateFlow(readBookmarks())
    val bookmarks = favorites.asStateFlow()
    private var refreshJob: Job? = null
    private val active = MutableStateFlow<Map<String, InstallProgress>>(emptyMap())
    val installs = active.asStateFlow()
    private val completed = Channel<Notice>(Channel.BUFFERED)
    val notices = completed.receiveAsFlow()

    data class Notice(val message: String, val failed: Boolean)

    init {
        refresh(force = false)
    }

    fun refresh(force: Boolean = true) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { repository.refresh(force) }
    }

    private data class Bookmark(
        @SerializedName("entry") val entry: ModuleMarketEntry,
        @SerializedName("script") val script: GfSearchResult?
    )

    private fun readBookmarks(): List<MarketModuleView> {
        val raw = saved.getString("items", null) ?: return emptyList()
        return try {
            gson.fromJson(raw, Array<Bookmark>::class.java).map {
                it.script?.listing() ?: MarketModuleView(it.entry, MarketInstallState.NotInstalled)
            }
        } catch (error: Exception) {
            AppLogger.e("Market", "Could not read bookmarks", error)
            emptyList()
        }
    }

    fun toggleBookmark(item: MarketModuleView) {
        val current = favorites.value
        val next = if (current.any { it.key == item.key }) current.filterNot { it.key == item.key } else listOf(item) + current
        saved.edit().putString("items", gson.toJson(next.map { Bookmark(it.entry, it.script) })).apply()
        favorites.value = next
    }

    fun install(item: MarketModuleView) {
        val script = item.script
        start(item.key, item.entry.name) { progress ->
            if (script == null) {
                repository.install(item.entry, progress).getOrThrow()
            } else {
                progress(InstallProgress(Strings.moduleMarketDlCode, 0, 1))
                val code = GreasyForkSearch.fetchScriptCode(script.codeUrl).getOrThrow()
                withContext(Dispatchers.IO) {
                    val parsed = UserScriptParser.parse(code, script.name + ".user.js")
                    require(parsed.isValid && script.id > 0)
                    val module = parsed.module.copy(id = item.key, sourceType = ModuleSourceType.GREASYFORK)
                    progress(InstallProgress(Strings.moduleMarketInstalling, 0, 1))
                    val result = PluginImporter(getApplication()).installLegacyModule(module)
                    if (result is PluginImporter.ImportResult.Error) error(result.message)
                }
            }
        }
    }

    private fun start(
        id: String,
        name: String,
        install: suspend ((InstallProgress) -> Unit) -> Unit
    ) {
        if (id in active.value) return
        active.update { it + (id to InstallProgress(Strings.moduleMarketInstalling, 0, 1)) }
        viewModelScope.launch {
            val notice = try {
                install { progress -> active.update { it + (id to progress) } }
                Notice(Strings.moduleMarketInstalled.replace("%s", name), false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.e("MarketInstall", "Install failed for " + id, error)
                Notice(Strings.moduleMarketInstallFailed.replace("%s", name), true)
            } finally {
                active.update { it - id }
            }
            completed.send(notice)
        }
    }
}
