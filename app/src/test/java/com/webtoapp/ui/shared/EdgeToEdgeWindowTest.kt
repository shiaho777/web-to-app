package com.webtoapp.ui.shared

import android.graphics.Color
import android.view.WindowManager.LayoutParams
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class EdgeToEdgeWindowTest {
    @Test
    @Config(sdk = [28, 29])
    fun legacyWindowsTrackSurfaceColorsAndIconContrast() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        activity.configureEdgeToEdge(Color.WHITE)
        assertThat(window.attributes.layoutInDisplayCutoutMode).isEqualTo(LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES)
        assertThat(window.statusBarColor).isEqualTo(Color.WHITE)
        assertThat(window.navigationBarColor).isEqualTo(Color.WHITE)
        assertThat(controller.isAppearanceLightStatusBars).isTrue()
        assertThat(controller.isAppearanceLightNavigationBars).isTrue()
        activity.configureEdgeToEdge(Color.BLACK)
        assertThat(window.statusBarColor).isEqualTo(Color.BLACK)
        assertThat(window.navigationBarColor).isEqualTo(Color.BLACK)
        assertThat(controller.isAppearanceLightStatusBars).isFalse()
        assertThat(controller.isAppearanceLightNavigationBars).isFalse()
    }

    @Test
    @Config(sdk = [30, 33])
    fun immersiveWindowRestoresAutomaticNavigationContrast() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.configureEdgeToEdge(Color.BLACK)
        assertThat(activity.window.isNavigationBarContrastEnforced).isFalse()
        activity.configureEdgeToEdge()
        assertThat(activity.window.isNavigationBarContrastEnforced).isTrue()
        assertThat(activity.window.navigationBarColor).isEqualTo(Color.TRANSPARENT)
        assertThat(activity.window.attributes.layoutInDisplayCutoutMode).isEqualTo(LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS)
    }
}
