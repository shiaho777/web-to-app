package com.webtoapp.ui.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
@LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
class ThemeManagerHomeViewModeTest {

    @Test
    fun listThumbnailsDefaultOnAndPersistIndependentlyOfLayoutAndDescriptions() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ThemeManager(context)
        assertThat(manager.showListThumbnailsFlow.first()).isTrue()

        manager.setShowListThumbnails(false)
        manager.setHomeViewMode(ThemeManager.HomeViewMode.GRID)
        manager.setHomeViewMode(ThemeManager.HomeViewMode.LIST)
        val restored = ThemeManager(context)
        assertThat(restored.showListThumbnailsFlow.first()).isFalse()
        assertThat(restored.showDescriptionsFlow.value).isTrue()

        restored.setShowDescriptions(false)
        restored.setShowListThumbnails(true)
        assertThat(ThemeManager(context).showListThumbnailsFlow.first()).isTrue()
        assertThat(withTimeout(5_000) { restored.showDescriptionsFlow.first { !it } }).isFalse()
    }

    @Test
    fun defaultsToListAndRestoresTheSavedGridSelection() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ThemeManager(context)
        withTimeout(5_000) { manager.settingsLoadedFlow.first { it } }
        assertThat(manager.homeViewModeFlow.value).isEqualTo(ThemeManager.HomeViewMode.LIST)

        manager.setHomeViewMode(ThemeManager.HomeViewMode.GRID)
        val reloaded = ThemeManager(context)
        val restored = withTimeout(5_000) {
            reloaded.homeViewModeFlow.first { it != ThemeManager.HomeViewMode.LIST }
        }
        assertThat(restored).isEqualTo(ThemeManager.HomeViewMode.GRID)
    }
}
