package com.webtoapp.core.webview

import android.view.View

internal class GeckoPageScroll {
    fun attach(view: View?, onScroll: (Int, Int) -> Unit) = Unit
    fun detach() = Unit
    fun scrollTo(x: Int, y: Int) = Unit
}
