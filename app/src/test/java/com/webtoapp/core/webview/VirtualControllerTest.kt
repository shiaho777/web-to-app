package com.webtoapp.core.webview

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.BrowserSurface
import com.google.gson.Gson
import com.webtoapp.data.model.ControllerPresets
import com.webtoapp.data.model.VirtualControl
import com.webtoapp.data.model.VirtualControllerConfig
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33], application = Application::class)
class VirtualControllerTest {
    @Test
    fun fullScreenAndInlineKeyEventsFollowTheActiveView() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val inline = mutableListOf<KeyEvent>()
        val overlay = mutableListOf<KeyEvent>()
        val page = object : WebView(app) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean = inline.add(event)
        }
        val fullscreen = object : View(app) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean = overlay.add(event)
        }.apply { isFocusableInTouchMode = true }
        try {
            val surface = BrowserSurface.fromWebView(page)
            val full = ControllerInput(surface, fullscreen)
            full.keys.set(1, listOf("SHIFT_LEFT", "W"))
            full.release()
            assertThat(inline).isEmpty()
            assertThat(overlay.map { it.scanCode }).containsExactly(42, 17, 17, 42).inOrder()
            assertThat(overlay[1].isShiftPressed).isTrue()
            assertThat(overlay[2].action).isEqualTo(KeyEvent.ACTION_UP)
            val normal = ControllerInput(surface, null)
            normal.keys.set(1, listOf("DPAD_LEFT"))
            normal.release()
            assertThat(inline.map { it.scanCode }).containsExactly(105, 105)
            assertThat(overlay).hasSize(4)
        } finally {
            page.destroy()
        }
    }

    @Test
    fun existingProjectsStayDisabledAndAllPresetsRoundTrip() {
        assertThat(Gson().fromJson("{}", WebViewConfig::class.java).virtualController.enabled).isFalse()
        val config = VirtualControllerConfig(enabled = true).duplicate("Desk")
        assertThat(config.layouts).hasSize(8)
        assertThat(config.layouts.dropLast(2).all { it.controls.isNotEmpty() }).isTrue()
        assertThat(ControllerPresets.decode(Gson().toJson(config))).isEqualTo(config)
    }

    @Test
    fun changingACopyLeavesOriginalAndOtherOrientationIntact() {
        val original = VirtualControllerConfig(enabled = true, selected = 1)
        val clone = original.duplicate("Office")
        val source = clone.active()
        val moved = source.controls.first().moved(true, -1f, 2f)
        val changed = clone.replace(source.copy(controls = listOf(moved)))
        assertThat(changed.layouts[1]).isEqualTo(original.active())
        assertThat(moved.x).isEqualTo(source.controls.first().x)
        assertThat(moved.wideX).isEqualTo(0f)
        assertThat(moved.wideY).isEqualTo(1f)
        assertThat(ControllerPresets.decode(Gson().toJson(changed))).isEqualTo(changed)
    }

    @Test
    fun malformedImportsCannotInjectActionsOrOutOfBoundsCoordinates() {
        val source = VirtualControllerConfig().duplicate("layout")
        for (bad in listOf(VirtualControl(x = Float.POSITIVE_INFINITY), VirtualControl(size = 0),
            VirtualControl(binding = "POWER"), VirtualControl(binding = "PAD97"),
            VirtualControl(binding = "W+W"), VirtualControl(binding = "');alert(1)"))) {
            assertThat(bad.valid()).isFalse()
        }
        assertThat(ControllerPresets.decode(Gson().toJson(source.copy(selected = 99)))).isNull()
        assertThat(ControllerPresets.decode("""{"layouts":null}""")).isNull()
        assertThat(ControllerPresets.decode("{}")).isNull()
        assertThat(ControllerPresets.decode("not a profile")).isNull()
    }

    @Test
    fun keyboardHasDistinctEvdevScanCodesForWebKeyboardEventCode() {
        val codes = ControllerScanCodes.codes
        assertThat(codes.keys).containsExactlyElementsIn(ControllerPresets.keyboard.flatten())
        assertThat(codes.values).containsNoDuplicates()
        assertThat(codes["W"]).isEqualTo(17)
        assertThat(codes["DPAD_LEFT"]).isEqualTo(105)
        assertThat(codes["SPACE"]).isEqualTo(57)
    }

    @Test
    fun multipleFingersAndChordsReleaseEachKeyExactlyOnce() {
        val events = mutableListOf<String>()
        val state = ControllerKeys { key, pressed -> events += (if (pressed) "+" else "-") + key }
        state.set(1, listOf("SHIFT_LEFT", "W"))
        state.set(2, listOf("SHIFT_LEFT", "SPACE"))
        state.set(1, emptyList())
        state.set(2, listOf("SHIFT_LEFT", "SPACE"))
        state.clear()
        state.clear()
        assertThat(events).containsExactly("+SHIFT_LEFT", "+W", "+SPACE", "-W", "-SPACE", "-SHIFT_LEFT").inOrder()
    }

    @Test
    fun sticksResolveDeadzonesCardinalsAndDiagonals() {
        assertThat(ControllerKeys.directions("DPAD", .1f, -.1f)).isEmpty()
        assertThat(ControllerKeys.directions("WASD", .83f, -.86f)).containsExactly("D", "W")
        assertThat(ControllerKeys.directions("PAD", -1f, .23f)).containsExactly("PAD14")
        assertThat(ControllerKeys.directions("DPAD", .8f, .75f)).containsExactly("DPAD_RIGHT", "DPAD_DOWN")
    }
}
