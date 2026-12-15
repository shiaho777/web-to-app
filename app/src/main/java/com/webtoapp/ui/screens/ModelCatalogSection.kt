package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.ai.ModelCatalogState
import com.webtoapp.core.ai.ModelsDevRepository
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AiSettings
import com.webtoapp.ui.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CapabilityFilter { ALL, VISION, REASONING, TOOL_CALL, IMAGE_GEN }

@Composable
internal fun ModelCatalogSection(data: AiSettings, select: (AiEditor.Model) -> Unit) {
    val app = LocalContext.current.applicationContext
    val loaded by produceState<ModelsDevRepository?>(null, app) {
        value = withContext(Dispatchers.IO) { ModelsDevRepository.getInstance(app) }
    }
    val repo = loaded
    if (repo == null) {
        WtaLoadingState()
        return
    }
    val state by repo.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedProvider by rememberSaveable { mutableStateOf<String?>(null) }
    var capabilityFilter by rememberSaveable { mutableStateOf(CapabilityFilter.ALL) }
    val providers = remember(state) { repo.allProviders().sortedBy { it.name.lowercase() } }
    val sorted = remember(state) { repo.allModels().sortedWith(compareBy({ it.providerName }, { it.name })) }
    val list = rememberLazyListState()
    val query = searchQuery.trim()
    val filtered = remember(sorted, query, selectedProvider, capabilityFilter) {
        sorted.filter { model ->
            (selectedProvider == null || model.providerId == selectedProvider) &&
                (query.isEmpty() || model.name.contains(query, true) || model.id.contains(query, true) ||
                    model.providerName.contains(query, true)) && when (capabilityFilter) {
                CapabilityFilter.ALL -> true
                CapabilityFilter.VISION -> model.supportsVision
                CapabilityFilter.REASONING -> model.reasoning
                CapabilityFilter.TOOL_CALL -> model.toolCall
                CapabilityFilter.IMAGE_GEN -> model.isImageGeneration
            }
        }
    }
    val loading = state is ModelCatalogState.Loading || state is ModelCatalogState.Idle
    LaunchedEffect(query, selectedProvider, capabilityFilter) { list.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        WtaCard(Modifier.fillMaxWidth().padding(aiPadding), contentPadding = PaddingValues(WtaSpacing.Medium)) {
            AiSearch(searchQuery, Strings.aiCatalogSearchHint) { searchQuery = it }
            LazyRow(
                Modifier.padding(top = WtaSpacing.Small),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                item {
                    WtaChip(
                        selectedProvider != null, { choosing = true },
                        providers.find { it.id == selectedProvider }?.name ?: Strings.provider,
                        leadingIcon = Icons.Outlined.FilterList, showSelectedCheck = false, enabled = providers.isNotEmpty()
                    )
                }
                items(CapabilityFilter.entries) { option ->
                    WtaChip(option == capabilityFilter, {
                        capabilityFilter = if (option == capabilityFilter) CapabilityFilter.ALL else option
                    }, catalogCapabilityLabel(option), showSelectedCheck = false)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val cache = if ((state as? ModelCatalogState.Loaded)?.fromCache == true) " · ${Strings.cache}" else ""
                Text(
                    "${Strings.aiCatalogCount.format(filtered.size)} · models.dev$cache", Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (loading) WtaLoadingIndicator(size = 20.dp)
                else WtaIconButton({ scope.launch { repo.refresh(force = true) } }, Icons.Outlined.Refresh, Strings.refresh)
            }
        }
        when {
            loading && sorted.isEmpty() -> WtaLoadingState(message = Strings.aiCatalogLoading)
            state is ModelCatalogState.Error -> WtaSettingCard(Modifier.padding(aiPadding)) {
                WtaSettingRow(Strings.aiCannotConnect, icon = Icons.Outlined.CloudOff) {
                    WtaButton({ scope.launch { repo.refresh(force = true) } }, Strings.retry, variant = WtaButtonVariant.Tonal)
                }
            }
            filtered.isEmpty() -> Box(Modifier.padding(aiPadding)) {
                AiEmptyResults {
                    selectedProvider = null
                    searchQuery = ""
                    capabilityFilter = CapabilityFilter.ALL
                }
            }
            else -> LazyColumn(
                state = list, modifier = Modifier.fillMaxSize(), contentPadding = aiPadding,
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                items(filtered, key = { "${it.providerId}/${it.id}" }) { model ->
                    val key = data.apiKeys.find { it.provider == model.aiProvider }
                    val saved = data.savedModels.find { it.apiKeyId == key?.id && it.model.id == model.id }
                    val meta = buildList {
                        add(model.providerName)
                        if (model.contextLength > 0) add(Strings.aiCatalogContext.format(model.contextLength))
                        if (model.inputPrice > 0 || model.outputPrice > 0) add(Strings.aiCatalogPrice.format(model.inputPrice, model.outputPrice))
                    }.joinToString(" · ")
                    fun open() = select(AiEditor.Model(initial = saved, serviceId = key?.id, catalog = model))
                    WtaSettingCard(Modifier.animateItem()) {
                        WtaSettingRow(model.name, subtitle = meta, onClick = ::open) {
                            WtaIconButton(::open, if (saved == null) Icons.Outlined.Add else Icons.Outlined.CheckCircle,
                                if (saved == null) Strings.aiCatalogAdd else Strings.editModel)
                        }
                        if (model.supportsVision || model.reasoning || model.toolCall || model.isImageGeneration) {
                            FlowRow(
                                Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Small),
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
                            ) {
                                if (model.supportsVision) WtaBadge(Strings.aiCatalogBadgeVision)
                                if (model.reasoning) WtaBadge(Strings.aiCatalogBadgeReasoning)
                                if (model.toolCall) WtaBadge(Strings.aiCatalogBadgeToolCall)
                                if (model.isImageGeneration) WtaBadge(Strings.aiCatalogBadgeImageGen)
                            }
                        }
                    }
                }
            }
        }
    }
    if (choosing) {
        var term by rememberSaveable { mutableStateOf("") }
        WtaAlertDialog(
            title = Strings.provider, onDismissRequest = { choosing = false },
            content = {
                AiSearch(term, Strings.search) { term = it }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item {
                        WtaSelectableRow(Strings.aiCatalogAllProviders, selectedProvider == null, {
                            selectedProvider = null
                            choosing = false
                        })
                    }
                    items(providers.filter { it.name.contains(term.trim(), true) }) { provider ->
                        WtaSelectableRow(provider.name, provider.id == selectedProvider, {
                            selectedProvider = provider.id
                            choosing = false
                        })
                    }
                }
            },
            confirmButton = { WtaButton({ choosing = false }, Strings.cancel, variant = WtaButtonVariant.Text) }
        )
    }
}

private fun catalogCapabilityLabel(filter: CapabilityFilter): String = when (filter) {
    CapabilityFilter.ALL -> Strings.all
    CapabilityFilter.VISION -> Strings.aiCatalogBadgeVision
    CapabilityFilter.REASONING -> Strings.aiCatalogBadgeReasoning
    CapabilityFilter.TOOL_CALL -> Strings.aiCatalogBadgeToolCall
    CapabilityFilter.IMAGE_GEN -> Strings.aiCatalogBadgeImageGen
}
