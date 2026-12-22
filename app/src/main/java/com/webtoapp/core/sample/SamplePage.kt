package com.webtoapp.core.sample

import android.content.Context
import com.webtoapp.util.sha256
import java.io.File

internal fun Context.readSampleUi(name: String): String =
    assets.open("sample_projects/ui/$name").bufferedReader().use { it.readText() }

internal class SamplePage(projectId: String) {
    val id = projectId.removeSuffix("-en").removeSuffix("-ar")
    private val language = when (projectId.removePrefix(id)) {
        "" -> "zh"
        "-en" -> "en"
        "-ar" -> "ar"
        else -> error("Invalid sample locale")
    }
    private val theme = when (id) {
        "wp-blog" -> "flavor-blog"
        "wp-portfolio" -> "flavor-portfolio"
        "wp-woocommerce" -> "flavor-shop"
        else -> null
    }
    private val page = when (id) {
        "vue-demo", "react-demo", "vite-vanilla", "leaflet-bench-finder" -> "dist/index.html"
        "docs-hexo", "docs-mkdocs", "docs-vitepress" -> "index.html"
        "wp-blog", "wp-portfolio", "wp-woocommerce" -> "wp-content/themes/$theme/page.html"
        "go-echo", "go-gin", "go-fiber", "nodejs-express", "nodejs-fastify", "nodejs-koa",
        "python-flask", "python-fastapi", "python-django", "php-vanilla", "php-laravel", "php-slim" -> "sample.html"
        else -> error("Unknown sample $id")
    }
    private val frontend = id in listOf("vue-demo", "react-demo", "vite-vanilla")
    val pageOnly = id in listOf("leaflet-bench-finder", "docs-hexo", "docs-vitepress")

    fun isComplete(directory: File): Boolean {
        val required = when (id) {
            "vue-demo", "react-demo" -> listOf("dist/runtime.js", "dist/NOTICE.txt", "package.json", "index.html")
            "vite-vanilla" -> listOf("package.json", "index.html")
            "php-vanilla" -> listOf("index.php")
            "php-laravel" -> listOf("public/index.php", "routes/web.php")
            "php-slim" -> listOf("public/index.php")
            "python-flask" -> listOf("app.py")
            "python-fastapi" -> listOf("main.py")
            "python-django" -> listOf("manage.py", "mysite/views.py", "mysite/models.py")
            "docs-hexo" -> listOf("archives/index.html")
            "docs-vitepress" -> listOf(".vitepress/config.json")
            else -> when {
                id.startsWith("nodejs-") -> listOf("http.js", "server.js", "package.json")
                id.startsWith("go-") -> listOf("main.go", "go.mod", "go.sum")
                theme != null -> listOf("index.php", "style.css").map { "wp-content/themes/$theme/$it" }
                else -> emptyList()
            }
        }
        val sources = if (frontend) listOf("main.js", "vite.config.js") else emptyList()
        return (required + sources + page).all { File(directory, it).length() > 0 }
    }

    private val usesRuntime = id == "vue-demo" || id == "react-demo"

    private fun scripts(read: (String) -> String): String {
        val modules = when (id) {
            "nodejs-express", "php-slim" -> listOf("tasks", id)
            "nodejs-fastify", "go-fiber", "go-echo" -> listOf("monitor", id)
            "nodejs-koa", "php-laravel" -> listOf("editor", id)
            "wp-blog", "wp-portfolio", "wp-woocommerce" -> listOf("collection", id)
            "docs-hexo", "docs-mkdocs", "docs-vitepress" -> listOf(id, "reader")
            else -> listOf(id)
        }
        return (listOf("base") + modules).joinToString("\n") { read("$it.js") }
    }

    private fun html(colors: SampleColors, css: String, bootstrap: String): String {
        val direction = if (language == "ar") "rtl" else "ltr"
        return """
            |<!doctype html>
            |<html lang="$language" dir="$direction">
            |<head>
            |<meta charset="utf-8">
            |<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
            |${colors.head}
            |<title>$id</title>
            |<style>$css</style>
            |</head>
            |<body data-project="$id">
            |<main id="app"></main>
            |<div id="notice" role="status"></div>
            |$bootstrap
            |</body>
            |</html>
        """.trimMargin()
    }

    private fun render(colors: SampleColors, css: String, scripts: String): String {
        val vendor = if (usesRuntime) """<script src="./runtime.js"></script>""" else ""
        val bootstrap = "$vendor\n<script>\n(() => {\n\"use strict\";\n$scripts\n})()\n</script>"
        return html(colors, css, bootstrap)
    }

    fun write(directory: File, colors: SampleColors, read: (String) -> String) {
        val target = File(directory, page)
        if (id.startsWith("nodejs-")) File(directory, "http.js").writeText(read("http.js"))
        val parent = checkNotNull(target.parentFile)
        parent.mkdirs()
        if (usesRuntime) {
            File(parent, "runtime.js").writeText(read("$id.runtime.js"))
            File(parent, "NOTICE.txt").writeText(read("$id.notice.txt"))
        }
        val css = read("sample.css")
        val scripts = scripts(read)
        target.writeText(render(colors, css, scripts))
        if (frontend) {
            val imports = when (id) {
                "vue-demo" -> "import * as Vue from 'vue'"
                "react-demo" -> "import * as React from 'react'\nimport * as ReactDOM from 'react-dom/client'"
                else -> ""
            }
            File(directory, "index.html").writeText(html(colors, css, """<script type="module" src="./main.js"></script>"""))
            File(directory, "main.js").writeText("$imports\n$scripts")
            File(directory, "vite.config.js").writeText("export default { base: './' }\n")
            if (usesRuntime) {
                File(parent, "NOTICE.txt").copyTo(File(directory, "public/NOTICE.txt"), overwrite = true)
            }
        }
        if (id == "docs-vitepress") {
            File(directory, ".vitepress/config.json").apply {
                checkNotNull(parentFile).mkdirs()
                writeText("{}")
            }
        }
        if (id == "docs-hexo") {
            File(directory, "archives/index.html").apply {
                checkNotNull(parentFile).mkdirs()
                writeText(target.readText())
            }
        }
    }

    companion object {
        private const val DEFAULT_LOCALE = """<html lang="zh" dir="ltr">"""
        private val locales = setOf(
            DEFAULT_LOCALE,
            """<html lang="en" dir="ltr">""",
            """<html lang="ar" dir="rtl">"""
        )

        fun upgradeV7(context: Context, html: String, colors: SampleColors): String? {
            val locale = html.lineSequence().drop(1).firstOrNull() ?: return null
            if (locale !in locales) return null
            val digest = html.replaceFirst(locale, DEFAULT_LOCALE).sha256()
            context.readSampleUi("pages-v7.sha256").lineSequence()
                .firstOrNull { it.startsWith("$digest  ") } ?: return null
            val css = html.substringAfter("<style>").substringBefore("</style>")
            return html.replaceFirst(css, context.readSampleUi("sample.css"))
                .replaceFirst("""<meta name="theme-color" content="#ecede7">""", colors.head)
        }
    }
}
