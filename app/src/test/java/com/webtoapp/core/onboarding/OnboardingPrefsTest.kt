package com.webtoapp.core.onboarding

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OnboardingPrefsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `finishing the guide clears the pending choice across new readers`() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            folder.root.resolve("onboarding.preferences_pb")
        }
        val prefs = OnboardingPrefs(store)
        assertThat(prefs.isStartupPermissionGuidePending()).isFalse()

        prefs.setCompleted(true)
        assertThat(prefs.isStartupPermissionGuidePending()).isTrue()

        prefs.finishStartupPermissionGuide()
        val reopened = OnboardingPrefs(store)
        reopened.setCompleted(true)
        assertThat(reopened.isStartupPermissionGuidePending()).isFalse()
    }

    @Test
    fun `users who previously completed onboarding do not get a new permission guide`() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            folder.root.resolve("onboarding.preferences_pb")
        }
        store.edit { it[booleanPreferencesKey("onboarding_completed")] = true }

        assertThat(OnboardingPrefs(store).isStartupPermissionGuidePending()).isFalse()
    }
}
