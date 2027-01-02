package com.webtoapp

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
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
}
