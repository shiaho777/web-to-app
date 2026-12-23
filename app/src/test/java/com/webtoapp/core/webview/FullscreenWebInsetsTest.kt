package com.webtoapp.core.webview

import android.graphics.Insets
import android.graphics.Rect
import android.view.DisplayCutout
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsets.Type
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.DisplayCutoutMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FullscreenWebInsetsTest {
    private val root = FrameLayout(ApplicationProvider.getApplicationContext())
    private val page = View(root.context).also { root.addView(it) }

    @Suppress("DEPRECATION")
    private fun window(top: Int = 90, left: Int = 0, bottom: Int = 0): WindowInsets {
        val cutout = DisplayCutout(Rect(left, top, 0, bottom), buildList {
            if (top > 0) add(Rect(400, 0, 500, top))
            if (left > 0) add(Rect(0, 600, left, 720))
            if (bottom > 0) add(Rect(400, 2400 - bottom, 500, 2400))
        })
        return WindowInsets.Builder()
            .setDisplayCutout(cutout)
            .setVisible(Type.statusBars(), false)
            .setInsetsIgnoringVisibility(Type.statusBars(), Insets.of(0, 90, 0, 0))
            .setInsets(Type.navigationBars(), Insets.of(0, 0, 0, 60))
            .setInsets(Type.ime(), Insets.of(0, 0, 0, 720))
            .setInsets(Type.systemGestures(), Insets.of(12, 55, 12, 60))
            .build()
    }

    @Test
    fun onlyWebContentLosesTheTopCutoutWhileOtherInsetsAndTheWindowStayIntact() {
        val original = window()
        root.setFullscreenWebInsets(true, DisplayCutoutMode.SHORT_EDGES)
        val filtered = page.webContentInsets(original)
        assertThat(filtered.displayCutout?.safeInsetTop ?: 0).isEqualTo(0)
        assertThat(filtered.getInsets(Type.displayCutout())).isEqualTo(Insets.NONE)
        assertThat(filtered.getInsetsIgnoringVisibility(Type.displayCutout())).isEqualTo(Insets.NONE)
        assertThat(original.displayCutout?.safeInsetTop).isEqualTo(90)
        assertThat(filtered.getInsets(Type.ime()).bottom).isEqualTo(720)
        assertThat(filtered.getInsets(Type.navigationBars()).bottom).isEqualTo(60)
        assertThat(filtered.getInsets(Type.systemGestures()).top).isEqualTo(55)
        assertThat(filtered.getInsetsIgnoringVisibility(Type.statusBars()).top).isEqualTo(90)
        assertThat(View(root.context).webContentInsets(original)).isSameInstanceAs(original)
    }

    @Test
    fun statusBarAndCutoutChoicesRestoreTheOriginalInsets() {
        val original = window()
        root.setFullscreenWebInsets(true, DisplayCutoutMode.SHORT_EDGES)
        val visible = WindowInsets.Builder(original)
            .setVisible(Type.statusBars(), true)
            .setInsets(Type.statusBars(), Insets.of(0, 90, 0, 0))
            .build()
        val transient = page.webContentInsets(visible)
        assertThat(transient.getInsets(Type.statusBars()).top).isEqualTo(90)
        assertThat(transient.getInsets(Type.displayCutout()).top).isEqualTo(0)
        root.setFullscreenWebInsets(false, DisplayCutoutMode.SHORT_EDGES)
        assertThat(page.webContentInsets(visible)).isSameInstanceAs(visible)
        assertThat(page.webContentInsets(original)).isSameInstanceAs(original)
        for (mode in listOf(DisplayCutoutMode.DEFAULT, DisplayCutoutMode.NEVER)) {
            root.setFullscreenWebInsets(true, mode)
            assertThat(page.webContentInsets(original)).isSameInstanceAs(original)
        }
    }

    @Test
    fun rotatedAndDoubleCutoutsKeepTheirOtherEdges() {
        root.setFullscreenWebInsets(true, DisplayCutoutMode.SHORT_EDGES)
        val rotated = window(top = 0, left = 90)
        assertThat(page.webContentInsets(rotated)).isSameInstanceAs(rotated)
        val double = page.webContentInsets(window(bottom = 40))
        assertThat(double.getInsets(Type.displayCutout())).isEqualTo(Insets.of(0, 0, 0, 40))
        assertThat(double.displayCutout?.safeInsetBottom).isEqualTo(40)
        assertThat(double.displayCutout?.safeInsetTop).isEqualTo(0)
        val empty = WindowInsets.Builder().build()
        assertThat(page.webContentInsets(empty)).isSameInstanceAs(empty)
    }

    @Test
    fun handlesInsetsWhenTheParentHasAlreadyConsumedTheDisplayCutoutObject() {
        root.setFullscreenWebInsets(true, DisplayCutoutMode.SHORT_EDGES)
        val type = Type.displayCutout()
        val original = WindowInsets.Builder()
            .setVisible(Type.statusBars(), false)
            .setInsets(type, Insets.of(12, 90, 18, 0))
            .setInsetsIgnoringVisibility(type, Insets.of(12, 90, 18, 9))
            .build()
        val filtered = page.webContentInsets(original)
        assertThat(filtered.getInsets(type)).isEqualTo(Insets.of(12, 0, 18, 0))
        assertThat(filtered.getInsetsIgnoringVisibility(type)).isEqualTo(Insets.of(12, 0, 18, 9))
    }

    @Test
    @Config(sdk = [29])
    @Suppress("DEPRECATION")
    fun legacyInsetsRetainTheBottomKeyboardSpace() {
        val cutout = DisplayCutout(Rect(0, 90, 0, 0), listOf(Rect(200, 0, 300, 90)))
        val original = WindowInsets.Builder()
            .setDisplayCutout(cutout)
            .setSystemWindowInsets(Insets.of(0, 0, 0, 480))
            .build()
        root.setFullscreenWebInsets(true, DisplayCutoutMode.SHORT_EDGES)
        val filtered = page.webContentInsets(original)
        assertThat(filtered.displayCutout?.safeInsetTop ?: 0).isEqualTo(0)
        assertThat(filtered.systemWindowInsetBottom).isEqualTo(480)
    }

    @Test
    @Config(sdk = [27])
    @Suppress("DEPRECATION")
    fun preCutoutDevicesPassThrough() {
        val original = requireNotNull(androidx.core.view.WindowInsetsCompat.Builder().build().toWindowInsets())
        root.setFullscreenWebInsets(true, DisplayCutoutMode.SHORT_EDGES)
        assertThat(page.webContentInsets(original)).isSameInstanceAs(original)
    }
}
