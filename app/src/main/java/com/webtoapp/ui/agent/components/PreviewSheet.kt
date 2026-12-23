package com.webtoapp.ui.agent.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.agent.files.ProjectFileManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.agent.AgentUiState

@Composable
fun PreviewSheet(
    visible: Boolean,
    state: AgentUiState,
    fileManager: ProjectFileManager,
    onDismiss: () -> Unit,
    onSelectFile: (String) -> Unit = {}
) {
    if (!visible) return

    AgentPanel(
        title = Strings.agentPreviewOpen,
        icon = Icons.Outlined.PlayArrow,
        onDismiss = onDismiss,
        closeLabel = Strings.agentPreviewClose,
        heightFraction = 0.94f
    ) {
        PreviewPane(
            state = state,
            fileManager = fileManager,
            onSelectFile = onSelectFile,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}

@Composable
internal fun LivePreviewSheet(page: com.webtoapp.ui.webview.PreviewSessions.Live, onDismiss: () -> Unit) {
    AgentPanel(
        title = Strings.agentPreviewOpen,
        icon = Icons.Outlined.PlayArrow,
        onDismiss = onDismiss,
        closeLabel = Strings.agentPreviewClose,
        heightFraction = 0.94f
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { context ->
                android.widget.FrameLayout(context).apply {
                    (page.view.parent as? android.view.ViewGroup)?.removeView(page.view)
                    addView(page.view, android.widget.FrameLayout.LayoutParams(-1, -1))
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
            onRelease = { it.removeAllViews() }
        )
    }
}
