package com.webtoapp.ui.design

import androidx.compose.animation.AnimatedVisibility
import android.widget.Toast
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WtaReport(
    report: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var expanded by remember(report) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val panel = LocalTonalControls.current
    var copied by remember(report) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilledTonalButton(onClick = {
                clipboard.setText(AnnotatedString(report))
                if (panel) copied = true else Toast.makeText(context, Strings.errorCopied, Toast.LENGTH_SHORT).show()
            }) {
                WtaChangingIcon(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, null, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(if (copied) Strings.errorCopied else Strings.errorCopyDetails)
            }
            if (onRetry != null) {
                Button(onClick = onRetry) {
                    Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.errorRetry)
                }
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            WtaChangingIcon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            Text(if (expanded) Strings.errorHideDetails else Strings.errorShowDetails)
        }
        if (panel && expanded) {
            WtaSheet(onDismiss = { expanded = false }) { close ->
                WtaLineViewer(report, Strings.errorShowDetails, { close { expanded = false } },
                    Modifier.fillMaxWidth().fillMaxHeight(.88f))
            }
        } else if (!panel) AnimatedVisibility(visible = expanded) {
            Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
                SelectionContainer {
                    Text(report, Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                        .padding(16.dp), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                        color = colors.onSurface)
                }
            }
        }
    }
}
