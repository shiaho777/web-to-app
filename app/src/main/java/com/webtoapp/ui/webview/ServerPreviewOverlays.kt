package com.webtoapp.ui.webview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.ui.design.WtaLoadingIndicator

@Composable
internal fun ServerPreviewOverlay(state: ServerPreviewState?, onRetry: () -> Unit) {
    when (state) {
        null -> Unit
        is WordPressPreviewState -> WordPressLoadingOverlay(
            state, WordPressDependencyManager.downloadState.collectAsStateWithLifecycle().value, onRetry
        )
        is PhpAppPreviewState -> PhpAppLoadingOverlay(
            state, WordPressDependencyManager.downloadState.collectAsStateWithLifecycle().value, onRetry
        )
        is PythonAppPreviewState -> PythonAppLoadingOverlay(state, onRetry)
        is NodeJsAppPreviewState -> SimpleAppLoadingOverlay(
            isStarting = state !is NodeJsAppPreviewState.Error,
            startingText = if (state is NodeJsAppPreviewState.Starting) Strings.preparingNodeEnv else Strings.startingNodeServer,
            errorMessage = (state as? NodeJsAppPreviewState.Error)?.message,
            onRetry = onRetry,
            errorScope = "Node.js",
            errorThrowable = (state as? NodeJsAppPreviewState.Error)?.throwable
        )
        is GoAppPreviewState -> SimpleAppLoadingOverlay(
            isStarting = state !is GoAppPreviewState.Error,
            startingText = Strings.goStartingPreview,
            errorMessage = (state as? GoAppPreviewState.Error)?.message,
            onRetry = onRetry,
            errorScope = "Go preview",
            errorThrowable = (state as? GoAppPreviewState.Error)?.throwable
        )
    }
}

@Composable
fun WordPressLoadingOverlay(
    state: WordPressPreviewState,
    downloadState: WordPressDependencyManager.DownloadState,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            when (state) {
                is WordPressPreviewState.CheckingDeps -> {
                    WtaLoadingIndicator()
                    Text(Strings.wpCheckingDeps)
                }
                is WordPressPreviewState.Downloading -> {
                    when (val dlState = downloadState) {
                        is WordPressDependencyManager.DownloadState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { dlState.progress },
                                modifier = Modifier.fillMaxWidth(0.8f),
                                gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                            )
                            Text("${Strings.wpDownloading}: ${dlState.currentFile}")
                            Text(
                                "${formatWpBytes(dlState.bytesDownloaded)} / ${formatWpBytes(dlState.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is WordPressDependencyManager.DownloadState.Extracting -> {
                            WtaLoadingIndicator()
                            Text("${Strings.wpExtracting}: ${dlState.fileName}")
                        }
                        is WordPressDependencyManager.DownloadState.Verifying -> {
                            WtaLoadingIndicator()
                            Text("${dlState.fileName}...")
                        }
                        else -> {
                            WtaLoadingIndicator()
                            Text(Strings.wpDownloading)
                        }
                    }

                    MirrorSourceInfo()
                }
                is WordPressPreviewState.CreatingProject -> {
                    WtaLoadingIndicator()
                    Text(Strings.wpCreatingProject)
                }
                is WordPressPreviewState.StartingServer -> {
                    WtaLoadingIndicator()
                    Text(Strings.wpStartingServer)
                }
                is WordPressPreviewState.Error -> {
                    ErrorWithRetry(state.message, onRetry, scope = "WordPress preview", throwable = state.throwable)
                }
                else -> {}
            }
        }
    }
}

@Composable
fun PhpAppLoadingOverlay(
    state: PhpAppPreviewState,
    downloadState: WordPressDependencyManager.DownloadState,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            when (state) {
                is PhpAppPreviewState.CheckingDeps -> {
                    WtaLoadingIndicator()
                    Text(Strings.phpAppCheckingDeps)
                }
                is PhpAppPreviewState.Downloading -> {
                    when (val dlState = downloadState) {
                        is WordPressDependencyManager.DownloadState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { dlState.progress },
                                modifier = Modifier.fillMaxWidth(0.8f),
                                gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                            )
                            Text("${Strings.phpAppDownloading}: ${dlState.currentFile}")
                            Text(
                                "${formatWpBytes(dlState.bytesDownloaded)} / ${formatWpBytes(dlState.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is WordPressDependencyManager.DownloadState.Extracting -> {
                            WtaLoadingIndicator()
                            Text("${Strings.wpExtracting}: ${dlState.fileName}")
                        }
                        else -> {
                            WtaLoadingIndicator()
                            Text(Strings.phpAppDownloading)
                        }
                    }

                    MirrorSourceInfo()
                }
                is PhpAppPreviewState.StartingServer -> {
                    WtaLoadingIndicator()
                    Text(Strings.phpAppStartingServer)
                }
                is PhpAppPreviewState.Error -> {
                    ErrorWithRetry(state.message, onRetry, scope = "PHP preview", throwable = state.throwable)
                }
                else -> {}
            }
        }
    }
}

@Composable
fun PythonAppLoadingOverlay(
    state: PythonAppPreviewState,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            when (state) {
                is PythonAppPreviewState.Starting -> {
                    WtaLoadingIndicator()
                    Text(Strings.pyStartingPreview)
                }
                is PythonAppPreviewState.Error -> {
                    ErrorWithRetry(state.message, onRetry, scope = "Python preview", throwable = state.throwable)
                }
                else -> {}
            }
        }
    }
}

@Composable
fun SimpleAppLoadingOverlay(
    isStarting: Boolean,
    startingText: String,
    errorMessage: String?,
    onRetry: () -> Unit,
    errorScope: String = "App preview",
    errorThrowable: Throwable? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            if (isStarting) {
                WtaLoadingIndicator()
                Text(startingText)
            } else if (errorMessage != null) {
                ErrorWithRetry(errorMessage, onRetry, scope = errorScope, throwable = errorThrowable)
            }
        }
    }
}

@Composable
private fun ErrorWithRetry(
    message: String,
    onRetry: () -> Unit,
    scope: String = "App preview",
    throwable: Throwable? = null
) {
    Icon(
        Icons.Outlined.Warning,
        contentDescription = null,
        modifier = Modifier.size(48.dp),
        tint = MaterialTheme.colorScheme.error
    )
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center
    )
    val report = remember(scope, message, throwable) {
        com.webtoapp.ui.components.buildErrorReport(scope, message, throwable)
    }
    com.webtoapp.ui.components.WtaErrorDetailsSection(
        report = report,
        onRetry = onRetry
    )
}

@Composable
private fun MirrorSourceInfo() {
    Text(
        "${Strings.wpMirrorSource}: ${
            if (DownloadMirrorPreference.prefersChina(LocalContext.current))
                Strings.wpMirrorCN else Strings.wpMirrorGlobal
        }",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
