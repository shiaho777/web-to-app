package com.webtoapp.core.webview

import android.view.View
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController
import org.mozilla.geckoview.ScreenLength

internal class GeckoPageScroll {
    private var session: GeckoSession? = null

    fun attach(view: View?, onScroll: (Int, Int) -> Unit) {
        val next = (view as? GeckoView)?.session
        if (session === next) return
        session?.scrollDelegate = null
        session = next
        next?.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                onScroll(scrollX, scrollY)
            }
        }
    }

    fun detach() {
        session?.scrollDelegate = null
        session = null
    }

    fun scrollTo(x: Int, y: Int) {
        session?.panZoomController?.scrollTo(
            ScreenLength.fromPixels(x.toDouble()),
            ScreenLength.fromPixels(y.toDouble()),
            PanZoomController.SCROLL_BEHAVIOR_AUTO
        )
    }
}
