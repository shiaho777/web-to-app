package com.webtoapp.ui.webview

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.ui.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAppTask

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WebViewDocumentLaunchTest {

    @Test
    fun `preview documents preserve legacy session keys and fall back to their own uri`() {
        val uri = Uri.parse("webtoapp://preview/app/7")
        val current = Intent(Intent.ACTION_VIEW, uri)
        val legacy = Intent(current).putExtra("wta_preview_session", "legacy-7")
        assertThat(WebViewActivity.sessionKeyForDocument(legacy)).isEqualTo("legacy-7")
        assertThat(WebViewActivity.sessionKeyForDocument(current)).isEqualTo(uri.toString())
        assertThat(WebViewActivity.sessionKeyForDocument(Intent())).isNull()
    }

    @Test
    fun `same document reuses its recents task`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = Uri.parse("webtoapp://webapp/7")
        val intent = WebViewActivity.buildLaunchIntent(
            context,
            separateTasks = true,
            documentUri = uri
        ) {}

        assertThat(intent.component?.className).contains("WebViewDocumentActivity")
        assertThat(intent.data).isEqualTo(uri)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_DOCUMENT).isNotEqualTo(0)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK).isEqualTo(0)

        for (policy in PreviewTrust.entries) {
            val component = ComponentName(context, policy.activity(document = true))
            val info = context.packageManager.getActivityInfo(component, 0)
            assertThat(info.documentLaunchMode).isEqualTo(ActivityInfo.DOCUMENT_LAUNCH_INTO_EXISTING)
            assertThat(info.flags and ActivityInfo.FLAG_AUTO_REMOVE_FROM_RECENTS).isNotEqualTo(0)
        }
    }

    @Test
    fun `startup removes only empty preview documents across all trust policies`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(ActivityManager::class.java)!!
        fun task(intent: Intent, count: Int): ActivityManager.AppTask =
            ShadowAppTask.newInstance().also {
                shadowOf(it).setTaskInfo(ActivityManager.RecentTaskInfo().apply {
                    baseIntent = intent
                    numActivities = count
                })
            }

        val stale = PreviewTrust.entries.map { task(Intent(context, it.activity(document = true)), 0) }
        val keep = PreviewTrust.entries.flatMap { policy ->
            listOf(
                task(Intent(context, policy.activity(document = true)), 1),
                task(Intent(context, policy.activity(document = false)), 0)
            )
        } + listOf(
            task(Intent(context, MainActivity::class.java), 0),
            task(WebViewActivity.buildShortcutLaunchIntent(context, 42L), 1),
            task(Intent().setClassName("other.package", WebViewDocumentActivity::class.java.name), 0),
            task(Intent(), 0)
        )
        shadowOf(manager).setAppTasks(keep + stale)

        WebViewDocumentActivity.removeEmptyDocumentTasks(context)

        stale.forEach { assertThat(shadowOf(it).isFinishedAndRemoved).isTrue() }
        keep.forEach { assertThat(shadowOf(it).isFinishedAndRemoved).isFalse() }
    }

    @Test
    fun `desktop shortcut always opens one document task for that app`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = WebViewActivity.buildShortcutLaunchIntent(context, 42L)

        assertThat(intent.component?.className).isEqualTo(WebViewDocumentActivity::class.java.name)
        assertThat(intent.data).isEqualTo(Uri.parse("webtoapp://webapp/42"))
        assertThat(intent.getLongExtra("app_id", -1L)).isEqualTo(42L)
        assertThat(intent.getBooleanExtra(WebViewActivity.EXTRA_SHORTCUT_TASK, false)).isTrue()
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_DOCUMENT).isNotEqualTo(0)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK).isEqualTo(0)
        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = true,
                isTaskRoot = false,
                intent = intent,
            )
        ).isFalse()
    }

    @Test
    fun `old shortcut stacked on the builder detaches onto a document task`() {
        val stacked = Intent().apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("app_id", 7L)
        }
        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = false,
                isTaskRoot = false,
                intent = stacked,
            )
        ).isTrue()
    }

    @Test
    fun `switch off launches the shared singleTask preview`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = WebViewActivity.buildLaunchIntent(
            context,
            separateTasks = false,
            documentUri = Uri.parse("webtoapp://webapp/7")
        ) {
            putExtra("app_id", 7L)
        }

        assertThat(intent.component?.className).isEqualTo(WebViewActivity::class.java.name)
        assertThat(intent.data).isNull()
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_DOCUMENT).isEqualTo(0)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP).isNotEqualTo(0)
        assertThat(intent.getBooleanExtra(WebViewActivity.EXTRA_SHARED_TASK_PREVIEW, false)).isTrue()
    }

    @Test
    fun `switch-off preview stacked on the builder never detaches`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = WebViewActivity.buildLaunchIntent(context, separateTasks = false) {
            putExtra("app_id", 7L)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = false,
                isTaskRoot = false,
                intent = intent,
            )
        ).isFalse()
    }

    @Test
    fun `in-app preview and a task-root launch stay put`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val inApp = WebViewActivity.buildLaunchIntent(context, separateTasks = false) {
            putExtra("app_id", 7L)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = false,
                isTaskRoot = false,
                intent = inApp,
            )
        ).isFalse()

        val coldStart = Intent().apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("app_id", 7L)
        }
        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = false,
                isTaskRoot = true,
                intent = coldStart,
            )
        ).isFalse()

        val preview = Intent().apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("app_id", 7L)
            putExtra("preview_app_json", "{}")
        }
        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = false,
                isTaskRoot = false,
                intent = preview,
            )
        ).isFalse()

        val noApp = Intent().apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        assertThat(
            WebViewActivity.shouldDetachExternalLaunch(
                isDocumentActivity = false,
                isTaskRoot = false,
                intent = noApp,
            )
        ).isFalse()
    }
}
