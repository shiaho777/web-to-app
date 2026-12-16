package com.webtoapp.ui.webview

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.golang.GoRuntime
import com.webtoapp.core.nodejs.NodeRuntime
import com.webtoapp.core.port.PortManager
import com.webtoapp.core.shell.findStaticDocumentRoot
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.GoAppConfig
import com.webtoapp.data.model.NodeJsBuildMode
import com.webtoapp.data.model.NodeJsConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PreviewServerSessionTest {
    @get:Rule val files = TemporaryFolder()
    private val context = RuntimeEnvironment.getApplication()
    private val web = WebApp(name = "site", url = "https://example.org/")

    @Test
    fun unrelatedProjectsNeverEnterBackendPreview(): Unit = runBlocking {
        assertThat(AppType.entries.filter { it.hasPreviewServer() }).containsExactly(
            AppType.WORDPRESS, AppType.PHP_APP, AppType.PYTHON_APP, AppType.NODEJS_APP, AppType.GO_APP
        )
        val ports = PortManager.getAllAllocations()
        PreviewServerSession(context, web, { error("unexpected update") }, { error("unexpected creation") }).use {
            assertThat(it.start()).isNull()
        }
        assertThat(PortManager.getAllAllocations()).isEqualTo(ports)
    }

    @Test
    fun staticRootsPreserveBuildPriorityAndGoWebDirectory() {
        val root = files.newFolder()
        fun index(path: String) = File(root, path).also {
            it.mkdirs()
            File(it, "index.html").writeText("index")
        }
        assertThat(findStaticDocumentRoot(root)).isNull()
        val webDir = index("web")
        assertThat(findStaticDocumentRoot(root)).isNull()
        assertThat(findStaticDocumentRoot(root, includeWeb = true)).isEqualTo(webDir)
        val www = index("www")
        assertThat(findStaticDocumentRoot(root)).isEqualTo(www)
        assertThat(findStaticDocumentRoot(root, includeWeb = true)).isEqualTo(webDir)
        index("build")
        val dist = index("dist")
        assertThat(findStaticDocumentRoot(root)).isEqualTo(dist)
    }

    @Test
    fun configuredGoServerWinsOverPublicIndex(): Unit = runBlocking {
        val go = GoAppConfig(projectId = "mixed", binaryName = "server")
        val project = GoRuntime(context).getProjectDir(go.projectId)
        val public = File(project, "public").apply { mkdirs() }
        File(public, "index.html").writeText("static")
        val app = web.copy(appType = AppType.GO_APP, goAppConfig = go)
        val states = mutableListOf<ServerPreviewState>()
        val outcome = runCatching {
            PreviewServerSession(context, app, {
                states.add(it)
                if (it == GoAppPreviewState.StartingServer) throw CancellationException("stop before exec")
            }, {}).use { it.start() }
        }
        assertThat(outcome.exceptionOrNull()).isInstanceOf(CancellationException::class.java)
        assertThat(states).containsExactly(GoAppPreviewState.Starting, GoAppPreviewState.StartingServer).inOrder()
        val staticOnly = app.copy(goAppConfig = go.copy(binaryName = ""))
        PreviewServerSession(context, staticOnly, {}, {}).use {
            assertThat(URL(checkNotNull(it.start())).readText()).isEqualTo("static")
        }
    }

    @Test
    fun existingHtmlWinsOverStaleGeneratedPreviewUnlessStartupFailed() {
        val root = files.newFolder()
        val preview = File(root, "_preview_.html")
        preview.writeText("stale")
        File(root, "page.html").writeText("actual")
        assertThat(previewEntry(root, true) { error("unexpected generation") }).isEqualTo("page.html")
        assertThat(previewEntry(root, false) { "error page" }).isEqualTo(preview.name)
        assertThat(preview.readText()).isEqualTo("error page")
    }

    @Test
    fun staticNodeSessionServesRealFilesAndReleasesItsPortOnClose(): Unit = runBlocking {
        val node = NodeJsConfig(projectId = "static-site", buildMode = NodeJsBuildMode.STATIC)
        val root = NodeRuntime(context).getProjectDir(node.projectId)
        val dist = File(root, "dist").apply { mkdirs() }
        File(dist, "index.html").writeText("preview-content")
        val app = web.copy(appType = AppType.NODEJS_APP, nodejsConfig = node)
        val states = mutableListOf<ServerPreviewState>()
        val session = PreviewServerSession(context, app, { states.add(it) }, { error("unexpected creation") })
        val port = session.use {
            val url = URL(checkNotNull(it.start()))
            assertThat(url.readText()).isEqualTo("preview-content")
            assertThat(PortManager.isAllocated(url.port)).isTrue()
            url.port
        }
        session.close()
        assertThat(PortManager.isAllocated(port)).isFalse()
        assertThat(states).containsExactly(NodeJsAppPreviewState.Starting)
    }

    @Test
    fun missingProjectReportsTheCorrectFailureWithoutAllocatingPorts(): Unit = runBlocking {
        val ports = PortManager.getAllAllocations()
        val app = web.copy(appType = AppType.PYTHON_APP)
        val states = mutableListOf<ServerPreviewState>()
        PreviewServerSession(context, app, { states.add(it) }, {}).use {
            assertThat(it.start()).isNull()
        }
        assertThat(states.single()).isInstanceOf(PythonAppPreviewState.Error::class.java)
        assertThat(PortManager.getAllAllocations()).isEqualTo(ports)
    }

    @Test
    fun cancellationDoesNotBecomeAnErrorOverlay(): Unit = runBlocking {
        val app = web.copy(appType = AppType.GO_APP)
        var updates = 0
        val outcome = runCatching {
            PreviewServerSession(context, app, {
                updates++
                throw CancellationException("closed")
            }, {}).use { it.start() }
        }
        assertThat(outcome.exceptionOrNull()).isInstanceOf(CancellationException::class.java)
        assertThat(updates).isEqualTo(1)
    }
}
