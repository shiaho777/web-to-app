package com.webtoapp.core.webview

import android.app.Activity
import android.util.SparseArray
import android.view.View
import android.view.ViewStructure
import android.view.autofill.AutofillValue
import android.webkit.WebView
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWebView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WebViewUnitTestApplication::class)
class SystemAutofillTest {
    @Implements(WebView::class)
    class PlatformWebView : ShadowWebView() {
        var structures = 0
        var fills = 0

        @Implementation
        fun onProvideAutofillVirtualStructure(structure: ViewStructure, flags: Int) {
            structures++
        }

        @Implementation
        fun autofill(values: SparseArray<AutofillValue>) {
            fills++
        }
    }

    @Test
    @Config(shadows = [PlatformWebView::class])
    fun disabledViewsRejectEvenExplicitPlatformRequestsForVirtualFieldsAndFills() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val structure = Class.forName("android.app.assist.AssistStructure\$ViewNodeBuilder")
            .getConstructor().newInstance() as ViewStructure
        val page = WtaWebView(context)
        val popup = AutofillWebView(context)
        var expected = 0
        for (enabled in listOf(false, true, false)) {
            SystemAutofill.configure(page, enabled)
            SystemAutofill.inherit(popup, page)
            if (enabled) expected++
            for (view in listOf(page, popup)) {
                view.onProvideAutofillVirtualStructure(structure, View.AUTOFILL_FLAG_INCLUDE_NOT_IMPORTANT_VIEWS)
                view.autofill(SparseArray<AutofillValue>())
                val platform = Shadow.extract<PlatformWebView>(view)
                assertThat(platform.structures).isEqualTo(expected)
                assertThat(platform.fills).isEqualTo(expected)
            }
        }
    }

    @Test
    fun webViewAndLoginPopupFollowTheSettingWhenReconfigured() {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            val activity = controller.get()
            val webView = WtaWebView(activity)
            val popup = AutofillWebView(activity)
            val manager = WebViewManager(activity, AdBlocker())
            activity.setContentView(webView)
            for (enabled in listOf(false, true, false)) {
                SystemAutofill.configureWindow(activity.window, enabled)
                manager.configureWebView(
                    webView, WebViewConfig(systemAutofillEnabled = enabled), NoopWebViewCallbacks,
                    pluginsEnabled = false
                )
                SystemAutofill.inherit(popup, webView)
                val excluded = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                assertThat(activity.window.decorView.importantForAutofill)
                    .isEqualTo(if (enabled) View.IMPORTANT_FOR_AUTOFILL_AUTO else excluded)
                assertThat(webView.importantForAutofill)
                    .isEqualTo(if (enabled) View.IMPORTANT_FOR_AUTOFILL_YES else excluded)
                assertThat(popup.importantForAutofill).isEqualTo(webView.importantForAutofill)
            }
        }
    }

    @Test
    @Config(sdk = [24])
    fun olderAndroidDoesNotCallAutofillApis() {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            val activity = controller.get()
            val webView = WtaWebView(activity)
            SystemAutofill.configureWindow(activity.window, true)
            SystemAutofill.configure(webView, true)
            SystemAutofill.inherit(AutofillWebView(activity), webView)
        }
    }
}
