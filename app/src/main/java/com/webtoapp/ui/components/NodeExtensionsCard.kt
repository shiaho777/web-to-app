package com.webtoapp.ui.components

import androidx.compose.runtime.Composable
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CustomNodeExtension

@Composable
fun NodeExtensionsCard(
    customExtensions: List<CustomNodeExtension> = emptyList(),
    onCustomExtensionsChange: (List<CustomNodeExtension>) -> Unit = {}
) {
    RuntimeExtensions(
        labels = ExtensionLabels(
            Strings.nodeExtensions, Strings.nodeExtensionsHint, Strings.nodeAddCustomExtension,
            Strings.nodeCustomExtensionName, Strings.nodeCustomExtensionNodeName,
            Strings.nodeCustomExtensionOrder, ".node"
        ),
        entries = customExtensions.map { ExtensionEntry(it.name, it.nodeFileName, it.enabled, it.loadOrder) }
    ) { updated ->
        onCustomExtensionsChange(updated.map {
            CustomNodeExtension(name = it.name, nodeFileName = it.file, enabled = it.enabled, loadOrder = it.order)
        })
    }
}
