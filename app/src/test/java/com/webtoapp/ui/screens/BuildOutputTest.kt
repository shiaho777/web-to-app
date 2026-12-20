package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.BuildResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.NotificationExportConfig
import com.webtoapp.data.model.NotificationType
import com.webtoapp.data.model.PublishedPerAppSigning
import com.webtoapp.data.model.WebApp
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class BuildOutputTest {
    @get:Rule val directory = TemporaryFolder()
    private val options = ApkExportConfig(notificationEnabled = true)
    private val app = WebApp(name = "Sample", url = "https://example.org", apkExportConfig = options)
    private val input = app.buildInput(options)

    private fun output(file: File) = BuildOutput(input, app, BuildResult.Success(file), input.packageName, "1.0 (1)")

    @Test
    fun retainedEngineSettingsDoNotTriggerDownloadsForBrowserProjects() {
        val embedded = app.copy(webViewConfig = app.webViewConfig.copy(forceHttp3 = true))
        assertThat(embedded.needsCronet).isTrue()
        for (mode in listOf(BrowserLaunchConfig.TWA, BrowserLaunchConfig.CUSTOM_TABS)) {
            val browser = embedded.copy(webViewConfig = embedded.webViewConfig.copy(browserLaunch = BrowserLaunchConfig(mode)))
            assertThat(browser.usesExternalBrowser).isTrue()
            assertThat(browser.needsCronet).isFalse()
            assertThat(browser.buildInput(options)).isNotEqualTo(embedded.buildInput(options))
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `only active channels with missing runtime inputs show a warning`() {
        assertThat(options.copy(notificationEnabled = false).notificationWarning()).isNull()
        assertThat(options.notificationWarning()).isEqualTo(Strings.notificationSelectChannel)
        for (type in listOf(NotificationType.POLLING, NotificationType.WEBSOCKET)) {
            val channel = NotificationExportConfig(type = type, pollUrl = " ", wsUrl = " ")
            assertThat(options.copy(notificationConfig = channel).notificationWarning()).isNotNull()
            val filled = channel.copy(pollUrl = "https://example.org", wsUrl = "wss://example.org")
            assertThat(options.copy(notificationConfig = filled).notificationWarning()).isNull()
        }
        val webApi = NotificationExportConfig(type = NotificationType.WEB_API)
        assertThat(options.copy(notificationConfig = webApi).notificationWarning()).isNull()
    }

    @Test
    fun `Firebase warning names the missing field and never includes credentials`() {
        val config = NotificationExportConfig(
            type = NotificationType.FCM,
            fcmProjectId = "project",
            fcmApplicationId = "app",
            fcmApiKey = "private-test-value"
        )
        assertThat(options.copy(notificationConfig = config).notificationWarning())
            .isEqualTo(Strings.notificationFieldMissing(Strings.notificationFcmSenderId))
        assertThat(options.copy(notificationConfig = config.copy(fcmSenderId = "123")).notificationWarning()).isNull()
    }

    @Test
    fun `persisting identity and timestamps leaves the same output current`() {
        val published = PublishedPerAppSigning(requireNotNull(input.packageName), "fingerprint")
        val pinned = app.copy(updatedAt = 2L, packageName = input.packageName)
        assertThat(pinned.buildInput(options.copy(publishedPerAppSigning = published))).isEqualTo(input)
    }

    @Test
    fun `changed settings or project content require a new build`() {
        assertThat(app.buildInput(options.copy(notificationEnabled = false))).isNotEqualTo(input)
        assertThat(app.buildInput(options.copy(engineType = "GECKOVIEW"))).isNotEqualTo(input)
        assertThat(app.buildInput(options.copy(customVersionCode = 2))).isNotEqualTo(input)
        assertThat(app.copy(url = "https://example.net").buildInput(options)).isNotEqualTo(input)
        assertThat(app.copy(packageName = "com.example.other").buildInput(options)).isNotEqualTo(input)
    }

    @Test
    fun `analysis is optional and missing or replaced files invalidate the output`() {
        val file = directory.newFile("sample.apk").apply { writeText("first") }
        val complete = output(file)
        assertThat(complete.available()).isTrue()
        file.appendText("new")
        assertThat(complete.available()).isFalse()
        val replacement = output(file)
        file.delete()
        assertThat(replacement.available()).isFalse()
    }

    @Test
    fun `early tap captures the request and duplicate taps cannot change the in-flight build`() = runTest {
        val session = BuildSession()
        val ready = CompletableDeferred<Unit>()
        val complete = output(directory.newFile().apply { writeText("apk") })
        val other = app.copy(name = "Other")
        session.request(app)
        session.request(other)
        session.run { request, progress ->
            assertThat(request).isEqualTo(app)
            progress(20)
            progress(18)
            ready.await()
            BuildStatus.Complete(complete)
        }
        runCurrent()
        session.request(other)
        session.run { _, _ -> error("duplicate build") }
        assertThat((session.status as BuildStatus.Running).percent).isEqualTo(20)
        ready.complete(Unit)
        runCurrent()
        assertThat((session.status as BuildStatus.Complete).output).isSameInstanceAs(complete)
        session.invalidate(output(directory.newFile()))
        assertThat(session.status).isInstanceOf(BuildStatus.Complete::class.java)
        session.invalidate(complete)
        assertThat(session.status).isNull()
    }

    @Test
    fun `completed build callbacks cannot advance a retry or report success before output validation`() = runTest {
        val session = BuildSession()
        val complete = output(directory.newFile().apply { writeText("apk") })
        lateinit var oldCallback: (Int) -> Unit
        session.request(app)
        session.run { _, progress ->
            oldCallback = progress
            BuildStatus.Complete(complete)
        }
        runCurrent()
        val verify = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        session.request(app)
        session.run { _, progress ->
            progress(10)
            verify.await()
            progress(100)
            done.await()
            BuildStatus.Complete(complete)
        }
        runCurrent()
        oldCallback(95)
        assertThat((session.status as BuildStatus.Running).percent).isEqualTo(10)
        verify.complete(Unit)
        runCurrent()
        assertThat((session.status as BuildStatus.Running).percent).isEqualTo(99)
        done.complete(Unit)
        runCurrent()
        assertThat((session.status as BuildStatus.Complete).output).isSameInstanceAs(complete)
    }

    @Test
    fun `a preparation error allows retry and dismissal only closes details`() = runTest {
        val session = BuildSession()
        session.request(app)
        session.run { _, _ -> error("runtime unavailable") }
        runCurrent()
        val failure = session.status as BuildStatus.Failed
        assertThat(failure.report.summary).contains("runtime unavailable")
        session.dismissFailure()
        assertThat((session.status as BuildStatus.Failed).showDetails).isFalse()
        session.request(app)
        assertThat(session.status).isInstanceOf(BuildStatus.Waiting::class.java)
    }
}
