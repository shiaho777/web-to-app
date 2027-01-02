package com.webtoapp

import android.content.Context
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.di.databaseModule
import com.webtoapp.di.managerModule
import com.webtoapp.di.repositoryModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin

internal inline fun <T> withHostServices(context: Context, block: () -> T): T {
    check(GlobalContext.getOrNull() == null)
    startKoin {
        androidContext(context.applicationContext)
        modules(databaseModule, repositoryModule, managerModule)
    }
    try {
        return block()
    } finally {
        stopKoin()
        AppDatabase.closeDatabase()
    }
}
