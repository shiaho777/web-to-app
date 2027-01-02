package com.webtoapp

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.ShellModeManager
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RobolectricIsolationTest {
    @Test
    fun ordinaryTestsDoNotStartHostServicesOrGlobalKoin() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assertThat(application.javaClass).isEqualTo(Application::class.java)
        assertThat(GlobalContext.getOrNull()).isNull()
    }

    @Test
    fun failedIntegrationTestReleasesItsServicesBeforeTheNextTest() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val failure = IllegalStateException("test failure")
        lateinit var first: ShellModeManager
        val thrown = assertThrows(IllegalStateException::class.java) {
            withHostServices(application) {
                first = GlobalContext.get().get()
                throw failure
            }
        }
        assertThat(thrown).isSameInstanceAs(failure)
        assertThat(GlobalContext.getOrNull()).isNull()
        withHostServices(application) {
            assertThat(GlobalContext.get().get<ShellModeManager>()).isNotSameInstanceAs(first)
        }
        assertThat(GlobalContext.getOrNull()).isNull()
    }
}
