package com.webtoapp.core.webview

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.SparseArray
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewStructure
import android.view.WindowInsets
import android.view.autofill.AutofillValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.WebView

open class AutofillWebView internal constructor(context: Context) : WebView(context) {
    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val content = webContentInsets(insets)
        val result = super.dispatchApplyWindowInsets(content)
        return if (result === content) insets else result
    }

    private val allowsSystemAutofill: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            importantForAutofill == View.IMPORTANT_FOR_AUTOFILL_YES

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    override fun onProvideAutofillVirtualStructure(structure: ViewStructure, flags: Int) {
        if (allowsSystemAutofill) super.onProvideAutofillVirtualStructure(structure, flags)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    override fun autofill(values: SparseArray<AutofillValue>) {
        if (allowsSystemAutofill) super.autofill(values)
    }
}

class WtaWebView(context: Context) : AutofillWebView(context) {
    internal var owner: WebViewManager? = null
    internal var logins: com.webtoapp.core.engine.WebViewLogins? = null
    internal var pageColors: PageColorObservation? = null
    internal var pageZoomCorrection: PageZoomCorrection? = null
    private var destroyed = false

    override fun destroy() {
        if (destroyed) return
        pageZoomCorrection = null
        destroyed = true
        try {
            owner?.discardWebView(this) ?: WebViewStreamRoutes.destroy(this)
        } finally {
            super.destroy()
        }
    }

    var siteId: String? = null
    internal var restoredStartUrl: String? = null
    internal var hasOpenedEditor = false
        private set

    var keepPlayingInBackground: Boolean = false

    internal var dispatchingActivationPrimer = false
    internal var lastInputWasPrimed = false
        private set

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            logins?.touch(!dispatchingActivationPrimer)
            lastInputWasPrimed = dispatchingActivationPrimer
            if (!dispatchingActivationPrimer) pageZoomCorrection = null
        }
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) lastInputWasPrimed = dispatchingActivationPrimer
        return super.dispatchKeyEvent(event)
    }

    val backgroundHold: BackgroundMediaHold = BackgroundMediaHold()

    private var backgroundInterfaceAdded = false

    fun ensureBackgroundInterface() {
        if (backgroundInterfaceAdded) return
        backgroundInterfaceAdded = true
        addJavascriptInterface(backgroundHold, BackgroundMediaScript.JS_INTERFACE)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        pageColors?.onVisibilityChanged(isShown && windowVisibility == View.VISIBLE)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        pageColors?.onVisibilityChanged(isShown && visibility == View.VISIBLE)
        if (keepPlayingInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
            return
        }
        super.onWindowVisibilityChanged(visibility)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(outAttrs)
        if (connection != null && outAttrs.inputType != android.text.InputType.TYPE_NULL) {
            hasOpenedEditor = true
        }
        if (resources.configuration.keyboard == Configuration.KEYBOARD_QWERTY) {
            outAttrs.imeOptions = stripEnterAction(outAttrs.imeOptions)
        }
        return connection
    }

    companion object {
        fun stripEnterAction(imeOptions: Int): Int =
            (imeOptions and EditorInfo.IME_MASK_ACTION.inv()) or
                EditorInfo.IME_ACTION_NONE or EditorInfo.IME_FLAG_NO_ENTER_ACTION
    }
}
