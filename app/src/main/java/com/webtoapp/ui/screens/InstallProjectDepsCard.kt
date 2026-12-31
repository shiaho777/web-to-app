package com.webtoapp.ui.screens

import com.webtoapp.ui.components.RuntimeSectionHeader
import com.webtoapp.ui.design.WtaSettingCard
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaExpandIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.LinuxEnvironmentManager
import com.webtoapp.core.linux.LocalBuildEnvironment
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.launch
import java.io.File

enum class DepsKind { PHP, PYTHON, NODE }

@Composable
fun InstallProjectDepsCard(
    kind: DepsKind,
    projectDir: String?,
    onOpenBuildEnvScreen: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val envManager = remember { LinuxEnvironmentManager.getInstance(context) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var checked by remember(kind) { mutableStateOf(false) }
    var notReadyMessage by remember(kind) { mutableStateOf<String?>(null) }
    LaunchedEffect(lifecycle, kind) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notReadyMessage = withContext(Dispatchers.IO) {
                when (kind) {
                    DepsKind.PHP -> when {
                        !LocalBuildEnvironment.isPhpReady(context) -> Strings.phpRuntimeNotReady
                        !LocalBuildEnvironment.isComposerReady(context) -> Strings.composerNotReady
                        else -> null
                    }
                    DepsKind.PYTHON -> Strings.pythonRuntimeNotReady.takeUnless { LocalBuildEnvironment.isPythonReady(context) }
                    DepsKind.NODE -> Strings.nodeRuntimeNotReady.takeUnless { LocalBuildEnvironment.isNpmReady(context) }
                }
            }
            checked = true
        }
    }
    var installing by remember(kind, projectDir) { mutableStateOf(false) }
    var success by remember(kind, projectDir) { mutableStateOf<Boolean?>(null) }
    val logs = remember(kind, projectDir) { mutableStateListOf<String>() }
    var firstLine by remember(kind, projectDir) { mutableLongStateOf(0L) }
    var logsExpanded by remember(kind, projectDir) { mutableStateOf(false) }
    fun append(line: String) {
        if (line.isBlank()) return
        scope.launch(Dispatchers.Main.immediate) {
            if (logs.size >= 500) {
                logs.removeAt(0)
                firstLine++
            }
            logs.add(line)
        }
    }

    WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
        Column {
            RuntimeSectionHeader(Icons.Outlined.CloudDownload, Strings.installDepsInAppTitle)
            if (LocalShowDescriptions.current) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    Strings.installDepsInAppDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val hint = notReadyMessage
            AnimatedVisibility(hint != null, enter = WtaExpandIn, exit = WtaShrinkOut) {
                if (hint != null) NotReadyHint(message = hint, onClickOpen = onOpenBuildEnvScreen)
            }
            if (hint != null) Spacer(Modifier.height(12.dp))
            val canRun = checked && hint == null && projectDir != null && !installing
            val buttonLabel = when {
                installing -> Strings.depsInstalling
                kind == DepsKind.PHP -> Strings.runComposerInstall
                kind == DepsKind.PYTHON -> Strings.runPipInstall
                else -> Strings.runNpmInstall
            }

            WtaButton(
                onClick = {
                    val dirPath = projectDir
                    if (dirPath == null) {
                        success = false
                        logs.clear()
                        logs.add(Strings.noProjectSelected)
                        return@WtaButton
                    }
                    firstLine = 0L
                    installing = true
                    success = null
                    logs.clear()
                    val command = when (kind) {
                        DepsKind.PHP -> "$ php composer.phar install"
                        DepsKind.PYTHON -> "$ pip install -r requirements.txt"
                        DepsKind.NODE -> "$ npm install"
                    }
                    logs.add(command)
                    scope.launch {
                        val result = when (kind) {
                            DepsKind.PHP -> envManager.installPhpProjectDependencies(File(dirPath)) { line ->
                                append(line)
                            }
                            DepsKind.PYTHON -> envManager.installPythonProjectDependencies(File(dirPath)) { line ->
                                append(line)
                            }
                            DepsKind.NODE -> envManager.installNodeProjectDependencies(File(dirPath)) { line ->
                                append(line)
                            }
                        }
                        installing = false
                        success = result.isSuccess
                        if (result.isFailure) {
                            append("[error] ${result.exceptionOrNull()?.message.orEmpty()}")

                            logsExpanded = true
                        }
                    }
                },
                enabled = canRun,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (installing || !checked) {
                    WtaLoadingIndicator(size = 16.dp, color = LocalContentColor.current)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(buttonLabel)
            }

            success?.let { ok ->
                Spacer(modifier = Modifier.height(12.dp))
                StatusChip(ok)

                if (!ok) {
                    val diagnosis = remember(logs.size, logs.lastOrNull()) {
                        diagnoseInstallFailure(kind, logs)
                    }
                    if (diagnosis != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        DiagnosticBanner(diagnosis)
                    }
                }
            }

            if (logs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                ProjectLogPanel(logs.toList(), firstLine, logsExpanded) { logsExpanded = !logsExpanded }
            }
        }
    }
}

@Composable
private fun NotReadyHint(message: String, onClickOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Error,
                null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        TextButton(onClick = onClickOpen) {
            Text(Strings.openBuildEnvScreen)
        }
    }
}

@Composable
private fun StatusChip(success: Boolean) {
    val colors = MaterialTheme.colorScheme
    val color = if (success) colors.onPrimaryContainer else colors.onErrorContainer
    val icon = if (success) Icons.Filled.CheckCircle else Icons.Filled.Error
    val label = if (success) Strings.depsInstallSuccess else Strings.depsInstallFailed
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .background(if (success) colors.primaryContainer else colors.errorContainer)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.Medium)
    }
}

private data class InstallDiagnosis(
    val title: String,
    val message: String,
)

private fun diagnoseInstallFailure(kind: DepsKind, logs: List<String>): InstallDiagnosis? {

    val joined = logs.joinToString(separator = "\n").lowercase()

    val dnsPatterns = listOf(
        "curl error 6",
        "could not resolve host",
        "getaddrinfo failed",
        "php_network_getaddresses",
        "name or service not known",
        "temporary failure in name resolution",
        "name resolution failure",
    )
    if (dnsPatterns.any { joined.contains(it) }) {
        return InstallDiagnosis(
            title = Strings.installDiagDnsTitle,
            message = when (kind) {
                DepsKind.PHP -> Strings.installDiagDnsPhpMessage
                DepsKind.PYTHON -> Strings.installDiagDnsPythonMessage
                DepsKind.NODE -> Strings.installDiagDnsNodeMessage
            }
        )
    }

    val netPatterns = listOf(
        "curl error 28",
        "connection timed out",
        "network is unreachable",
        "operation timed out",
        "connection refused",
        "no route to host",
        "read timed out",
    )
    if (netPatterns.any { joined.contains(it) }) {
        return InstallDiagnosis(
            title = Strings.installDiagNetworkTitle,
            message = Strings.installDiagNetworkMessage,
        )
    }

    val sslPatterns = listOf(
        "curl error 60",
        "ssl certificate problem",
        "unable to verify",
        "certificate has expired",
        "self signed certificate",
        "ssl: certificate_verify_failed",
    )
    if (sslPatterns.any { joined.contains(it) }) {
        return InstallDiagnosis(
            title = Strings.installDiagSslTitle,
            message = Strings.installDiagSslMessage,
        )
    }

    val diskPatterns = listOf(
        "no space left on device",
        "enospc",
        "disk full",
    )
    if (diskPatterns.any { joined.contains(it) }) {
        return InstallDiagnosis(
            title = Strings.installDiagDiskFullTitle,
            message = Strings.installDiagDiskFullMessage,
        )
    }

    return null
}

@Composable
private fun DiagnosticBanner(diagnosis: InstallDiagnosis) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.Lightbulb,
                null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    diagnosis.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    diagnosis.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}
