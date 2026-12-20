package com.webtoapp.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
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
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.viewmodel.editorWebUrl
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun BrowserLaunchCard(state: EditState, project: WebApp?, change: (BrowserLaunchConfig) -> Unit) {
    val config = state.webViewConfig.browserLaunch
    val url = editorWebUrl(state.url).orEmpty()
    val modes = listOf(BrowserLaunchConfig.EMBEDDED, BrowserLaunchConfig.TWA, BrowserLaunchConfig.CUSTOM_TABS)
    val titles = listOf(Strings.webLaunchEmbedded, Strings.webLaunchTrusted, Strings.webLaunchTabs)
    val index = modes.indexOf(config.mode).coerceAtLeast(0)
    WtaSettingCard {
        WtaSettingRow(
            title = Strings.webLaunchMode,
            subtitle = titles[index].ifDescriptionsShown(),
            icon = Icons.Outlined.Language
        )
        Column(
            Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            WtaSegmentedRow(
                options = listOf(Strings.webLaunchEmbedded, "TWA", "Custom Tabs"),
                selectedIndex = index,
                onSelect = { change(config.copy(mode = modes[it])) }
            )
            if (config.external && LocalShowDescriptions.current) {
                Text(Strings.webLaunchHint, style = MaterialTheme.typography.bodySmall)
            }
            if (!config.valid(url)) Text(Strings.webLaunchInvalid, color = MaterialTheme.colorScheme.error)
        }
        AnimatedVisibility(config.external, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column {
                BrowserPicker(config, change)
                WtaTextFieldRow(Strings.webLaunchColor, config.toolbarColor, {
                    change(config.copy(toolbarColor = it.trim()))
                }, placeholder = "#3367D6")
                if (config.mode == BrowserLaunchConfig.TWA) {
                    WtaToggleRow(Strings.twaImmersive, config.immersive, { change(config.copy(immersive = it)) })
                    WtaTextFieldRow(Strings.twaOrigins, config.additionalOrigins, {
                        change(config.copy(additionalOrigins = it))
                    }, placeholder = "https://login.example.com", singleLine = false)
                    BrowserFallbackPicker(config, change)
                    WtaSectionDivider()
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
    var expanded by rememberWtaSettingExpansion(Strings.webLaunchBrowser)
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
    WtaChoiceRow(
        Strings.webLaunchBrowser,
        choices.firstOrNull { it.first == config.browserPackage }?.second ?: config.browserPackage,
        isExpanded = expanded
    ) { expanded = !expanded }
    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column {
            choices.forEach { (pkg, label) ->
                WtaSelectableRow(label, pkg == config.browserPackage, {
                    change(config.copy(browserPackage = pkg))
                    expanded = false
                }, subtitle = pkg.takeIf { it.isNotEmpty() })
            }
        }
    }
}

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
