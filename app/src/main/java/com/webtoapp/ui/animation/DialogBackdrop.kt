package com.webtoapp.ui.animation

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import com.webtoapp.BuildConfig
import com.webtoapp.ui.design.progressMotionEnabled
import java.util.function.Consumer
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun DialogBackdrop(visibility: (() -> Float)? = null) {
    if (Build.VERSION.SDK_INT < 31 || !progressMotionEnabled()) return
    if (!BuildConfig.DEBUG && BuildConfig.BUILD_TYPE != "benchmark") return
    if (LocalActivity.current?.intent?.getBooleanExtra("com.webtoapp.debug.blurOverlays", true) == false) return
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val radius = with(LocalDensity.current) { 6.dp.roundToPx() }
    val progress by rememberUpdatedState(visibility)
    val scope = rememberCoroutineScope()
    DisposableEffect(window, radius) {
        val context = window.context
        val flag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        if (window.attributes.flags and flag != 0 ||
            context.getSystemService(ActivityManager::class.java).isLowRamDevice
        ) return@DisposableEffect onDispose {}

        val previousRadius = window.attributes.blurBehindRadius
        val manager = window.windowManager
        val power = context.getSystemService(PowerManager::class.java)
        var supported by mutableStateOf(manager.isCrossWindowBlurEnabled)
        var savingPower by mutableStateOf(power.isPowerSaveMode)
        val listener = Consumer<Boolean> { supported = it }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                savingPower = power.isPowerSaveMode
            }
        }

        fun setRadius(pixels: Int) {
            val attributes = window.attributes
            val active = attributes.flags and flag != 0
            if (pixels == 0 && !active) return
            if (pixels > 0 && active && attributes.blurBehindRadius == pixels) return
            attributes.flags = if (pixels > 0) attributes.flags or flag else attributes.flags and flag.inv()
            attributes.blurBehindRadius = if (pixels > 0) pixels else previousRadius
            window.attributes = attributes
        }

        manager.addCrossWindowBlurEnabledListener(listener)
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val tracking = scope.launch {
            snapshotFlow {
                if (!supported || savingPower) 0
                else ((progress?.invoke() ?: 1f).coerceIn(0f, 1f) * radius).roundToInt()
            }.collect(::setRadius)
        }
        onDispose {
            tracking.cancel()
            manager.removeCrossWindowBlurEnabledListener(listener)
            context.unregisterReceiver(receiver)
            setRadius(0)
        }
    }
}
