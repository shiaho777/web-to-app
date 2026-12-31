package com.webtoapp.ui.components

import androidx.compose.runtime.Composable
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CustomPythonExtension

@Composable
fun PythonExtensionsCard(
    customExtensions: List<CustomPythonExtension> = emptyList(),
    onCustomExtensionsChange: (List<CustomPythonExtension>) -> Unit = {}
) {
    RuntimeExtensions(
        labels = ExtensionLabels(
            Strings.pythonExtensions, Strings.pythonExtensionsHint, Strings.pythonAddCustomExtension,
            Strings.pythonCustomExtensionName, Strings.pythonCustomExtensionSoName,
            Strings.pythonCustomExtensionOrder, ".so"
        ),
        entries = customExtensions.map { ExtensionEntry(it.name, it.soFileName, it.enabled, it.loadOrder) }
    ) { updated ->
        onCustomExtensionsChange(updated.map {
            CustomPythonExtension(name = it.name, soFileName = it.file, enabled = it.enabled, loadOrder = it.order)
        })
    }
}
