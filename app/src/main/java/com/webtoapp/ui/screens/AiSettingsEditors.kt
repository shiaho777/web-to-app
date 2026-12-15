package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.webtoapp.ui.theme.LocalIsDarkTheme
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.webtoapp.core.ai.ApiKeyRotation
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
private fun AiEditorFrame(
    vm: AiSettingsViewModel,
    title: String,
    valid: Boolean,
    save: () -> Unit,
    secure: Boolean = false,
    check: AiCheck? = null,
    button: String = Strings.btnSave,
    extra: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = { vm.open(null) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
            securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit
        )
    ) {
        val view = LocalView.current
        val dark = LocalIsDarkTheme.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
        WtaScreen(
            title = title, onBack = { vm.open(null) }, modifier = Modifier.fillMaxSize().imePadding(),
            bottomBar = {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(aiPadding)) {
                    CheckResult(check)
                    if (vm.saveError) Text(Strings.saveFailed, color = MaterialTheme.colorScheme.error)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        extra()
                        WtaButton(save, button, Modifier.weight(1f), enabled = valid && !vm.saving, leadingIcon = Icons.Outlined.Check)
                    }
                }
            }
        ) { content() }
    }
}

internal fun validAiUrl(url: String): Boolean {
    val parsed = url.trim().toHttpUrlOrNull() ?: return false
    return parsed.username.isEmpty() && parsed.password.isEmpty() && parsed.query == null && parsed.fragment == null
}

internal fun validAiPath(value: String): Boolean = value.isBlank() || value.trim().let {
    it.startsWith("/") && !it.startsWith("//") && it.none { ch -> ch.isWhitespace() || ch in "?#\\" }
}

@Composable
internal fun ServiceEditor(target: AiEditor.Service, data: AiSettings, vm: AiSettingsViewModel) {
    val initial = target.initial
    var provider by rememberSaveable { mutableStateOf(target.provider) }
    var alias by rememberSaveable { mutableStateOf(initial?.alias.orEmpty()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var secret by remember(provider) { mutableStateOf(initial?.takeIf { it.provider == provider }?.apiKey.orEmpty()) }
    var reveal by remember { mutableStateOf(false) }
    var base by rememberSaveable { mutableStateOf(initial?.baseUrl ?: provider.baseUrl.takeIf { provider.allowCustomBaseUrl }.orEmpty()) }
    var models by rememberSaveable { mutableStateOf(initial?.customModelsEndpoint.orEmpty()) }
    var chat by rememberSaveable { mutableStateOf(initial?.customChatEndpoint.orEmpty()) }
    var format by rememberSaveable { mutableStateOf(initial?.apiFormat ?: ApiFormat.OPENAI_COMPATIBLE) }
    var advanced by rememberSaveable { mutableStateOf(models.isNotBlank() || chat.isNotBlank()) }
    val configs = remember(initial, provider, secret, base, models, chat, format, alias) {
        buildApiKeyConfigs(initial, provider, secret, base, models, chat, format, alias)
    }
    val duplicate = configs.any { draft ->
        data.apiKeys.any {
            it.id != initial?.id && it.provider == provider && it.apiKey == draft.apiKey && it.apiFormat == format &&
                (it.baseUrl ?: provider.baseUrl).trimEnd('/') == (draft.baseUrl ?: provider.baseUrl).trimEnd('/') &&
                it.getEffectiveChatEndpoint() == draft.getEffectiveChatEndpoint() &&
                it.getEffectiveModelsEndpoint() == draft.getEffectiveModelsEndpoint()
        }
    }
    val urlValid = validAiUrl(base.trim().ifBlank { provider.baseUrl })
    val valid = urlValid && validAiPath(models) && validAiPath(chat) && configs.isNotEmpty()
    val uri = LocalUriHandler.current
    val (scope, status) = key(provider, secret, base, models, chat, format) {
        rememberCoroutineScope() to remember { mutableStateOf<AiCheck?>(null) }
    }
    val testing = status.value?.success == null && status.value != null
    AiEditorFrame(
        vm, if (initial == null) Strings.aiAddService else Strings.aiEditService,
        valid && !duplicate, { vm.saveKeys(target, configs) }, secure = secret.isNotEmpty(), check = status.value,
        extra = {
            WtaButton({
                val first = configs.first()
                status.value = AiCheck()
                scope.launch {
                    val check = runAiCheck(first) { vm.client.testConnection(first) }
                    ensureActive()
                    status.value = check
                }
            }, when {
                testing -> Strings.testing
                configs.size > 1 -> Strings.aiTestFirst
                else -> Strings.test
            }, variant = WtaButtonVariant.Tonal, enabled = valid && !testing && !vm.saving, leadingIcon = Icons.Outlined.NetworkCheck)
        }
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(aiPadding),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            WtaSettingCard {
                WtaSettingRow(
                    provider.label, icon = provider.symbol, subtitle = provider.detail.ifDescriptionsShown(),
                    onClick = { choosing = true }
                ) {
                    Icon(Icons.Outlined.UnfoldMore, Strings.provider)
                }
                if (provider.apiKeyUrl.isNotBlank()) {
                    WtaSectionDivider()
                    WtaSettingRow(if (provider.requiresApiKey) Strings.getApiKey else Strings.openInBrowser,
                        icon = if (provider.requiresApiKey) Icons.Outlined.Key else Icons.Outlined.Language, showIconPlate = false,
                        onClick = { uri.openUri(provider.apiKeyUrl) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) }
                }
            }
            WtaCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    if (provider.allowCustomBaseUrl || base.isNotBlank()) {
                        WtaTextField(
                            base, { base = it }, Modifier.fillMaxWidth(), label = Strings.aiServiceUrl,
                            placeholder = provider.baseUrl.ifBlank { "https://api.example.com" },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            isError = !urlValid && base.isNotBlank(),
                            supportingText = if (!urlValid && base.isNotBlank()) Strings.pleaseEnterValidUrl else null
                        )
                    }
                    WtaTextField(
                        secret, { secret = it }, Modifier.fillMaxWidth(), maxLines = 4,
                        label = if (provider.requiresApiKey) Strings.apiKeys else "${Strings.apiKeys} (${Strings.optionalLabel})",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = duplicate, supportingText = when {
                            duplicate -> Strings.aiDuplicateKey
                            configs.size > 1 -> Strings.aiKeyCount.format(configs.size)
                            provider.requiresApiKey -> Strings.apiKeyMultiHint.ifDescriptionsShown()
                            else -> null
                        },
                        trailingIcon = {
                            WtaIconButton({ reveal = !reveal }, if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (reveal) Strings.aiHideSecret else Strings.aiShowSecret)
                        }
                    )
                    WtaTextField(alias, { alias = it }, Modifier.fillMaxWidth(), label = Strings.aliasOptional,
                        singleLine = true, placeholder = provider.displayName)
                }
            }
            WtaSettingCard {
                WtaSettingRow(Strings.advancedOptions, icon = Icons.Outlined.Tune, onClick = { advanced = !advanced }) {
                    Icon(Icons.Outlined.ExpandMore, null, Modifier.disclosureRotation(advanced))
                }
                AnimatedVisibility(advanced, enter = CardExpandTransition, exit = CardCollapseTransition) {
                    Column(Modifier.padding(WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                        if (provider.allowCustomBaseUrl) {
                            Text(Strings.apiFormat, style = MaterialTheme.typography.titleSmall)
                            ApiFormat.entries.filter { it != ApiFormat.GOOGLE_GEMINI }.forEach { option ->
                                WtaSelectableRow(option.displayName, option == format, { format = option })
                            }
                        }
                        val defaults = ApiKeyConfig(provider = provider, apiKey = "", apiFormat = format)
                        EndpointField(models, { models = it }, Strings.modelsEndpoint, defaults.getEffectiveModelsEndpoint())
                        EndpointField(chat, { chat = it }, Strings.chatEndpoint, defaults.getEffectiveChatEndpoint())
                    }
                }
            }
            AiHint(Strings.aiEndpointHelp)
        }
        if (choosing) {
            WtaAlertDialog(
                onDismissRequest = { choosing = false }, title = Strings.provider,
                content = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        AiProvider.entries.groupBy { it.category }.forEach { (category, providers) ->
                            Text(category.displayName, Modifier.padding(vertical = WtaSpacing.Small),
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            providers.forEach { option ->
                                WtaSelectableRow(option.label, option == provider, {
                                    if (option != provider) {
                                        provider = option
                                        secret = ""
                                        reveal = false
                                        base = option.baseUrl.takeIf { option.allowCustomBaseUrl }.orEmpty()
                                        chat = ""
                                        models = ""
                                        format = ApiFormat.OPENAI_COMPATIBLE
                                    }
                                    choosing = false
                                })
                            }
                        }
                    }
                },
                confirmButton = { WtaButton({ choosing = false }, Strings.cancel, variant = WtaButtonVariant.Text) }
            )
        }
    }
}

@Composable
private fun EndpointField(value: String, change: (String) -> Unit, label: String, hint: String) {
    val valid = validAiPath(value)
    WtaTextField(value, change, Modifier.fillMaxWidth(), label = label, placeholder = hint, singleLine = true,
        isError = !valid, supportingText = if (!valid) Strings.aiEndpointPath else null)
}
private fun buildApiKeyConfigs(
    initial: ApiKeyConfig?,
    provider: AiProvider,
    rawKey: String,
    baseUrl: String,
    modelsEndpoint: String,
    chatEndpoint: String,
    format: ApiFormat,
    alias: String
): List<ApiKeyConfig> {
    val secrets = ApiKeyRotation.splitSecrets(rawKey).ifEmpty {
        if (provider.requiresApiKey) emptyList() else listOf("")
    }
    if (secrets.isEmpty()) return emptyList()
    val baseAlias = alias.trim().ifBlank { null }
    return secrets.mapIndexed { index, secret ->
        ApiKeyConfig(
            id = if (index == 0 && initial != null) initial.id else java.util.UUID.randomUUID().toString(),
            provider = provider,
            apiKey = secret,
            baseUrl = baseUrl.trim().ifBlank { null },
            customModelsEndpoint = modelsEndpoint.trim().ifBlank { null },
            customChatEndpoint = chatEndpoint.trim().ifBlank { null },
            apiFormat = format,
            alias = when {
                baseAlias == null -> null
                secrets.size == 1 || index == 0 -> baseAlias
                else -> "$baseAlias ${index + 1}"
            },
            isActive = if (index == 0) initial?.isActive ?: true else true,
            createdAt = if (index == 0) initial?.createdAt ?: System.currentTimeMillis() else System.currentTimeMillis()
        )
    }
}


internal fun configureAiModel(
    original: SavedModel?,
    model: AiModel,
    service: ApiKeyConfig,
    alias: String,
    capability: ModelCapability,
    context: Int?
): SavedModel {
    val preserve = original?.takeIf { it.capabilities.firstOrNull() == capability }
    val capabilities = preserve?.capabilities ?: listOf(capability)
    val mappings = preserve?.featureMappings ?: mapOf(
        capability to AiFeature.entries.filter { capability in it.defaultCapabilities }.toSet()
    )
    val source = original ?: SavedModel(model = model, apiKeyId = service.id, capabilities = capabilities)
    return source.copy(
        model = model.copy(provider = service.provider, capabilities = capabilities), apiKeyId = service.id,
        alias = alias.trim().ifEmpty { null }, userContextLength = context,
        capabilities = capabilities, featureMappings = mappings
    )
}

@Composable
internal fun ModelEditor(target: AiEditor.Model, data: AiSettings, vm: AiSettingsViewModel) {
    val original = target.initial
    val catalog = target.catalog
    val services = data.apiKeys
    val first = services.find { it.id == target.serviceId }
        ?: services.find { it.provider == catalog?.aiProvider } ?: services.first()
    var selectedId by rememberSaveable { mutableStateOf(first.id) }
    val service = services.firstOrNull { it.id == selectedId } ?: first
    val existing = remember(data, service) {
        data.savedModels.filter { it.id != original?.id && it.apiKeyId == service.id }.map { it.model.id }.toSet()
    }
    val preset = original?.model ?: catalog?.let {
        AiModel(it.id, it.name, service.provider, it.capabilities, it.contextLength.takeIf { n -> n > 0 } ?: 4096,
            it.inputPrice, it.outputPrice)
    }
    var choosing by rememberSaveable {
        mutableStateOf((catalog != null || original != null) && services.none { it.id == target.serviceId })
    }
    var manual by rememberSaveable { mutableStateOf(preset != null) }
    var query by rememberSaveable(service.id) { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember(service.id) { mutableStateOf(false) }
    var error by remember(service.id) { mutableStateOf<String?>(null) }
    var options by remember(service.id) { mutableStateOf<List<AiModel>>(emptyList()) }
    var selected by remember(service.id) { mutableStateOf(emptyList<AiModel>()) }
    var customId by rememberSaveable { mutableStateOf(preset?.id.orEmpty()) }
    val single = if (manual) {
        preset?.takeIf { it.id == customId.trim() } ?: AiModel(customId.trim(), customId.trim(), service.provider, isCustom = true)
    } else selected.singleOrNull()
    var details by rememberSaveable(single?.id, manual) { mutableStateOf(false) }
    var alias by rememberSaveable(if (manual) null else single?.id, manual) { mutableStateOf(original?.alias.orEmpty()) }
    var capacity by rememberSaveable(if (manual) null else single?.id, manual) { mutableStateOf(original?.userContextLength?.toString().orEmpty()) }
    var category by rememberSaveable(if (manual) null else single?.id, manual) {
        mutableStateOf(original?.capabilities?.firstOrNull() ?: single?.capabilities?.firstOrNull() ?: ModelCapability.TEXT)
    }
    val invalidCapacity = capacity.isNotEmpty() && (capacity.toIntOrNull() ?: 0) <= 0
    val duplicate = single?.id in existing
    val valid = if (single != null) single.id.isNotBlank() && !duplicate && !invalidCapacity
        else selected.isNotEmpty() && selected.none { it.id in existing }
    val filtered = remember(query, options) {
        options.filter { it.id.contains(query.trim(), true) || it.name.contains(query.trim(), true) }
    }
    LaunchedEffect(service.id, retry, manual) {
        if (manual || options.isNotEmpty() && error == null) return@LaunchedEffect
        loading = true
        error = null
        options = emptyList()
        val response = vm.client.fetchModels(service)
        ensureActive()
        options = response.getOrElse { failure ->
            error = failure.message ?: Strings.aiNetworkFailed
            withContext(Dispatchers.IO) { vm.client.recommendedModels(service.provider) }
        }
        loading = false
    }
    fun toggle(model: AiModel) {
        selected = if (model in selected) selected - model else selected + model
    }
    AiEditorFrame(
        vm, if (original == null) Strings.addModel else Strings.editModel, valid,
        save = {
            val additions = if (single != null) {
                listOf(configureAiModel(original, single, service, alias, category, capacity.toIntOrNull()))
            } else selected.map {
                configureAiModel(null, it, service, "", it.capabilities.firstOrNull() ?: ModelCapability.TEXT, null)
            }
            vm.saveModels(target, additions)
        },
        button = if (!manual && selected.isNotEmpty()) "${Strings.btnSave} (${selected.size})" else Strings.btnSave
    ) {
        val state = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(query, service.id, manual) { state.scrollToItem(0) }
        LazyColumn(
            state = state, modifier = Modifier.fillMaxSize(), contentPadding = aiPadding,
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            item("key") {
                WtaSettingCard {
                    WtaSettingRow(service.displayName, subtitle = service.summary, icon = service.provider.symbol,
                        onClick = { choosing = true }) { Icon(Icons.Outlined.UnfoldMore, Strings.selectApiKey) }
                }
            }
            if (preset == null) item("mode") {
                WtaSegmentedRow(listOf(Strings.aiOnlineModels, Strings.aiManualModel), if (manual) 1 else 0, { manual = it == 1 })
            }
            if (manual) {
                item("id") {
                    WtaCard(Modifier.fillMaxWidth()) {
                        if (catalog != null) {
                            Text(catalog.name, style = MaterialTheme.typography.titleMedium)
                            Text(catalog.providerName, Modifier.padding(bottom = WtaSpacing.Medium), style = MaterialTheme.typography.bodySmall)
                        }
                        WtaTextField(
                            customId, { customId = it }, Modifier.fillMaxWidth(), label = Strings.modelId,
                            placeholder = Strings.modelIdPlaceholder, singleLine = true, isError = duplicate,
                            supportingText = if (duplicate) Strings.aiDuplicateModel else null
                        )
                    }
                }
            } else {
                if (loading) item("loading") { WtaLoadingState(fillMaxSize = false) }
                if (error != null) item("error") {
                    WtaSettingCard {
                        WtaSettingRow(error.orEmpty(), titleMaxLines = 4, tone = WtaRowTone.Danger) {
                            WtaButton({ retry++ }, Strings.retry, variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small)
                        }
                        if (options.isNotEmpty()) {
                            Text(Strings.aiRecommendedList, Modifier.padding(WtaSpacing.Medium), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (options.isNotEmpty()) item("search") {
                    AiSearch(query, Strings.searchModels) { query = it }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Strings.selectedModelsCount.format(selected.size), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        if (single != null) {
                            WtaIconButton({ details = !details }, Icons.Outlined.Tune, Strings.editModel)
                        }
                        if (selected.isNotEmpty()) {
                            WtaButton({ selected = emptyList() }, Strings.deselectAll, variant = WtaButtonVariant.Text, size = WtaButtonSize.Small)
                        }
                    }
                }
            }
            if (single != null && (manual || details)) item("properties") {
                WtaCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                        if (!manual) Text(single.name, style = MaterialTheme.typography.titleMedium)
                        WtaTextField(alias, { alias = it }, Modifier.fillMaxWidth(), label = Strings.aliasOptional, singleLine = true)
                        WtaTextField(
                            capacity, { capacity = it }, Modifier.fillMaxWidth(), label = Strings.agentContextCapacity,
                            placeholder = single.contextLength.toString(), singleLine = true, isError = invalidCapacity,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            supportingText = if (invalidCapacity) Strings.invalidValue
                                else Strings.agentContextCapacityHint.format(single.contextLength).ifDescriptionsShown()
                        )
                        Text(Strings.modelCategory, style = MaterialTheme.typography.titleSmall)
                        WtaSegmentedRow(ModelCapability.entries.map { it.displayName }, category.ordinal,
                            { category = ModelCapability.entries[it] })
                        if (LocalShowDescriptions.current) Text(category.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!manual) {
                if (options.isNotEmpty() && filtered.isEmpty()) item { AiEmptyResults { query = "" } }
                items(filtered, key = { "option-${it.id}" }) { model ->
                    val saved = model.id in existing
                    WtaSettingCard(Modifier.animateItem()) {
                        WtaSettingRow(
                            model.name, subtitle = if (saved) Strings.aiDuplicateModel else listOfNotNull(
                                model.id.takeUnless { it == model.name }, model.capabilities.firstOrNull()?.displayName,
                                Strings.aiCatalogContext.format(model.contextLength)
                            ).joinToString(" · "),
                            enabled = !saved, onClick = if (saved) null else ({ toggle(model) })
                        ) {
                            WtaCheckbox(saved || model in selected, { toggle(model) }, enabled = !saved)
                        }
                    }
                }
            }
        }
        if (choosing) {
            WtaAlertDialog(
                onDismissRequest = { choosing = false }, title = Strings.selectApiKey,
                content = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        WtaSettingRow(Strings.aiAddService, icon = Icons.Outlined.Add, onClick = {
                            choosing = false
                            vm.open(AiEditor.Service(provider = catalog?.aiProvider ?: AiProvider.GOOGLE, next = target))
                        })
                        services.forEach { key ->
                            WtaSelectableRow(key.displayName, key == service, {
                                selectedId = key.id
                                choosing = false
                            }, subtitle = key.summary)
                        }
                    }
                },
                confirmButton = { WtaButton({ choosing = false }, Strings.cancel, variant = WtaButtonVariant.Text) }
            )
        }
    }
}
