package com.webtoapp.ui.screens

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.ai.AiApiClient
import com.webtoapp.core.ai.AiConfigManager
import com.webtoapp.core.ai.ApiKeyRotation
import com.webtoapp.core.ai.CatalogModel
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal sealed interface AiEditor {
    data class Service(
        val initial: ApiKeyConfig? = null,
        val provider: AiProvider = initial?.provider ?: AiProvider.GOOGLE,
        val next: Model? = null
    ) : AiEditor
    data class Model(
        val initial: SavedModel? = null,
        val serviceId: String? = initial?.apiKeyId,
        val catalog: CatalogModel? = null
    ) : AiEditor
}

internal data class AiCheck(val success: Boolean? = null, val message: String = "")

internal suspend fun runAiCheck(key: ApiKeyConfig, test: suspend () -> Result<*>): AiCheck {
    val start = SystemClock.elapsedRealtime()
    val result = test()
    val duration = SystemClock.elapsedRealtime() - start
    val message = if (result.isSuccess) {
        Strings.connectionSuccess.removePrefix("[OK] ") + " · $duration ms"
    } else {
        val reason = result.exceptionOrNull()?.message.orEmpty().ifBlank { Strings.aiNetworkFailed }
        val masked = if (key.apiKey.isBlank()) reason else reason.replace(key.apiKey, "••••")
        Strings.connectionFailed.removePrefix("[FAIL] ").format(masked.take(240))
    }
    return AiCheck(result.isSuccess, message)
}

internal val ApiKeyConfig.summary: String get() = listOfNotNull(
    provider.label.takeUnless { it == displayName },
    if (apiKey.isBlank()) Strings.aiNoSecret else ApiKeyRotation.mask(this)
).joinToString(" · ")

internal val SavedModel.title: String get() = alias?.ifBlank { null } ?: model.name

internal class AiSettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val config = AiConfigManager(app)
    val client = AiApiClient(app)
    val settings = config.settingsFlow.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    var editor by mutableStateOf<AiEditor?>(null)
        private set
    var deleting by mutableStateOf<AiEditor?>(null)
    var saving by mutableStateOf(false)
        private set
    var saveError by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
    var destination by mutableStateOf<Int?>(null)
    val checks = mutableStateMapOf<String, AiCheck>()

    fun open(target: AiEditor?) {
        if (saving) return
        saveError = false
        editor = if (target is AiEditor.Model && settings.value?.apiKeys.isNullOrEmpty()) {
            AiEditor.Service(provider = target.catalog?.aiProvider ?: AiProvider.GOOGLE, next = target)
        } else target
    }

    private fun write(action: suspend () -> Boolean, success: () -> Unit) {
        if (saving) return
        saveError = false
        saving = true
        viewModelScope.launch {
            try {
                if (action()) {
                    checks.clear()
                    success()
                } else if (editor != null) saveError = true
                else {
                    deleting = null
                    notice = Strings.saveFailed
                }
            } finally {
                saving = false
            }
        }
    }

    fun saveKeys(target: AiEditor.Service, keys: List<ApiKeyConfig>) {
        write({
            val saved = config.saveKeys(keys, target.initial?.id)
            if (saved && target.next != null) {
                settings.first { data -> data?.apiKeys?.any { it.id == keys.first().id } == true }
            }
            saved
        }) {
            editor = target.next?.copy(serviceId = keys.first().id)
            destination = if (editor == null) 0 else 1
            if (editor == null) notice = Strings.saveSuccess
        }
    }

    fun saveModels(target: AiEditor.Model, models: List<SavedModel>) {
        write({ config.saveModels(models, target.initial?.id) }) {
            editor = null
            destination = 1
            notice = Strings.saveSuccess
        }
    }

    fun setDefault(model: SavedModel) {
        write({ config.setDefaultModel(model.id) }) { notice = "${Strings.defaultLabel} · ${model.title}" }
    }

    fun delete(target: AiEditor) {
        write({
            when (target) {
                is AiEditor.Model -> config.deleteSavedModel(requireNotNull(target.initial).id)
                is AiEditor.Service -> config.deleteApiKey(requireNotNull(target.initial).id)
            }
        }) { deleting = null }
    }

    fun test(key: ApiKeyConfig, model: SavedModel? = null) {
        val id = model?.id ?: key.id
        if (checks[id]?.success == null && checks.containsKey(id)) return
        val pending = AiCheck()
        checks[id] = pending
        viewModelScope.launch {
            val result = runAiCheck(key) {
                if (model == null) client.testConnection(key) else client.testModel(key, model.model)
            }
            ensureActive()
            if (checks[id] === pending) checks[id] = result
        }
    }
}
