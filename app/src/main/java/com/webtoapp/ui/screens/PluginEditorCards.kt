package com.webtoapp.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.*
import com.webtoapp.ui.components.CodeSyntaxTransformation
import com.webtoapp.ui.components.rememberEditorColorScheme
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal fun pluginFileLanguage(path: String) = when (path) {
    PluginStore.CSS_FILE -> "CSS"
    PluginStore.MAIN_FILE -> "JavaScript"
    else -> "HTML"
}

@Composable
internal fun PluginFilesCard(draft: PluginDraft, selected: String?, onSelect: (String) -> Unit, onEdit: (String) -> Unit) {
    val paths = pluginSourceFiles.filter {
        it == PluginStore.PLUGIN_FILE || it == PluginStore.CSS_FILE || it in draft.files
    }
    val path = selected?.takeIf { it in paths } ?: paths.firstOrNull { it in draft.files } ?: paths.first()
    val source = draft.files[path].orEmpty()
    val scheme = rememberEditorColorScheme()
    val language = pluginFileLanguage(path)
    val snippet = remember(source, language, scheme) {
        CodeSyntaxTransformation(language, scheme).filter(AnnotatedString(source.take(900))).text
    }
    val bytes = remember(source) { source.toByteArray().size.toLong() }
    val lines = remember(source) { if (source.isEmpty()) 0 else source.count { it == '\n' } + if (source.endsWith('\n')) 0 else 1 }
    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
        if (paths.size == 2) {
            WtaSegmentedRow(paths, paths.indexOf(path), { onSelect(paths[it]) })
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                items(paths, key = { it }) { item ->
                    WtaChip(item == path, { onSelect(item) }, item, showSelectedCheck = false)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            WtaBadge(language, compact = true)
            Text("$lines ${Strings.lines} · ${Formatter.formatShortFileSize(LocalContext.current, bytes)}", Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WtaButton({ onEdit(path) }, Strings.edit, variant = WtaButtonVariant.Tonal,
                size = WtaButtonSize.Small, leadingIcon = Icons.Outlined.Edit)
        }
        Surface(onClick = { onEdit(path) }, modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium, color = scheme.background) {
            if (snippet.isEmpty()) {
                Box(Modifier.height(80.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, Strings.edit, tint = scheme.foreground)
                }
            } else {
                Text(snippet, modifier = Modifier.padding(WtaSpacing.Medium), fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall, color = scheme.foreground,
                    maxLines = 7, overflow = TextOverflow.Ellipsis)
            }
        }
        if (LocalShowDescriptions.current) {
            val hint = when (path) {
                PluginStore.CSS_FILE -> Strings.editorPluginCssHint
                PluginStore.PANEL_FILE -> Strings.editorPluginPanel
                PluginStore.MAIN_FILE -> Strings.editorPluginPageCode
                else -> Strings.editorPluginCodeHint
            }
            Text(hint, Modifier.padding(top = WtaSpacing.Small), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun PluginRuleCards(data: PluginManifest, problem: PluginProblem?, update: (PluginManifest) -> Unit) {
    val hints = LocalShowDescriptions.current
    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.RowHorizontal)) {
        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            WtaTextField(data.matches.joinToString("\n"), { update(data.copy(matches = it.lines())) },
                Modifier.fillMaxWidth(), label = Strings.moduleMarketUrlMatches, placeholder = "https://*.example.org/*",
                supportingText = Strings.pluginMatchesHint.takeIf { hints }, minLines = 2, maxLines = 6,
                isError = problem == PluginProblem.INCLUDE || problem == PluginProblem.RULES)
            WtaTextField(data.excludeMatches.joinToString("\n"), { update(data.copy(excludeMatches = it.lines())) },
                Modifier.fillMaxWidth(), label = Strings.pluginExcludeMatches, placeholder = "https://example.org/private/*",
                supportingText = Strings.pluginExcludeMatchesHint.takeIf { hints }, maxLines = 6,
                isError = problem == PluginProblem.EXCLUDE)
        }
    }
    PluginRuleTest(data)
    WtaSettingCard {
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            Text(Strings.pluginFieldRunAt, style = MaterialTheme.typography.titleSmall)
            WtaSegmentedRow(listOf(Strings.runAtStart, Strings.runAtEnd, Strings.runAtIdle), data.resolvedRunAt().ordinal,
                { update(data.copy(runAt = PluginRunAt.entries[it].name.lowercase())) })
        }
        WtaSectionDivider()
        WtaToggleRow(Strings.pluginShowEntry, data.toolbar, { update(data.copy(toolbar = it)) }, icon = Icons.Outlined.Widgets)
    }
}

@Composable
private fun PluginRuleTest(data: PluginManifest) {
    var url by rememberSaveable { mutableStateOf("") }
    var result by remember(url, data.matches, data.excludeMatches) { mutableStateOf<RuleOutcome?>(null) }
    LaunchedEffect(url, data.matches, data.excludeMatches) {
        if (url.isBlank()) return@LaunchedEffect
        delay(200)
        result = withContext(Dispatchers.Default) { checkPluginUrl(data, url) }
    }
    val message = when (result) {
        RuleOutcome.MATCH -> Strings.editorPluginHit
        RuleOutcome.MISS -> Strings.editorPluginMiss
        RuleOutcome.EXCLUDED -> Strings.editorPluginExcluded
        RuleOutcome.INVALID -> if (data.matches.all { it.isBlank() }) Strings.editorPluginRulesEmpty else Strings.editorPluginRegexError
        null -> Strings.editorPluginTestHint.takeIf { LocalShowDescriptions.current }
    }
    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.RowHorizontal)) {
        WtaTextField(url, { url = it }, Modifier.fillMaxWidth(), label = Strings.editorPluginTest,
            placeholder = "https://example.org/", leadingIcon = Icons.Outlined.Link,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), singleLine = true,
            supportingText = message, isError = result == RuleOutcome.INVALID,
            trailingIcon = {
                when (result) {
                    RuleOutcome.MATCH -> Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    RuleOutcome.EXCLUDED, RuleOutcome.MISS -> Icon(Icons.Outlined.Block, null)
                    RuleOutcome.INVALID -> Icon(Icons.Outlined.ErrorOutline, null)
                    null -> Unit
                }
            })
    }
}

@Composable
internal fun PluginPermissionCards(data: PluginManifest, update: (PluginManifest) -> Unit) {
    val active = data.resolvedPermissions()
    WtaSettingCard {
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Strings.pluginFieldPermissions, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                WtaBadge("${active.size} / ${PluginPermission.entries.size}", compact = true)
                TextButton({ update(data.copy(permissions = data.permissions.filter { PluginPermission.parse(it) == null })) },
                    enabled = active.isNotEmpty()) { Text(Strings.permissionClearAll) }
            }
            if (LocalShowDescriptions.current) Text(Strings.editorPluginPermissionsHint,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PluginPermission.entries.forEach { permission ->
            WtaSectionDivider()
            val label = pluginPermissionLabel(permission).replace('（', '(').replace('）', ')')
            val api = label.substringAfter('(', "").substringBefore(')')
            WtaToggleRow(label.substringBefore('(').trim(), permission in active, { checked ->
                val rest = data.permissions.filterNot { PluginPermission.parse(it) == permission }
                update(data.copy(permissions = if (checked) rest + permission.name else rest))
            }, subtitle = api.takeIf { it.isNotEmpty() && LocalShowDescriptions.current }, icon = when (permission) {
                PluginPermission.STORAGE -> Icons.Outlined.Storage
                PluginPermission.FETCH -> Icons.Outlined.Language
                PluginPermission.NOTIFY -> Icons.Outlined.Notifications
                PluginPermission.BADGE -> Icons.Outlined.FiberManualRecord
                PluginPermission.CLIPBOARD -> Icons.Outlined.ContentPaste
                PluginPermission.DOWNLOAD -> Icons.Outlined.Download
                PluginPermission.SHARE -> Icons.Outlined.Share
                PluginPermission.OPEN_EXTERNAL -> Icons.AutoMirrored.Outlined.OpenInNew
                PluginPermission.CLEAR_DATA -> Icons.Outlined.DeleteSweep
                PluginPermission.EXIT_APP -> Icons.Outlined.PowerSettingsNew
            })
        }
    }
}
