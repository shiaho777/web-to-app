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
            val progress = mutableListOf<Boolean>()
            val transfer = scope.async {
                consent.runDownload({ declined = true }, { progress.add(it) }) {
                    DependencyDownloadEngine.downloadFileWithFallback(
                        listOf("https://example.org/node", "https://example.com/node"),
                        File(activity.cacheDir, "node.zip"), "Node.js", activity, retryDelayMs = 0,
                        fetch = { _, _ ->
                            assertThat(progress.last()).isTrue()
                            requests++
                            if (requests == 1) DependencyDownloadEngine.Outcome.SLOW else DependencyDownloadEngine.Outcome.SUCCESS
                        }
                    )
                }
            }
            idle()
            if (BuildConfig.FDROID) {
                assertThat(requests).isEqualTo(0)
                assertThat(progress).doesNotContain(true)
                val dialog: AlertDialog = ShadowAlertDialog.getLatestAlertDialog()
                val button = if (allow) DialogInterface.BUTTON_POSITIVE else DialogInterface.BUTTON_NEGATIVE
                dialog.getButton(button).performClick()
                idle()
                if (!allow) assertThat(DependencyDownloadEngine.state.value).isEqualTo(DependencyDownloadEngine.State.Idle)
            }
            val expected = allow || !BuildConfig.FDROID
            assertThat(progress.last()).isFalse()
            assertThat(progress.contains(true)).isEqualTo(expected)
            assertThat(declined).isEqualTo(!expected)
            assertThat(requests).isEqualTo(if (expected) 2 else 0)
            assertThat(transfer.isCompleted).isTrue()
            assertThat(runBlocking { transfer.await() }).isEqualTo(expected)
        }
        consent.onActivityPaused(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun componentPromptsNeverCompeteWithProgressEvenAfterCancelAndRetry() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        consent.onActivityResumed(activity)
        try {
            for (approveSecond in listOf(false, true)) {
                var visible = false
                var declined = false
                val fetched = mutableListOf<String>()
                val transfer = scope.async {
                    consent.runDownload({ declined = true }, { visible = it }) {
                        for (component in listOf("PHP", "WordPress")) {
                            if (!consent.allowed(component)) return@runDownload false
                            assertThat(visible).isTrue()
                            assertThat(ShadowAlertDialog.getLatestAlertDialog()?.isShowing).isNotEqualTo(true)
                            fetched.add(component)
                        }
                        true
                    }
                }
                idle()
                if (BuildConfig.FDROID) {
                    for (component in listOf("PHP", "WordPress")) {
                        val dialog = ShadowAlertDialog.getLatestAlertDialog()
                        assertThat(dialog.isShowing).isTrue()
                        assertThat(shadowOf(dialog).message.toString()).contains(component)
                        assertThat(visible).isFalse()
                        val allow = component == "PHP" || approveSecond
                        dialog.getButton(if (allow) DialogInterface.BUTTON_POSITIVE else DialogInterface.BUTTON_NEGATIVE).performClick()
                        idle()
                    }
                } else {
                    assertThat(ShadowAlertDialog.getLatestAlertDialog()).isNull()
                }
                val success = approveSecond || !BuildConfig.FDROID
                assertThat(transfer.isCompleted).isTrue()
                assertThat(runBlocking { transfer.await() }).isEqualTo(success)
                assertThat(fetched).hasSize(if (success) 2 else 1)
                assertThat(declined).isEqualTo(!success)
                assertThat(visible).isFalse()
            }
        } finally {
            consent.onActivityPaused(activity)
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun cancellationClearsProgressAndDismissesPendingConsent() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        consent.onActivityResumed(activity)
        try {
            for (cancelDuringPrompt in listOf(true, false)) {
                var visible = false
                val transfer = scope.async {
                    consent.runDownload({ error("unexpected refusal") }, { visible = it }) {
                        if (!consent.allowed("Python")) return@runDownload false
                        kotlinx.coroutines.awaitCancellation()
                    }
                }
                idle()
                if (BuildConfig.FDROID && !cancelDuringPrompt) {
                    ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick()
                    idle()
                }
                assertThat(visible).isEqualTo(!BuildConfig.FDROID || !cancelDuringPrompt)
                transfer.cancel()
                idle()
                assertThat(transfer.isCancelled).isTrue()
                assertThat(visible).isFalse()
                assertThat(ShadowAlertDialog.getLatestAlertDialog()?.isShowing).isNotEqualTo(true)
            }
        } finally {
            consent.onActivityPaused(activity)
            controller.pause().stop().destroy()
        }
    }
}
