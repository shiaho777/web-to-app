package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.dao.withBuildOptions
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppDocumentsConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.GsonProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class AppDocumentsConfigTest {
    @Test
    fun defaultsAndInvalidSelectionsNeverEnableSharing() {
        val old = GsonProvider.gson.fromJson("{}", ApkExportConfig::class.java)
        assertThat(old.appDocuments.enabled).isFalse()
        assertThat(old.appDocuments.writable).isFalse()
        assertThat(old.appDocuments.effective("WEB")).isNull()
        val runtime = AppDocumentsConfig(enabled = true, shared = false, runtimeData = true, writable = true)
        assertThat(runtime.effective("WEB")).isNull()
        assertThat(runtime.effective("WORDPRESS")).isNull()
        assertThat(runtime.effective("MULTI_WEB")).isNull()
        assertThat(runtime.copy(logs = true).effective("WEB")).isEqualTo(
            runtime.copy(runtimeData = false, logs = true, writable = false)
        )
        for (type in listOf("NODEJS_APP", "PHP_APP", "GO_APP", "PYTHON_APP")) {
            assertThat(runtime.effective(type)).isEqualTo(runtime)
        }
    }

    @Test
    fun reEnablingRotatesTheGrantIdButOrdinaryUpdatesKeepIt() {
        val active = AppDocumentsConfig().withEnabled(true)
        val stored = GsonProvider.gson.fromJson(GsonProvider.gson.toJson(active), AppDocumentsConfig::class.java)
        assertThat(active.grantId).isNotEmpty()
        assertThat(stored.copy(title = "Other").withEnabled(true).grantId).isEqualTo(active.grantId)
        val reenabled = stored.withEnabled(false).withEnabled(true)
        assertThat(reenabled.grantId).isNotEmpty()
        assertThat(reenabled.grantId).isNotEqualTo(active.grantId)
    }

    @Test
    fun buildOptionsAndRestoredProjectsRetainTheEffectiveScope() {
        val sharing = AppDocumentsConfig(enabled = true, title = "Bookstore", writable = true,
            shared = false, downloads = true, runtimeData = true, logs = true)
        val options = ApkExportConfig().withBuildOptions(ApkExportConfig(appDocuments = sharing))
        assertThat(options.appDocuments).isEqualTo(sharing)
        val app = WebApp(name = "Test", url = "https://example.org", apkExportConfig = options)
        val json = ApkConfigJsonFactory.toShellConfigJson(app.toApkConfig("org.example.test"))
        val shell = GsonProvider.gson.fromJson(json, ShellConfig::class.java)
        assertThat(shell.appDocuments).isEqualTo(sharing.copy(runtimeData = false))
        assertThat(shell.toRestoredWebApp().apkExportConfig?.appDocuments).isEqualTo(shell.appDocuments)
    }
}
