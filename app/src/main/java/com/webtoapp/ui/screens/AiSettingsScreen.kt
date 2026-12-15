package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown

internal val AiProvider.label: String get() = if (this == AiProvider.CUSTOM) Strings.customOption else displayName

internal val AiProvider.detail: String get() = when {
    this == AiProvider.CUSTOM -> Strings.providerCustomDesc
    !requiresApiKey -> "${category.displayName} · ${Strings.aiNoSecret}"
    else -> baseUrl.removePrefix("https://").substringBefore('/')
}

internal val AiProvider.symbol: ImageVector get() = when (this) {
    AiProvider.CUSTOM -> Icons.Outlined.Tune
    AiProvider.OLLAMA, AiProvider.LM_STUDIO, AiProvider.VLLM -> Icons.Outlined.Dns
    AiProvider.GOOGLE -> Icons.Outlined.AutoAwesome
    AiProvider.OPENAI -> Icons.Outlined.Hub
    AiProvider.DEEPSEEK -> Icons.Outlined.Psychology
    AiProvider.ANTHROPIC -> Icons.Outlined.Flare
    else -> Icons.Outlined.Cloud
}

internal val ModelCapability.symbol: ImageVector get() = when (this) {
    ModelCapability.TEXT -> Icons.Outlined.ChatBubbleOutline
    ModelCapability.MULTIMODAL -> Icons.Outlined.AutoAwesome
    ModelCapability.IMAGE_GENERATION -> Icons.Outlined.Image
}

@Composable
fun AiSettingsScreen(onBack: () -> Unit, startAddingModel: Boolean = false) {
    val vm = viewModel<AiSettingsViewModel>()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val pager = rememberPagerState { 3 }
    val snap = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val animated = progressMotionEnabled()
    var setup by rememberSaveable { mutableStateOf(startAddingModel) }
    LaunchedEffect(settings, setup) {
        if (settings != null && setup) {
            setup = false
            vm.open(AiEditor.Model())
        }
    }
    LaunchedEffect(vm.destination) {
        val page = vm.destination ?: return@LaunchedEffect
        if (animated) pager.animateScrollToPage(page, animationSpec = snap) else pager.scrollToPage(page)
        vm.destination = null
    }
    LaunchedEffect(vm.notice) {
        val message = vm.notice ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.notice = null
    }
    WtaScreen(title = Strings.aiSettings, onBack = onBack, snackbarHostState = snackbar) {
        val data = settings
        if (data == null) {
            WtaLoadingState()
            return@WtaScreen
        }
        Column(Modifier.fillMaxSize()) {
            WtaSettingCard(
                Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                contentPadding = PaddingValues(4.dp)
            ) {
                WtaTabRow(listOf(WtaTab(Strings.aiServices), WtaTab(Strings.aiModelsTab), WtaTab(Strings.aiBrowse)), pager)
            }
            HorizontalPager(
                state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = snap)
            ) { page ->
                when (page) {
                    0 -> ServicesPage(data, vm)
                    1 -> SavedModelsPage(data, vm)
                    else -> ModelCatalogSection(data) { vm.open(it) }
                }
            }
        }
        when (val editor = vm.editor) {
            is AiEditor.Service -> ServiceEditor(editor, data, vm)
            is AiEditor.Model -> if (data.apiKeys.isNotEmpty()) ModelEditor(editor, data, vm)
            null -> Unit
        }
        vm.deleting?.let { target ->
            val description = when (target) {
                is AiEditor.Service -> {
                    val key = requireNotNull(target.initial)
                    val linked = data.savedModels.filter { it.apiKeyId == key.id }
                    buildString {
                        appendLine(key.displayName)
                        append(Strings.aiDeleteKeyConfirm)
                        if (linked.isNotEmpty()) {
                            appendLine()
                            appendLine(Strings.aiDeleteKeyCascade.format(linked.size))
                            append(linked.joinToString(" · ", limit = 5) { it.title })
                        }
                    }
                }
                is AiEditor.Model -> requireNotNull(target.initial).title + "\n" + Strings.aiDeleteModelConfirm
            }
            WtaAlertDialog(
                onDismissRequest = { if (!vm.saving) vm.deleting = null }, title = Strings.deleteConfirmTitle,
                icon = Icons.Outlined.DeleteOutline, iconTint = MaterialTheme.colorScheme.error, text = description,
                confirmButton = {
                    WtaButton({ vm.delete(target) }, Strings.btnDelete, variant = WtaButtonVariant.Destructive, enabled = !vm.saving)
                },
                dismissButton = {
                    WtaButton({ vm.deleting = null }, Strings.btnCancel, variant = WtaButtonVariant.Text, enabled = !vm.saving)
                }
            )
        }
    }
}

internal val aiPadding get() = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)

@Composable
private fun ServicesPage(data: AiSettings, vm: AiSettingsViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val keys = data.apiKeys
    val models = data.savedModels
    val grouped = remember(models) { models.groupBy { it.apiKeyId } }
    val filtered = keys.filter { it.displayName.contains(query.trim(), true) || it.provider.displayName.contains(query.trim(), true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = aiPadding, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
        if (keys.isEmpty()) {
            item {
                SetupCard(
                    Strings.aiConnectTitle, Strings.aiConnectHint, Strings.aiAddService,
                    Icons.Outlined.Add, { vm.open(AiEditor.Service()) }
                )
            }
            item {
                WtaSettingCard {
                    listOf(AiProvider.GOOGLE, AiProvider.OPENAI, AiProvider.DEEPSEEK, AiProvider.ANTHROPIC, AiProvider.OLLAMA, AiProvider.CUSTOM)
                        .forEachIndexed { index, provider ->
                            if (index > 0) WtaSectionDivider()
                            WtaSettingRow(
                                provider.label, icon = provider.symbol,
                                subtitle = provider.detail.ifDescriptionsShown(), subtitleMaxLines = 2,
                                onClick = { vm.open(AiEditor.Service(provider = provider)) }
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                            }
                        }
                }
            }
            item { AiHint(Strings.aiEndpointHelp) }
        } else {
            item {
                AiListHeader(
                    Strings.aiKeyCount.format(keys.size), Strings.aiCatalogCount.format(models.size),
                    Strings.aiAddService, { vm.open(AiEditor.Service()) }
                )
            }
            if (keys.size > 3 || query.isNotEmpty()) item { AiSearch(query, Strings.search) { query = it } }
            if (filtered.isEmpty()) item { AiEmptyResults { query = "" } }
            items(filtered, key = { it.id }) { key ->
                val linked = grouped[key.id].orEmpty()
                val edit = AiEditor.Service(initial = key)
                val check = vm.checks[key.id]
                WtaSettingCard(Modifier.animateItem()) {
                    WtaSettingRow(
                        key.displayName, subtitle = key.summary,
                        icon = key.provider.symbol, onClick = { vm.open(edit) }
                    ) {
                        WtaIconButton({ vm.open(edit) }, Icons.Outlined.Edit, Strings.edit)
                        WtaIconButton({ vm.deleting = edit }, Icons.Outlined.DeleteOutline, Strings.delete)
                    }
                    WtaSectionDivider()
                    WtaSettingRow(
                        Strings.aiCatalogCount.format(linked.size), subtitle = linked.takeIf { it.isNotEmpty() }
                            ?.joinToString(" · ", limit = 3) { it.title } ?: Strings.aiPickHint.ifDescriptionsShown(),
                        subtitleMaxLines = 2, onClick = { vm.open(AiEditor.Model(serviceId = key.id)) }
                    ) {
                        WtaButton(
                            { vm.open(AiEditor.Model(serviceId = key.id)) }, Strings.addModel,
                            variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small, leadingIcon = Icons.Outlined.Add
                        )
                    }
                    WtaSectionDivider()
                    WtaSettingRow(
                        key.baseUrl ?: key.provider.baseUrl, titleStyle = MaterialTheme.typography.bodyMedium,
                        titleMaxLines = 2
                    ) {
                        CheckButton(check) { vm.test(key) }
                    }
                    CheckResult(check)
                }
            }
        }
    }
}

@Composable
private fun SavedModelsPage(data: AiSettings, vm: AiSettingsViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<ModelCapability?>(null) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val keys = remember(data.apiKeys) { data.apiKeys.associateBy { it.id } }
    val models = data.savedModels
    val filtered = remember(models, keys, selected, query) {
        models.filter {
            (selected == null || it.capabilities.contains(selected)) &&
                listOfNotNull(it.title, it.model.name, it.model.id, keys[it.apiKeyId]?.displayName).any { label ->
                    label.contains(query.trim(), true)
                }
        }.sortedByDescending { it.isDefault }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = aiPadding, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
        if (models.isEmpty()) {
            item {
                SetupCard(
                    Strings.addModel, if (keys.isEmpty()) Strings.aiConnectHint else Strings.aiPickHint,
                    if (keys.isEmpty()) Strings.aiAddService else Strings.addModel, Icons.Outlined.Add,
                    { vm.open(AiEditor.Model()) }
                )
            }
            item {
                WtaSettingCard {
                    ModelCapability.entries.forEachIndexed { index, capability ->
                        if (index > 0) WtaSectionDivider()
                        WtaSettingRow(capability.displayName, subtitle = capability.description.ifDescriptionsShown(), icon = capability.symbol)
                    }
                }
            }
        } else {
            item {
                AiListHeader(
                    Strings.aiCatalogCount.format(models.size), Strings.aiKeyCount.format(keys.size),
                    Strings.addModel, { vm.open(AiEditor.Model()) }
                )
            }
            if (models.size > 3 || query.isNotEmpty()) item { AiSearch(query, Strings.searchModels) { query = it } }
            if (models.size > 1 || selected != null) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    item { WtaChip(selected == null, { selected = null }, Strings.all, showSelectedCheck = false) }
                    items(ModelCapability.entries) { cap ->
                        WtaChip(selected == cap, { selected = if (selected == cap) null else cap }, cap.displayName, showSelectedCheck = false)
                    }
                }
            }
            if (filtered.isEmpty()) item { AiEmptyResults { query = ""; selected = null } }
            items(filtered, key = { it.id }) { model ->
                val key = keys[model.apiKeyId]
                val edit = AiEditor.Model(initial = model)
                val category = model.capabilities.firstOrNull() ?: ModelCapability.TEXT
                val open = expanded == model.id
                val check = vm.checks[model.id]
                WtaSettingCard(Modifier.animateItem()) {
                    WtaSettingRow(
                        model.title, icon = category.symbol,
                        subtitle = key?.displayName ?: Strings.agentMissingApiKey,
                        onClick = { expanded = if (open) null else model.id }
                    ) {
                        if (model.isDefault) WtaBadge(Strings.defaultLabel, icon = Icons.Outlined.Star)
                        Icon(Icons.Outlined.ExpandMore, if (open) Strings.collapse else Strings.expand, Modifier.disclosureRotation(open))
                    }
                    WtaSectionDivider()
                    WtaSettingRow(
                        category.displayName, subtitle = Strings.aiCatalogContext.format(model.effectiveContextLength),
                        onClick = { vm.open(edit) }
                    ) {
                        if (key == null) {
                            WtaButton({ vm.open(edit) }, Strings.aiServiceMissing, size = WtaButtonSize.Small)
                        } else if (!model.isDefault) {
                            WtaButton(
                                { vm.setDefault(model) }, Strings.setAsDefault, variant = WtaButtonVariant.Tonal,
                                size = WtaButtonSize.Small, enabled = !vm.saving
                            )
                        }
                    }
                    AnimatedVisibility(open, enter = CardExpandTransition, exit = CardCollapseTransition) {
                        Column {
                            WtaSectionDivider()
                            val features = model.getSupportedFeatures().joinToString(" · ") { it.displayName }
                            if (model.model.id != model.title || features.isNotBlank()) {
                                WtaSettingRow(
                                    if (model.model.id == model.title) features else model.model.id,
                                    subtitle = features.takeIf { it.isNotBlank() && model.model.id != model.title },
                                    titleStyle = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (key != null && category != ModelCapability.IMAGE_GENERATION) AiHint(Strings.aiModelProbe)
                            Row(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
                                if (key != null && category != ModelCapability.IMAGE_GENERATION) {
                                    CheckButton(check) { vm.test(key, model) }
                                }
                                Spacer(Modifier.weight(1f))
                                WtaIconButton({ vm.open(edit) }, Icons.Outlined.Edit, Strings.edit)
                                WtaIconButton({ vm.deleting = edit }, Icons.Outlined.DeleteOutline, Strings.delete)
                            }
                            CheckResult(check)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupCard(title: String, hint: String, action: String, icon: ImageVector, click: () -> Unit) {
    WtaCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (LocalShowDescriptions.current) {
            Text(hint, Modifier.padding(top = WtaSpacing.Small), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WtaButton(click, action, Modifier.fillMaxWidth().padding(top = WtaSpacing.Medium), leadingIcon = icon)
    }
}

@Composable
private fun AiListHeader(title: String, subtitle: String, action: String, click: () -> Unit) {
    WtaSettingCard {
        WtaSettingRow(title, subtitle = subtitle, titleStyle = MaterialTheme.typography.titleMedium) {
            WtaButton(click, action, size = WtaButtonSize.Small, leadingIcon = Icons.Outlined.Add)
        }
    }
}

@Composable
internal fun AiHint(text: String) {
    if (LocalShowDescriptions.current) {
        Text(text, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun AiSearch(query: String, label: String, update: (String) -> Unit) {
    WtaTextField(query, update, Modifier.fillMaxWidth(), placeholder = label, leadingIcon = Icons.Outlined.Search,
        singleLine = true, trailingIcon = {
            if (query.isNotEmpty()) WtaIconButton({ update("") }, Icons.Outlined.Close, Strings.clear)
        })
}

@Composable
internal fun AiEmptyResults(reset: () -> Unit) {
    WtaSettingCard {
        WtaSettingRow(Strings.noSearchResults, icon = Icons.Outlined.SearchOff) {
            WtaButton(reset, Strings.clear, variant = WtaButtonVariant.Text)
        }
    }
}

@Composable
internal fun CheckButton(check: AiCheck?, onClick: () -> Unit) {
    val busy = check != null && check.success == null
    WtaButton(
        onClick, if (busy) Strings.testing else Strings.test, variant = WtaButtonVariant.Text,
        enabled = !busy, size = WtaButtonSize.Small, leadingIcon = Icons.Outlined.NetworkCheck
    )
}

@Composable
internal fun CheckResult(check: AiCheck?) {
    AnimatedVisibility(check?.success != null, enter = CardExpandTransition, exit = CardCollapseTransition) {
        if (check != null) {
            Text(check.message, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                style = MaterialTheme.typography.bodyMedium,
                color = if (check.success == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
    }
}
