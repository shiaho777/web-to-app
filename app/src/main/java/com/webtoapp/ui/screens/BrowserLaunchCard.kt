package com.webtoapp.ui.screens

import com.webtoapp.ui.components.ColorPickerDialog
import com.webtoapp.ui.agent.components.MarkdownText
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.WebAsset
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.core.apkbuilder.SiteAssociation
import com.webtoapp.core.engine.browserProviders
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.viewmodel.editorWebUrl
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val BrowserLaunchConfig.modeTitle: String
    get() = when (mode) {
        BrowserLaunchConfig.TWA -> "TWA"
        BrowserLaunchConfig.CUSTOM_TABS -> "Custom Tabs"
        else -> Strings.webLaunchEmbedded
    }

internal fun webLaunchComparison(): String = with(Strings) {
    val embeddedOnly = "$launchYes | $launchNo | $launchNo"
    """
        | $launchCompare | $webLaunchEmbedded | TWA | Custom Tabs |
        | :--- | :---: | :---: | :---: |
        | $launchEngine | $launchInApp | $launchBrowser | $launchBrowser |
        | $browserToolbarLabel | $launchOptional | $launchVerified | $launchVisible |
        | $launchSharedLogin | $launchNo | $launchYes | $launchYes |
        | $launchSiteCheck | $launchNo | $launchYes | $launchNo |
        | $launchScripts | $embeddedOnly |
        | $pluginsTitle | $embeddedOnly |
        | $adBlocking | $embeddedOnly |
    """.trimIndent()
}

@Composable
internal fun BrowserLaunchCard(state: EditState, project: WebApp?, change: (BrowserLaunchConfig) -> Unit) {
    val config = state.webViewConfig.browserLaunch
    val url = editorWebUrl(state.url).orEmpty()
    val modes = listOf(BrowserLaunchConfig.EMBEDDED, BrowserLaunchConfig.TWA, BrowserLaunchConfig.CUSTOM_TABS)
    val titles = listOf(Strings.webLaunchEmbedded, Strings.webLaunchTrusted, Strings.webLaunchTabs)
    val index = modes.indexOf(config.mode).coerceAtLeast(0)
    WtaSettingCard {
        Column(
            Modifier.padding(WtaSpacing.ContentGap).wtaSettingAnchor(Strings.webLaunchMode),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            val icons = listOf(Icons.Outlined.WebAsset, Icons.Outlined.Verified, Icons.Outlined.Tab)
            val labels = listOf(titles.first(), "TWA", "Custom Tabs")
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val showIcons = maxWidth.value / LocalDensity.current.fontScale >= 300f
                WtaSelectionStrip(modes.size, index, { change(config.copy(mode = modes[it])) }) { mode, _ ->
                    Row(
                        Modifier.clearAndSetSemantics { contentDescription = titles[mode] },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (showIcons) Icon(icons[mode], null, Modifier.size(16.dp))
                        Text(labels[mode], style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
            }
            val guide = when (config.mode) {
                BrowserLaunchConfig.TWA -> Strings.launchTwaGuide
                BrowserLaunchConfig.CUSTOM_TABS -> Strings.launchTabsGuide
                else -> Strings.launchEmbeddedGuide
            }
            MarkdownText(
                text = guide,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Tiny)
            )
            MarkdownText(
                text = remember(Strings.lang) { webLaunchComparison() },
                color = MaterialTheme.colorScheme.onSurface,
                highlightedColumn = index + 1
            )
            if (config.external && state.url.isNotBlank() && config.target(url) == null) {
                Text(
                    if (config.mode == BrowserLaunchConfig.TWA) Strings.webLaunchInvalid else Strings.pleaseEnterValidUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
    AnimatedVisibility(config.external, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column {
            Spacer(Modifier.height(WtaSpacing.CardGap))
            WtaSettingCard {
                Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    BrowserPicker(config, change)
                    var picking by remember { mutableStateOf(false) }
                    val swatch = toolbarColor(config.toolbarColor)
                    WtaTextField(
                        value = config.toolbarColor, onValueChange = { change(config.copy(toolbarColor = it.trim())) },
                        modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.webLaunchColor),
                        label = { Text(Strings.webLaunchColor) }, placeholder = { Text("#3367D6") },
                        isError = config.toolbarColor.isNotEmpty() && swatch == null, singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { picking = true }) {
                                if (swatch == null) Icon(Icons.Outlined.ColorLens, Strings.customColor)
                                else Icon(Icons.Outlined.ColorLens, Strings.customColor,
                                    Modifier.background(swatch, CircleShape).padding(4.dp),
                                    if (swatch.luminance() > .18f)
                                        Color.Black else Color.White)
                            }
                        }
                    )
                    if (config.toolbarColor.isNotEmpty() && swatch == null) {
                        Text(Strings.geckoPromptInvalidColor, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error)
                    }
                    if (picking) ColorPickerDialog(
                        config.toolbarColor.takeIf { swatch != null }, { change(config.copy(toolbarColor = it)) },
                        { picking = false }, opaqueOnly = true
                    )
                }
                if (config.mode == BrowserLaunchConfig.TWA) {
                    WtaToggleRow(Strings.twaImmersive, config.immersive, { change(config.copy(immersive = it)) })
                    WtaTextFieldRow(Strings.twaOrigins, config.additionalOrigins, {
                        change(config.copy(additionalOrigins = it))
                    }, placeholder = "https://login.example.com", singleLine = false)
                    if (config.target(url) != null && config.origins(url) == null) {
                        Text(Strings.webLaunchInvalid, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal))
                    }
                    BrowserFallbackPicker(config, change)
                    var expanded by rememberWtaSettingExpansion(Strings.twaVerify)
                    WtaChoiceRow(Strings.twaVerify, "assetlinks.json", isExpanded = expanded) { expanded = !expanded }
                    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
                        Column {
                            WtaTextFieldRow(Strings.twaPlayKey, config.playFingerprint, {
                                change(config.copy(playFingerprint = it.trim()))
                            })
                            SiteAssociationPanel(state, project, url)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserPicker(config: BrowserLaunchConfig, change: (BrowserLaunchConfig) -> Unit) {
    val context = LocalContext.current
    val providers by produceState(initialValue = emptyList<Pair<String, String>>(), config.mode) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            browserProviders(context).filter { it.tabs }.map {
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(it.packageName, 0)).toString()
                } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                    it.packageName
                }
                it.packageName to label
            }
        }
    }
    val choices = listOf("" to Strings.webLaunchDefault) + providers
    val selected = choices.indexOfFirst { it.first == config.browserPackage }
    val items = choices.map { (pkg, label) -> WtaPreset(label, pkg.takeIf { it.isNotEmpty() }) }
    WtaPresetField(
        Strings.webLaunchBrowser,
        WtaPreset(Strings.webLaunchBrowser, choices.getOrNull(selected)?.second ?: config.browserPackage),
        Icons.Outlined.Language, items, selected, searchable = items.size > 5
    ) { change(config.copy(browserPackage = choices[it].first)) }
}

private fun toolbarColor(raw: String): Color? =
    raw.takeIf { it.matches(Regex("#[0-9a-fA-F]{6}")) }?.let { Color(android.graphics.Color.parseColor(it)) }

@Composable
private fun BrowserFallbackPicker(config: BrowserLaunchConfig, change: (BrowserLaunchConfig) -> Unit) {
    var expanded by rememberWtaSettingExpansion(Strings.twaFallback)
    val options = mapOf(
        BrowserLaunchConfig.CUSTOM_TABS to "Custom Tabs",
        BrowserLaunchConfig.BROWSER to Strings.twaExternal,
        BrowserLaunchConfig.ERROR to Strings.twaStop
    )
    WtaChoiceRow(Strings.twaFallback, options[config.fallback].orEmpty(), isExpanded = expanded) { expanded = !expanded }
    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column {
            options.forEach { (key, label) ->
                WtaSelectableRow(label, key == config.fallback, {
                    change(config.copy(fallback = key))
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun SiteAssociationPanel(state: EditState, project: WebApp?, url: String) {
    val context = LocalContext.current
    val config = state.webViewConfig.browserLaunch
    val origins = config.origins(url)
    val export = state.apkExportConfig
    if (state.name.isBlank()) {
        Text(Strings.pleaseEnterAppName, modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal))
        return
    }
    val draft = remember(state.name, project, export) {
        (project ?: WebApp(name = state.name, url = url)).copy(
            name = state.name.trim(), apkExportConfig = export
        )
    }
    var identity by remember(draft) { mutableStateOf<SiteAssociation?>(null) }
    var failed by remember(draft) { mutableStateOf(false) }
    LaunchedEffect(draft) {
        try {
            identity = SiteAssociation.resolve(context.applicationContext, draft)
        } catch (_: IllegalStateException) {
            failed = true
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        val association = identity?.withPlayCertificate(config.playFingerprint)
        when {
            failed -> Text(Strings.twaBuildFirst)
            association == null -> Text(Strings.loading)
            config.playFingerprint.isNotBlank() && SiteAssociation.fingerprint(config.playFingerprint) == null ->
                Text(Strings.twaKeyInvalid, color = MaterialTheme.colorScheme.error)
            association.fingerprints.isEmpty() -> Text(Strings.twaBuildFirst)
            origins == null -> Text(Strings.webLaunchInvalid)
            else -> key(association, origins) { AssociationActions(association, origins) }
        }
    }
}

@Composable
private fun AssociationActions(association: SiteAssociation, origins: List<String>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val document = remember(association) { association.document() }
    var results by remember { mutableStateOf(emptyList<String>()) }
    var checking by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(document.toByteArray()) } != null
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            Toast.makeText(context, if (success) Strings.saveSuccess else Strings.saveFailed, Toast.LENGTH_SHORT).show()
        }
    }
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            Text(association.packageName, style = MaterialTheme.typography.titleSmall)
            association.fingerprints.forEach { Text("SHA-256\n" + it, style = MaterialTheme.typography.bodySmall) }
            origins.forEach { Text(it + SiteAssociation.PATH, style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (LocalShowDescriptions.current) Text(Strings.twaDeploy, style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
        WtaButton(onClick = {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("assetlinks.json", document))
            Toast.makeText(context, Strings.copiedToClipboard, Toast.LENGTH_SHORT).show()
        }, text = Strings.copy, modifier = Modifier.weight(1f))
        WtaButton(onClick = { export.launch("assetlinks.json") }, text = Strings.export, modifier = Modifier.weight(1f))
    }
    WtaButton(onClick = {
        checking = true
        scope.launch {
            try {
                results = association.check(origins)
            } finally {
                checking = false
            }
        }
    }, text = if (checking) Strings.loading else Strings.twaVerify, enabled = !checking, modifier = Modifier.fillMaxWidth())
    results.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}
