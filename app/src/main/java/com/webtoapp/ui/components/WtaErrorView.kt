package com.webtoapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaAlertDialog

fun buildErrorReport(
    scope: String,
    message: String?,
    throwable: Throwable? = null,
    contextLines: List<String> = emptyList()
): String {
    val sb = StringBuilder()
    sb.appendLine("===== WebToApp Error Report =====")
    sb.appendLine("scope: $scope")
    sb.appendLine("androidSdk: ${android.os.Build.VERSION.SDK_INT}")
    sb.appendLine("device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
    sb.appendLine("time: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
    if (contextLines.isNotEmpty()) {
        contextLines.forEach { sb.appendLine(it) }
    }
    sb.appendLine("message: ${message ?: throwable?.message ?: "-"}")
    if (throwable != null) {
        sb.appendLine("exception: ${throwable.javaClass.name}")
        sb.appendLine("--- stack trace ---")
        sb.appendLine(android.util.Log.getStackTraceString(throwable).trimEnd())
    }
    sb.append("=================================")
    return sb.toString()
}

@Composable
fun WtaErrorDetailsSection(
    report: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    com.webtoapp.ui.design.WtaReport(report, onRetry = onRetry, modifier = modifier)
}

@Composable
fun WtaErrorView(
    scope: String,
    message: String?,
    throwable: Throwable? = null,
    contextLines: List<String> = emptyList(),
    title: String = Strings.errorScreenTitle,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val report = remember(scope, message, throwable, contextLines) {
        buildErrorReport(scope, message, throwable, contextLines)
    }
    val displayMessage = message ?: throwable?.message ?: Strings.serverStartFailed

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = displayMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        WtaErrorDetailsSection(
            report = report,
            modifier = Modifier.fillMaxWidth(),
            onRetry = onRetry
        )
    }
}

@Composable
fun WtaErrorDialog(
    scope: String,
    message: String?,
    throwable: Throwable? = null,
    contextLines: List<String> = emptyList(),
    title: String = Strings.errorScreenTitle,
    onDismiss: () -> Unit
) {
    val report = remember(scope, message, throwable, contextLines) {
        buildErrorReport(scope, message, throwable, contextLines)
    }
    val displayMessage = message ?: throwable?.message ?: Strings.serverStartFailed

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.ErrorOutline,
        iconTint = MaterialTheme.colorScheme.error,
        title = title,
        content = {
            Column {
                Text(
                    displayMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(12.dp))
                WtaErrorDetailsSection(report = report, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Strings.close) }
        }
    )
}
