package com.webtoapp.ui.shared

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.view.children
import androidx.core.view.insets.ProtectionLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.R
import com.webtoapp.data.model.DisplayCutoutMode
import com.webtoapp.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 35)
class SystemBarColorsTest {
    @Test
    fun updatesReuseTheOverlayAndRecolorOnlyTheRequestedEdges() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var dialog: Dialog
            scenario.onActivity { activity ->
                dialog = Dialog(activity, R.style.Theme_WebToApp_Shell).also { it.show() }
            }
            try {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                scenario.onActivity {
                    val window = requireNotNull(dialog.window)
                    val decor = window.decorView as ViewGroup
                    window.applySystemBarColors(status = Color.TRANSPARENT)
                    assertEquals(0, decor.children.filterIsInstance<ProtectionLayout>().count())

                    window.applySystemBarColors(status = Color.RED, navigation = Color.BLUE)
                    window.applySystemBarColors(navigation = Color.GREEN)
                    val layout = decor.children.filterIsInstance<ProtectionLayout>().single()
                    val colors = layout.children.associate {
                        (it.layoutParams as FrameLayout.LayoutParams).gravity to (it.background as ColorDrawable).color
                    }
                    assertEquals(
                        mapOf(Gravity.TOP to Color.RED, Gravity.BOTTOM to Color.GREEN,
                            Gravity.LEFT to Color.GREEN, Gravity.RIGHT to Color.GREEN),
                        colors
                    )

                    window.applySystemBarColors(status = Color.TRANSPARENT)
                    val top = layout.children.single { (it.layoutParams as FrameLayout.LayoutParams).gravity == Gravity.TOP }
                    assertEquals(Color.TRANSPARENT, (top.background as ColorDrawable).color)
                }
            } finally {
                scenario.onActivity { dialog.dismiss() }
            }
        }
    }

    @Test
    fun enforcedEdgeToEdgeUsesAlwaysAndOlderTargetsKeepTheirCutoutPolicy() {
        for (mode in DisplayCutoutMode.entries) {
            assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, cutoutModeFor(mode, 35))
        }
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER, cutoutModeFor(DisplayCutoutMode.NEVER, 28))
    }
}
