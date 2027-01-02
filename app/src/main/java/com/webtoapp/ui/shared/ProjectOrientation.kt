package com.webtoapp.ui.shared

import android.content.pm.ActivityInfo
import com.webtoapp.data.model.OrientationMode

internal fun projectOrientation(
    mode: OrientationMode,
    legacyLandscape: Boolean,
    television: Boolean,
    landscapeSplash: Boolean = false
): Int {
    if (landscapeSplash) return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    return when (mode) {
        OrientationMode.PORTRAIT -> when {
            legacyLandscape -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            television -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        OrientationMode.REVERSE_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        OrientationMode.REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        OrientationMode.SENSOR_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        OrientationMode.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_USER
    }
}
