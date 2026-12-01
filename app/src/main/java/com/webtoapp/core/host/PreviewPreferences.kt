package com.webtoapp.core.host

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesFileSerializer
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlin.properties.ReadOnlyProperty

internal fun previewPreferences(name: String): ReadOnlyProperty<Context, DataStore<Preferences>> {
    var store: DataStore<Preferences>? = null
    val lock = Any()
    return ReadOnlyProperty { context, _ ->
        synchronized(lock) {
            store ?: context.applicationContext.let { app ->
                MultiProcessDataStoreFactory.create(serializer = PreferencesFileSerializer) {
                    app.preferencesDataStoreFile(name)
                }.also { store = it }
            }
        }
    }
}
