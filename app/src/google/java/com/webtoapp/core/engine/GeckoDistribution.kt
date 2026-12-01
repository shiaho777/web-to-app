package com.webtoapp.core.engine

import android.content.Context

internal fun createGeckoEngine(context: Context): BrowserEngine = GeckoViewEngine(context)
