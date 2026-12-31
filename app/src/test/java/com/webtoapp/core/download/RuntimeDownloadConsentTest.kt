package com.webtoapp.core.download

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.DialogInterface
import android.os.Looper
import com.google.common.truth.Truth.assertThat
import com.webtoapp.BuildConfig
import com.webtoapp.core.nodejs.NodeDependencyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class RuntimeDownloadConsentTest {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val consent = RuntimeDownloadConsent

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun onlyFdroidRequiresAForegroundActivity() {
        assertThat(runBlocking { consent.allowed("Node.js") }).isEqualTo(!BuildConfig.FDROID)
        assertThat(runBlocking { consent.allowed("Node.js", false) }).isTrue()
        assertThat(runBlocking { consent.allowed("Node.js", true) }).isFalse()
    }

    @Test
    fun dismissAndActivityStopDoNotGrantApproval() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        consent.onActivityResumed(activity)
        for (close in listOf("dismiss", "stop", "negative", "positive")) {
            val result = scope.async { consent.allowed("Node.js", true) }
            idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertThat(dialog.isShowing).isTrue()
            assertThat(shadowOf(dialog).message.toString()).contains("F-Droid")
            assertThat(shadowOf(dialog).message.toString()).contains("Node.js")
            assertThat(result.isCompleted).isFalse()
            when (close) {
                "dismiss" -> dialog.cancel()
                "stop" -> consent.onActivityStopped(activity)
                "negative" -> dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
                "positive" -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            }
            idle()
            assertThat(result.isCompleted).isTrue()
            assertThat(runBlocking { result.await() }).isEqualTo(close == "positive")
        }
        consent.onActivityPaused(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun cachedNodeRuntimeWorksWithoutForegroundOrConsent() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val node = NodeDependencyManager
        val library = File(node.getNodeDir(context), node.NODE_BINARY_NAME)
        library.writeBytes(byteArrayOf(1))
        node.writeRuntimeStamp(context)
        assertThat(node.isNodeReady(context)).isTrue()
        assertThat(runBlocking { node.downloadNodeRuntime(context) }).isTrue()
        assertThat(library.readBytes()).isEqualTo(byteArrayOf(1))
        assertThat(ShadowAlertDialog.getLatestAlertDialog()).isNull()
    }

    @Test
    fun transportRunsOnlyAfterApprovalAndRetriesDoNotReprompt() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        consent.onActivityResumed(activity)
        for (allow in listOf(false, true)) {
            var requests = 0
            var declined = false
            val transfer = scope.async {
                consent.runDownload({ declined = true }) {
                    DependencyDownloadEngine.downloadFileWithFallback(
                        listOf("https://example.org/node", "https://example.com/node"),
                        File(activity.cacheDir, "node.zip"), "Node.js", activity, retryDelayMs = 0,
                        fetch = { _, _ ->
                            requests++
                            if (requests == 1) DependencyDownloadEngine.Outcome.SLOW else DependencyDownloadEngine.Outcome.SUCCESS
                        }
                    )
                }
            }
            idle()
            if (BuildConfig.FDROID) {
                assertThat(requests).isEqualTo(0)
                val dialog: AlertDialog = ShadowAlertDialog.getLatestAlertDialog()
                val button = if (allow) DialogInterface.BUTTON_POSITIVE else DialogInterface.BUTTON_NEGATIVE
                dialog.getButton(button).performClick()
                idle()
                if (!allow) assertThat(DependencyDownloadEngine.state.value).isEqualTo(DependencyDownloadEngine.State.Idle)
            }
            val expected = allow || !BuildConfig.FDROID
            assertThat(declined).isEqualTo(!expected)
            assertThat(requests).isEqualTo(if (expected) 2 else 0)
            assertThat(transfer.isCompleted).isTrue()
            assertThat(runBlocking { transfer.await() }).isEqualTo(expected)
        }
        consent.onActivityPaused(activity)
        controller.pause().stop().destroy()
    }
}
