package com.webtoapp.ui.design

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WtaSelectionStripTest {
    @Test
    fun dragAndPagerUseTheSameSlotInBothDirections() {
        for (rtl in listOf(false, true)) {
            for (count in 2..5) {
                for (step in 0..(count - 1) * 4) {
                    val page = step * .25f
                    val visual = stripOffset(page, count, rtl)
                    val x = (visual + .5f) * 120f
                    assertThat(stripPosition(x, 120 * count, count, rtl)).isWithin(.001f).of(page)
                }
                assertThat(stripOffset(-1f, count, rtl)).isEqualTo(if (rtl) count - 1f else 0f)
                assertThat(stripOffset(count.toFloat(), count, rtl)).isEqualTo(if (rtl) 0f else count - 1f)
            }
        }
        assertThat(stripPosition(100f, 0, 3, false)).isEqualTo(0f)
        assertThat(stripOffset(1f, 1, true)).isEqualTo(0f)
    }

    @Test
    fun groupedChoicesKeepRolesAndDispatchOneChangePerNewChoice() {
        val changes = mutableListOf<Int>()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val view = ComposeView(activity)
            view.setContent {
                MaterialTheme {
                    Column {
                        WtaSegmentedRow(listOf("A", "B"), 1, { changes.add(it) })
                        WtaTabRow(listOf(WtaTab("One"), WtaTab("Two")), 0, {})
                        WtaSegmentedRow(listOf("C", "D"), 0, {}, enabled = false)
                        WtaSelectableRow("Single", false, {})
                        WtaSelectableRow("Multiple", true, {}, multiple = true)
                    }
                }
            }
            activity.setContentView(view)
            shadowOf(Looper.getMainLooper()).idle()
            val spec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            view.measure(spec, spec)
            view.layout(0, 0, 1080, 1080)
            val root = (view.getChildAt(0) as ViewRootForTest).semanticsOwner.rootSemanticsNode
            val nodes = root.descendants()
            val groups = nodes.filter { SemanticsProperties.SelectableGroup in it.config }
            assertThat(groups).hasSize(3)
            val buttons = groups.first().children
            assertThat(buttons.map { it.config[SemanticsProperties.Selected] }).containsExactly(false, true).inOrder()
            assertThat(buttons.map { it.config[SemanticsProperties.Role] }).containsExactly(Role.RadioButton, Role.RadioButton)
            assertThat(buttons.first().boundsInRoot.height).isAtLeast(48.dp.value * view.resources.displayMetrics.density)
            buttons.last().config[SemanticsActions.OnClick].action?.invoke()
            buttons.first().config[SemanticsActions.OnClick].action?.invoke()
            assertThat(changes).containsExactly(0)
            assertThat(groups[1].children.map { it.config[SemanticsProperties.Role] }).containsExactly(Role.Tab, Role.Tab)
            assertThat(groups[2].children.all { SemanticsProperties.Disabled in it.config }).isTrue()
            val multiple = nodes.single { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
            assertThat(multiple.config[SemanticsProperties.ToggleableState]).isEqualTo(ToggleableState.On)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap { listOf(it) + it.descendants() }
}
