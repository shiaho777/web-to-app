package com.webtoapp.core.onboarding

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.onboardingDataStore by preferencesDataStore(name = "onboarding_settings")

internal class OnboardingPrefs(private val dataStore: DataStore<Preferences>) {

    companion object {
        private val COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        private val STARTUP_PERMISSION_GUIDE_PENDING_KEY = booleanPreferencesKey("startup_permission_guide_pending")

        @Volatile
        private var instance: OnboardingPrefs? = null

        fun getInstance(context: Context): OnboardingPrefs {
            return instance ?: synchronized(this) {
                instance ?: OnboardingPrefs(context.applicationContext.onboardingDataStore).also { instance = it }
            }
        }
    }

    val completedFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[COMPLETED_KEY] ?: false
    }

    suspend fun setCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            if (completed && prefs[COMPLETED_KEY] != true) {
                prefs[STARTUP_PERMISSION_GUIDE_PENDING_KEY] = true
            }
            prefs[COMPLETED_KEY] = completed
        }
    }

    suspend fun isStartupPermissionGuidePending(): Boolean =
        dataStore.data.first()[STARTUP_PERMISSION_GUIDE_PENDING_KEY] == true

    suspend fun finishStartupPermissionGuide() {
        dataStore.edit { it.remove(STARTUP_PERMISSION_GUIDE_PENDING_KEY) }
    }
}
