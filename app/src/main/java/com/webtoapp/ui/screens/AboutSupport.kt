package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaWindowDialog
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewCompat
import com.webtoapp.BuildConfig
import com.webtoapp.core.host.AppVersionInfo
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.OnboardingScreen
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaSection
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val AboutProjectUrl = "https://github.com/shiaho777/web-to-app"

@Composable
internal fun AboutAction(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    external: Boolean = false,
    onClick: () -> Unit
) {
    WtaSettingRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onClick = onClick
    ) {
        Icon(
            if (external) Icons.Rounded.NorthEast else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(WtaSize.IconSmall),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun AboutSupport(version: AppVersionInfo.Info) {
    val context = LocalContext.current
    val docs = if (Strings.lang == AppLanguage.CHINESE) {
        "https://shiaho777.github.io/web-to-app/zh/guide/getting-started"
    } else {
        "https://shiaho777.github.io/web-to-app/guide/getting-started"
    }
    var showTour by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }

    WtaSection(title = Strings.aboutHelp) {
        WtaSettingCard {
            AboutAction(Icons.AutoMirrored.Rounded.MenuBook, Strings.aboutDocs, Strings.aboutDocsHint.ifDescriptionsShown(), external = true) {
                context.openUrl(docs)
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.PlayCircle, Strings.featureTourTitle, Strings.featureTourDesc.ifDescriptionsShown()) {
                showTour = true
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.BugReport, Strings.feedbackTitle, Strings.feedbackDesc.ifDescriptionsShown(), external = true) {
                context.openUrl("$AboutProjectUrl/issues/new/choose")
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.Info, Strings.aboutDiagnostics, Strings.aboutDiagnosticsHint.ifDescriptionsShown()) {
                showDiagnostics = true
            }
        }
    }

    if (showTour) {
        WtaWindowDialog(
            onDismissRequest = { showTour = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            OnboardingScreen(replay = true, onFinished = { showTour = false })
        }
    }
    if (showDiagnostics) {
        DiagnosticsDialog(version) { showDiagnostics = false }
    }
}

private fun environmentReport(context: Context, version: AppVersionInfo.Info, unknown: String): String {
    val provider = WebViewCompat.getCurrentWebViewPackage(context)
    val channel = if (BuildConfig.FDROID) "F-Droid" else BuildConfig.FLAVOR
    return listOf(
        "WebToApp v${version.name} (${version.code})",
        "${context.packageName} · $channel · ${BuildConfig.BUILD_TYPE}",
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "ABI · ${Build.SUPPORTED_ABIS.firstOrNull() ?: unknown}",
        "WebView · ${provider?.versionName ?: unknown}",
        provider?.packageName
    ).filterNotNull().joinToString("\n")
}

@Composable
private fun DiagnosticsDialog(version: AppVersionInfo.Info, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val title = Strings.aboutDiagnostics
    val unknown = Strings.previewValueUnknown
    val report by produceState<String?>(null, version, unknown) {
        value = withContext(Dispatchers.IO) { environmentReport(context.applicationContext, version, unknown) }
    }
    WtaAlertDialog(
        title = title,
        icon = Icons.Rounded.Info,
        onDismissRequest = onDismiss,
        content = {
            val text = report
            if (text == null) {
                WtaLoadingIndicator(size = 24.dp)
            } else {
                SelectionContainer {
                    Text(
                        text,
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(Strings.close) }
        },
        confirmButton = {
            WtaButton(
                text = Strings.copyAll,
                size = WtaButtonSize.Small,
                enabled = report != null,
                onClick = {
                    report?.let {
                        context.copyToClipboard(title, it)
                        Toast.makeText(context, Strings.copied, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            )
        }
    )
}
