@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import androidx.compose.ui.Alignment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*

@Composable
internal fun RuntimeEnvVarsCard(envVars: Map<String, String>, onChange: (Map<String, String>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var edit by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val searchable = envVars.size > 5
    val term = if (searchable) query.trim() else ""
    val matches = envVars.entries.filter { term.isEmpty() || it.key.contains(term, ignoreCase = true) }
    val visible = if (expanded || term.isNotEmpty()) matches else matches.take(5)
    val colors = MaterialTheme.colorScheme
    WtaSettingCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RuntimeSectionHeader(Icons.Outlined.Terminal, Strings.njsEnvVars) {
                RuntimeAddAction(envVars.size.takeIf { it > 0 }?.toString(), Strings.njsAddEnvVar) { adding = true }
            }
            AnimatedVisibility(searchable, enter = WtaExpandIn, exit = WtaShrinkOut) {
                WtaSearchField(query, { query = it }, Modifier.fillMaxWidth())
            }
            if (visible.isNotEmpty() || term.isNotEmpty()) Column(Modifier.fillMaxWidth().animateContentSize()) {
                if (matches.isEmpty() && term.isNotEmpty()) Text(Strings.noSearchResult, Modifier.padding(10.dp),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                visible.forEach { (name, value) ->
                    key(name) {
                        Surface(onClick = { edit = name }, color = androidx.compose.ui.graphics.Color.Transparent, shape = MaterialTheme.shapes.large) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                                headlineContent = {
                                    Text(name, style = MaterialTheme.typography.labelLarge.copy(
                                        textDirection = TextDirection.Ltr, fontFamily = FontFamily.Monospace))
                                },
                                supportingContent = {
                                    Text(value.ifEmpty { "—" }, maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDirection = TextDirection.ContentOrLtr, fontFamily = FontFamily.Monospace))
                                },
                                trailingContent = {
                                    WtaIconButton({ deleting = name }, Icons.Outlined.Delete, "${Strings.delete} $name")
                                }
                            )
                        }
                    }
                }
            }
            if (searchable && term.isEmpty()) TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (expanded) Strings.collapse else "${Strings.expandAll} · ${envVars.size}")
            }
        }
    }
    val original = edit
    if (adding || original != null) {
        fun close() {
            edit = null
            adding = false
        }
        EnvironmentEntryDialog(original, envVars, ::close) { name, value ->
            val changed = linkedMapOf<String, String>()
            envVars.forEach { (old, content) ->
                if (old == original) changed[name] = value else changed[old] = content
            }
            if (original == null) changed[name] = value
            onChange(changed)
            if (term.isNotEmpty() && !name.contains(term, true)) query = ""
            if (changed.keys.indexOf(name) >= 5) expanded = true
            close()
        }
    }
    deleting?.let { name ->
        WtaAlertDialog(
            onDismissRequest = { deleting = null }, title = Strings.deleteConfirmTitle, text = name,
            icon = Icons.Outlined.Delete,
            confirmButton = {
                TextButton(onClick = {
                    onChange(envVars - name)
                    if (envVars.size <= 6) query = ""
                    deleting = null
                }) { Text(Strings.delete, color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(Strings.cancel) } }
        )
    }
}

@Composable
private fun EnvironmentEntryDialog(
    original: String?,
    variables: Map<String, String>,
    close: () -> Unit,
    save: (String, String) -> Unit
) {
    var name by remember(original) { mutableStateOf(original.orEmpty()) }
    var value by remember(original) { mutableStateOf(original?.let { variables[it] }.orEmpty()) }
    val trimmed = name.trim()
    val error = when {
        trimmed.isEmpty() -> null
        trimmed.any { it == '=' || it.isISOControl() } -> Strings.invalidValue
        trimmed != original && trimmed in variables -> Strings.envNameTaken
        else -> null
    }
    val valid = trimmed.isNotEmpty() && error == null && '\u0000' !in value
    fun submit() {
        if (valid) save(trimmed, value)
    }
    WtaAlertDialog(
        title = if (original == null) Strings.njsAddEnvVar else Strings.njsEnvVars,
        icon = Icons.Outlined.Terminal,
        onDismissRequest = close,
        content = {
            val focus = remember { FocusRequester() }
            val style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.ContentOrLtr)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WtaTextField(name, { name = it }, Modifier.fillMaxWidth().then(if (original == null) Modifier.focusRequester(focus) else Modifier),
                    label = Strings.njsEnvKey, singleLine = true, isError = error != null, supportingText = error, textStyle = style,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false))
                WtaTextField(value, { value = it }, Modifier.fillMaxWidth().then(if (original != null) Modifier.focusRequester(focus) else Modifier),
                    label = Strings.njsEnvValue, minLines = 2, maxLines = 5, textStyle = style,
                    isError = '\u0000' in value, supportingText = if ('\u0000' in value) Strings.invalidValue else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onDone = { submit() }))
            }
            LaunchedEffect(focus) { focus.requestFocus() }
        },
        confirmButton = { Button(onClick = ::submit, enabled = valid) { Text(if (original == null) Strings.add else Strings.btnSave) } },
        dismissButton = { TextButton(onClick = close) { Text(Strings.cancel) } }
    )
}


@Composable
internal fun RuntimeAddAction(count: String?, description: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (count != null) Text(count, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        WtaIconButton(onClick, Icons.Outlined.Add, description, tonal = true)
    }
}
