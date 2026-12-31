package com.webtoapp.ui.components

import androidx.compose.runtime.Composable
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CustomPhpExtension

@Composable
fun PhpExtensionsCard(
    extensions: Map<String, Boolean>,
    onToggle: (String, Boolean) -> Unit,
    customExtensions: List<CustomPhpExtension> = emptyList(),
    onCustomExtensionsChange: (List<CustomPhpExtension>) -> Unit = {}
) {
    RuntimeExtensions(
        labels = ExtensionLabels(
            Strings.phpExtensions, Strings.phpExtensionsHint, Strings.phpAddCustomExtension,
            Strings.phpCustomExtensionName, Strings.phpCustomExtensionSoName,
            Strings.phpCustomExtensionOrder, ".so"
        ),
        builtIns = extensions,
        toggleBuiltIn = onToggle,
        php = true,
        entries = customExtensions.map { ExtensionEntry(it.name, it.soFileName, it.enabled, it.loadOrder, it.kind) }
    ) { updated ->
        onCustomExtensionsChange(updated.map {
            CustomPhpExtension(name = it.name, soFileName = it.file, kind = it.kind, enabled = it.enabled, loadOrder = it.order)
        })
    }
}
