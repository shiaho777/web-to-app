package com.webtoapp.util

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.toApkConfig
import com.webtoapp.core.host.html.LegacyHtml
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HtmlProjectHelperModuleTest {

    @Rule @JvmField
    val koinRule = KoinCleanupRule()

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `mjs files are classified as javascript`() {
        assertThat(HtmlProjectHelper.detectFileType("module.mjs")).isEqualTo(HtmlFileType.JS)
        assertThat(HtmlProjectHelper.detectFileType("MODULE.MJS")).isEqualTo(HtmlFileType.JS)
        assertThat(HtmlProjectHelper.detectFileType("app.js")).isEqualTo(HtmlFileType.JS)
    }

    @Test
    fun `projects with mjs scripts skip inlining and keep module references`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dir = temp.newFolder("module-project")
        val html = File(dir, "index.html").apply {
            writeText("""<html><head></head><body><script type="module" src="app.mjs"></script></body></html>""")
        }
        val mjs = File(dir, "app.mjs").apply { writeText("export const x = 1;") }
        val files = listOf(
            HtmlFile("index.html", html.absolutePath, HtmlFileType.HTML),
            HtmlFile("app.mjs", mjs.absolutePath, HtmlFileType.JS)
        )

        val saved = HtmlProjectHelper.processAndSaveFiles(context, files, "module-test-project")

        val savedHtml = saved.first { it.name == "index.html" }
        val content = File(savedHtml.path).readText()
        assertThat(content).contains("src=\"app.mjs\"")
        assertThat(content).doesNotContain("JS inlined")
        assertThat(saved.any { it.name == "app.mjs" }).isTrue()
    }

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun file(name: String, body: String): HtmlFile {
        val file = File(temp.root, name)
        file.parentFile?.mkdirs()
        file.writeText(body)
        return HtmlFile(name, file.path, HtmlProjectHelper.detectFileType(name))
    }

    private fun List<HtmlFile>.text(name: String = "index.html") = File(single { it.name == name }.path).readText()

    @Test
    fun `external scripts keep literal end tags order and execution attributes across saves`() = runTest {
        val js = """/* </script> */ window.result = '</ScRiPt >';"""
        val css = """body:after { content: "</style>"; }"""
        val head = """<link media="print" rel="stylesheet" href="quiz.css"><script defer src="second.js?v=2#x"></script>"""
        val body = """<script>const page = '</body>';</script><script async src='first.js'></script>"""
        val files = listOf(file("index.html", "<html><head>$head</head><body>$body</body></html>"),
            file("first.js", js), file("second.js", "window.started = true;"), file("quiz.css", css))
        val saved = HtmlProjectHelper.processAndSaveFiles(context, files, "literal")
        assertThat(saved.text()).contains(head)
        assertThat(saved.text()).contains(body)
        assertThat(saved.text()).doesNotContain("window.result")
        assertThat(saved.text()).doesNotContain("body:after")
        assertThat(saved.text("first.js")).isEqualTo(js)
        assertThat(saved.text("quiz.css")).isEqualTo(css)
        val edited = saved.map { if (it.name == "quiz.css") file("quiz.css", "body{color:red}") else it }
        val again = HtmlProjectHelper.processAndSaveFiles(context, edited, "edited", previous = saved)
        assertThat(again.text()).isEqualTo(saved.text())
        assertThat(again.text("quiz.css")).isEqualTo("body{color:red}")
    }

    @Test
    fun `only loose files are linked to the chosen entry and removed assets do not leave stale generated tags`() = runTest {
        val files = listOf(
            file("index.html", """<body><script src="index.js"></script></body>"""),
            file("sub/start.html", """<head></head><body><script>const text = "</body>";</script></body>"""),
            file("index.js", "window.home = 1"), file("A #.js", "window.a = 1"), file("b.js", "window.b = 2"),
            file("app.css", "body{}")
        )
        val saved = HtmlProjectHelper.processAndSaveFiles(context, files, "links", "sub/start.html")
        val page = saved.text("sub/start.html")
        assertThat(page).contains("""href="../app.css"""")
        assertThat(page).contains("""src="../A%20%23.js"""")
        assertThat(page.indexOf("A%20")).isLessThan(page.indexOf("../b.js"))
        assertThat(page).doesNotContain("index.js")
        assertThat(page).contains("""<script>const text = "</body>";</script>""")
        assertThat(saved.text()).doesNotContain("b.js")
        val again = HtmlProjectHelper.processAndSaveFiles(context, saved, "repeat", "sub/start.html")
        assertThat(again.text("sub/start.html")).isEqualTo(page)
        val removed = HtmlProjectHelper.processAndSaveFiles(context, saved.filterNot { it.name == "b.js" },
            "removed", "sub/start.html", saved)
        assertThat(removed.text("sub/start.html")).doesNotContain("b.js")
        assertThat(removed.text("sub/start.html")).contains("A%20")
    }

    @Test
    fun `module graph is not executed as extra classic scripts`() = runTest {
        val html = """<script type=module src=app.js></script>"""
        val saved = HtmlProjectHelper.processAndSaveFiles(context, listOf(
            file("index.html", html), file("app.js", "import './dep.js'"), file("dep.js", "export const n = 1")
        ), "module-js")
        assertThat(saved.text()).contains(html)
        assertThat(saved.text()).doesNotContain("dep.js")
        assertThat(saved.text("dep.js")).isEqualTo("export const n = 1")
        val app = WebApp(name = "Module", url = "", appType = AppType.HTML,
            htmlConfig = HtmlConfig(files = saved, loadMode = HtmlLoadMode.FILE))
        assertThat(app.toApkConfig("com.example.module", context).htmlUsesFileScheme).isFalse()
    }

    @Test
    fun `manual paths account for folders queries fragments and script data`() = runTest {
        val script = """<script>const s = '<script src="/fake.js">';</script>"""
        val saved = HtmlProjectHelper.processAndSaveFiles(context, listOf(
            file("index.html", """$script<script defer src="/scripts/app.js?v=1#x"></script><img src="//cdn.test/a.png">"""),
            file("app.js", "window.ok = true")
        ), "paths")
        assertThat(saved.text()).contains(script)
        assertThat(saved.text()).contains("""<script defer src="app.js?v=1#x"></script>""")
        assertThat(saved.text()).contains("https://cdn.test/a.png")
        assertThat(saved.text()).doesNotContain("data-webtoapp-asset")
    }

    @Test
    fun `old generated blocks are recognized by full content beyond a premature closing tag`() = runTest {
        val js = """/* </script> */ document.addEventListener("DOMContentLoaded", run);"""
        val css = """p:after { content: "</style>" }"""
        val author = "<script>keep()</script>"
        val html = "<style>\n/* Inlined CSS */\n$css\n</style>$author<script>\n/* Inlined JS */\n$js\n</script>"
        val files = listOf(file("index.html", html), file("app.js", js), file("app.css", css))
        val saved = HtmlProjectHelper.processAndSaveFiles(context, files, "legacy")
        assertThat(saved.text()).contains(author)
        assertThat(saved.text()).doesNotContain("Inlined")
        assertThat(saved.text()).contains("""src="app.js"""")
        assertThat(saved.text()).contains("""href="app.css"""")
        assertThat(saved.text()).doesNotContain("document.addEventListener")
        val orphan = html.substringAfter("</script> */")
        val repeated = html.replace("$author<script>", "$author*/$orphan<script>")
        assertThat(LegacyHtml(files).restore(repeated, "index.html")).isEqualTo(LegacyHtml(files).restore(html, "index.html"))
        val modified = html.replace("run);", "custom);")
        val unmatched = LegacyHtml(files).restore(modified, "index.html")
        assertThat(unmatched).contains("custom);")
    }

    @Test
    fun `old on disk wrapper is recovered before launch without changing sidecars or user scripts`() = runTest {
        val project = HtmlStorage.generateProjectId()
        val dir = File(context.filesDir, "html_projects/$project").apply { mkdirs() }
        val js = """/* </script> */ window.quiz = true;"""
        val old = """
            <script>
            /* Inlined JS */
            (function() {
                'use strict';

                function initApp() {
                    try {
            $js
                    } catch (e) {
                        console.error('[WebToApp] JS execution error:', e);
                    }
                }

                if (document.readyState === 'loading') {
                    document.addEventListener('DOMContentLoaded', initApp);
                } else {
                    initApp();
                }
            })();
            </script>
        """.trimIndent()
        val html = "<body><script>custom()</script>$old</body>"
        val files = listOf("index.html" to html, "quiz.js" to js).map { (name, text) ->
            val file = File(dir, name).apply { writeText(text) }
            HtmlFile(name, file.path, HtmlProjectHelper.detectFileType(name))
        }
        val app = WebApp(name = "Old", url = "", appType = AppType.HTML,
            htmlConfig = HtmlConfig(projectId = project, files = files))
        LegacyHtml.repair(context, app)
        val repaired = files.text()
        assertThat(repaired).isEqualTo("""<body><script>custom()</script><script src="quiz.js" data-webtoapp-asset></script></body>""")
        LegacyHtml.repair(context, app)
        assertThat(files.text()).isEqualTo(repaired)
        assertThat(files.text("quiz.js")).isEqualTo(js)
    }
}
