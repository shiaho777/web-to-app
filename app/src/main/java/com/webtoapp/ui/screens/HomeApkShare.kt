package com.webtoapp.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.withResumed
import com.webtoapp.core.apkbuilder.BuildResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed interface HomeShareState {
    data class Building(val name: String, val percent: Int?) : HomeShareState
    class Ready(val app: WebApp, val apk: BuildResult.Success) : HomeShareState
    class Failed(val report: BuildFailureReport) : HomeShareState
}

internal class HomeApkShareViewModel : ViewModel() {
    private val current = MutableStateFlow<HomeShareState?>(null)
    val state = current.asStateFlow()
    private var buildJob: Job? = null

    fun start(app: WebApp, build: suspend ((Int, String) -> Unit) -> BuildResult) {
        if (current.value != null) return
        current.value = HomeShareState.Building(app.name, null)
        buildJob = viewModelScope.launch {
            val result = try {
                build { percent, _ ->
                    current.update { state ->
                        if (state is HomeShareState.Building && isActive) {
                            state.copy(percent = percent.coerceIn(state.percent ?: 0, 100))
                        } else state
                    }
                }
            } catch (cancelled: CancellationException) {
                if (isActive) current.value = null
                throw cancelled
            } catch (error: Exception) {
                ensureActive()
                current.value = HomeShareState.Failed(
                    buildActionFailureReport(
                        title = Strings.apkShareFailed,
                        action = BuildFailureAction.BUILD_APK_FOR_SHARE,
                        webApp = app,
                        summary = Strings.shareApkFailed.replace("%s", error.message ?: Strings.failed),
                        throwable = error
                    )
                )
                return@launch
            }
            ensureActive()
            current.value = when (result) {
                is BuildResult.Success -> HomeShareState.Ready(app, result)
                is BuildResult.Error -> HomeShareState.Failed(
                    buildActionFailureReport(
                        title = Strings.apkShareFailed,
                        action = BuildFailureAction.BUILD_APK_FOR_SHARE,
                        webApp = app,
                        summary = Strings.shareApkFailed.replace("%s", result.message),
                        logPath = result.logPath,
                        diagnostic = result.diagnostic
                    )
                )
            }
        }
    }

    fun dismiss() {
        buildJob?.cancel()
        current.value = null
    }

    fun deliver(ready: HomeShareState.Ready, launchChooser: () -> Unit): Boolean {
        if (current.value !== ready) return false
        return try {
            launchChooser()
            current.value = null
            true
        } catch (error: Exception) {
            current.value = HomeShareState.Failed(
                buildActionFailureReport(
                    title = Strings.apkShareFailed,
                    action = BuildFailureAction.SHARE_APK_INTENT,
                    webApp = ready.app,
                    summary = error.message ?: Strings.shareFailed,
                    logPath = ready.apk.logPath,
                    throwable = error,
                    extraLines = listOf(
                        "apkPath=${ready.apk.apkFile.absolutePath}",
                        "apkSize=${ready.apk.apkFile.length()}"
                    )
                )
            )
            false
        }
    }
}

@Composable
internal fun HomeApkShareStatus(model: HomeApkShareViewModel, snackbar: SnackbarHostState) {
    val state by model.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    when (val share = state) {
        null -> Unit
        is HomeShareState.Building -> WtaAlertDialog(
            onDismissRequest = model::dismiss,
            title = Strings.shareApkTitle.replace("%s", share.name),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    val percent = share.percent
                    Text(
                        text = if (percent == null) Strings.preparing else "${Strings.shareApkBuilding} $percent%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (percent == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                WtaButton(onClick = model::dismiss, text = Strings.cancel, variant = WtaButtonVariant.Text)
            }
        )
        is HomeShareState.Failed -> BuildFailureReportDialog(share.report, onDismiss = model::dismiss)
        is HomeShareState.Ready -> {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val context = LocalContext.current
            LaunchedEffect(share, lifecycle) {
                lifecycle.withResumed {
                    if (model.deliver(share) { openShareChooser(context, share) }) {
                        scope.launch {
                            snackbar.showSnackbar(
                                Strings.shareApkReadyMode.replace("%s", incrementalBuildModeLabel(share.apk.buildMode))
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openShareChooser(context: Context, share: HomeShareState.Ready) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", share.apk.apkFile)
    val title = Strings.shareApkTitle.replace("%s", share.app.name)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.android.package-archive"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
