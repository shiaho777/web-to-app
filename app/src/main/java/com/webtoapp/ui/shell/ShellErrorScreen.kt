package com.webtoapp.ui.shell

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import com.webtoapp.ui.design.wtaEntrance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.ShellConfig

fun buildShellErrorReport(
    config: ShellConfig,
    mode: String,
    message: String?,
    throwable: Throwable?
): String {
    val sb = StringBuilder()
    sb.appendLine("===== WebToApp Error Report =====")
    sb.appendLine("app: ${config.appName}")
    sb.appendLine("package: ${config.packageName}")
    sb.appendLine("version: ${config.versionName} (${config.versionCode})")
    sb.appendLine("mode: $mode")
    sb.appendLine("appType: ${config.appType}")
    sb.appendLine("targetUrl: ${config.targetUrl}")
    sb.appendLine("htmlUsesFileScheme: ${config.htmlUsesFileScheme}")
    sb.appendLine("androidSdk: ${android.os.Build.VERSION.SDK_INT}")
    sb.appendLine("device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
    sb.appendLine("time: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
    sb.appendLine("message: ${message ?: throwable?.message ?: "-"}")
    sb.appendLine("logFile: ${com.webtoapp.core.shell.ShellLogger.getLogFilePath() ?: "-"}")
    if (throwable != null) {
        sb.appendLine("exception: ${throwable.javaClass.name}")
        sb.appendLine("--- stack trace ---")
        sb.appendLine(android.util.Log.getStackTraceString(throwable).trimEnd())
    }
    sb.append("=================================")
    return sb.toString()
}

@Composable
fun ShellErrorScreen(
    config: ShellConfig,
    mode: String,
    message: String?,
    throwable: Throwable? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val report = remember(config, mode, message, throwable) {
        buildShellErrorReport(config, mode, message, throwable)
    }
    val displayMessage = message ?: throwable?.message ?: Strings.serverStartFailed

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .wtaEntrance()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = Strings.errorScreenTitle,
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = displayMessage,
            modifier = Modifier.widthIn(max = 540.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(16.dp))
        com.webtoapp.ui.design.WtaReport(
            report, onRetry = onRetry, modifier = Modifier.widthIn(max = 540.dp)
        )
    }
}
