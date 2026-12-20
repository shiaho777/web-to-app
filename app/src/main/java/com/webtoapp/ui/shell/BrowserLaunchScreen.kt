package com.webtoapp.ui.shell

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.webtoapp.core.engine.BrowserResult
import com.webtoapp.core.engine.launchBrowser
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaLoadingIndicator

@Composable
internal fun BrowserLaunchScreen(activity: Activity, config: BrowserLaunchConfig, url: String, orientation: String, preview: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var failure by remember(config, url) { mutableStateOf<BrowserResult?>(null) }
    LaunchedEffect(config, url, failure) {
        if (failure != null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val result = try {
                launchBrowser(activity, config, url, orientation, preview)
            } catch (_: ActivityNotFoundException) {
                BrowserResult.UNAVAILABLE
            } catch (_: SecurityException) {
                BrowserResult.UNAVAILABLE
            }
            if (result == BrowserResult.OPENED) activity.finish() else failure = result
        }
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        if (failure == null) {
            WtaLoadingIndicator()
        } else {
            Text(when (failure) {
                BrowserResult.INVALID -> Strings.webLaunchInvalid
                BrowserResult.UNVERIFIED -> Strings.twaFailed
                else -> Strings.cannotOpenBrowser
            })
            WtaButton(onClick = { failure = null }, text = Strings.retry)
            WtaButton(onClick = { activity.finish() }, text = Strings.close)
        }
    }
}
