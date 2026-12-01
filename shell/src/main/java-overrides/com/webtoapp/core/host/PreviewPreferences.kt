package com.webtoapp.core.host

import androidx.datastore.preferences.preferencesDataStore

internal fun previewPreferences(name: String) = preferencesDataStore(name = name)
