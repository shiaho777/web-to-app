package com.webtoapp.core.apkbuilder

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.python.PythonRuntime
import com.webtoapp.core.shell.StartupAssetIndex
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.PythonAppConfig
import com.webtoapp.data.model.WebApp
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PythonRuntimeExportTest {
    @Test
    fun runtimeAndProjectEncodingFilesKeepTheirOriginalNames() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(PythonDependencyManager.isPythonReady(context))
        val prefs = HostRuntimePrefs.getInstance(context)
        val advanced = prefs.advancedFeaturesEnabled()
        val tables = File(PythonDependencyManager.getPythonDir(context), "lib/tcl9.0/encoding")
            .listFiles().orEmpty().filter { it.isFile && it.extension == "enc" }
            .map { "tcl9.0/encoding/${it.name}" }.toSet()
        val id = UUID.randomUUID().toString()
        val root = PythonRuntime(context).getProjectDir(id).apply { mkdirs() }
        val fixture = InstrumentationRegistry.getArguments().containsKey("exportFixture")
        try {
            if (!advanced) prefs.setAdvancedFeaturesEnabled(true)
            File(root, "sample.enc").writeText("project encoding")
            for (version in 1..(if (fixture) 2 else 1)) {
                File(root, "app.py").writeText("""
                    import http.server, os, pathlib, sys
                    encoding = pathlib.Path(sys.prefix) / "lib/tcl9.0/encoding/ascii.enc"
                    assert pathlib.Path("sample.enc").read_text() == "project encoding"
                    tables = len(list(encoding.parent.glob("*.enc")))
                    assert tables == ${tables.size}
                    if tables:
                        assert encoding.read_bytes().startswith(b"# Encoding file")
                    class Handler(http.server.BaseHTTPRequestHandler):
                        def do_GET(self):
                            self.send_response(200)
                            self.send_header("Content-Type", "text/plain")
                            self.end_headers()
                            self.wfile.write(f"Python runtime v$version tables={tables}".encode())
                    http.server.HTTPServer(("127.0.0.1", int(os.environ["PORT"])), Handler).serve_forever()
                """.trimIndent())
                val app = WebApp(
                    name = "Python Encoding", appType = AppType.PYTHON_APP, url = "pythonapp://localhost",
                    pythonAppConfig = PythonAppConfig(
                        projectId = id, projectName = "Encoding", framework = "python", serverPort = 18602
                    ),
                    apkExportConfig = ApkExportConfig(
                        customPackageName = "org.example.wtapythonencoding", customVersionCode = version
                    )
                )
                val result = ApkBuilder(context).buildApk(app)
                check(result is BuildResult.Success) { result.toString() }
                ZipFile(result.apkFile).use { zip ->
                    for (directory in listOf("python_app", "python_runtime/lib")) {
                        val index = zip.getEntry("assets/${StartupAssetIndex.path(directory)}")
                        val assets = zip.getInputStream(index).use(StartupAssetIndex::read)
                        val encodings = assets.filter { it.path.endsWith(".enc") }
                        if (directory == "python_app") assertEquals("sample.enc", encodings.single().path)
                        else assertEquals(tables, encodings.map { it.path }.filter { it.startsWith("tcl9.0/encoding/") }.toSet())
                        for (item in encodings) {
                            assertEquals(false, item.encrypted)
                            assertNotNull(item.sha256)
                            assertNotNull(zip.getEntry("assets/$directory/${item.path}"))
                        }
                    }
                }
                if (fixture) result.apkFile.copyTo(File(context.cacheDir, "python-encoding-$version.apk"), overwrite = true)
            }
        } finally {
            root.deleteRecursively()
            if (!advanced) prefs.setAdvancedFeaturesEnabled(false)
        }
        Unit
    }
}
