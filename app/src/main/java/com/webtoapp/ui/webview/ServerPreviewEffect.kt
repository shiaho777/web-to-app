package com.webtoapp.ui.webview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
internal fun rememberServerPreview(
    app: WebApp?,
    enabled: Boolean,
    retry: Int,
    onProjectCreated: suspend (WebApp) -> Unit,
    onNavigate: (String) -> Unit
): ServerPreviewState? {
    val gate = remember { Mutex() }
    if (!enabled || app == null || !app.appType.hasPreviewServer()) return null
    val context = LocalContext.current.applicationContext
    val navigate by rememberUpdatedState(onNavigate)
    val updateProject by rememberUpdatedState(onProjectCreated)
    var state by remember(app, retry) { mutableStateOf<ServerPreviewState?>(null) }
    LaunchedEffect(app, retry) {
        gate.withLock {
            withContext(Dispatchers.IO) {
                PreviewServerSession(
                    context = context,
                    app = app,
                    publish = { withContext(Dispatchers.Main.immediate) { state = it } },
                    onProjectCreated = { withContext(Dispatchers.Main.immediate) { updateProject(it) } }
                ).use { session ->
                    val url = session.start() ?: return@withContext
                    delay(200)
                    withContext(Dispatchers.Main.immediate) {
                        state = null
                        navigate(url)
                    }
                    awaitCancellation()
                }
            }
        }
    }
    return state
}
