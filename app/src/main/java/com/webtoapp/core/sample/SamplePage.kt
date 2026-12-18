package com.webtoapp.core.sample

import java.io.File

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

    fun write(directory: File, read: (String) -> String) {
        val modules = when (id) {
            "nodejs-express", "php-slim" -> listOf("tasks", id)
            "nodejs-fastify", "go-fiber", "go-echo" -> listOf("monitor", id)
            "nodejs-koa", "php-laravel" -> listOf("editor", id)
            "wp-blog", "wp-portfolio", "wp-woocommerce" -> listOf("collection", id)
            "docs-hexo", "docs-mkdocs", "docs-vitepress" -> listOf(id, "reader")
            else -> listOf(id)
        }
        val direction = if (language == "ar") "rtl" else "ltr"
        val target = File(directory, page)
        if (id.startsWith("nodejs-")) File(directory, "http.js").writeText(read("http.js"))
        val parent = checkNotNull(target.parentFile)
        parent.mkdirs()
        val vendor = when (id) {
            "vue-demo", "react-demo" -> {
                File(parent, "runtime.js").writeText(read("$id.runtime.js"))
                File(parent, "NOTICE.txt").writeText(read("$id.notice.txt"))
                "<script src=\"./runtime.js\"></script>"
            }
            else -> ""
        }
        val scripts = (listOf("base") + modules).joinToString("\n") { read("$it.js") }
        val css = read("ivory.css")
        fun html(bootstrap: String) = """
            |<!doctype html>
            |<html lang="$language" dir="$direction">
            |<head>
            |<meta charset="utf-8">
            |<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
            |<meta name="theme-color" content="#ecede7">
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

        target.writeText(html("$vendor\n<script>\n(() => {\n\"use strict\";\n$scripts\n})()\n</script>"))
        if (frontend) {
            val imports = when (id) {
                "vue-demo" -> "import * as Vue from 'vue'"
                "react-demo" -> "import * as React from 'react'\nimport * as ReactDOM from 'react-dom/client'"
                else -> ""
            }
            File(directory, "index.html").writeText(html("""<script type="module" src="./main.js"></script>"""))
            File(directory, "main.js").writeText("$imports\n$scripts")
            File(directory, "vite.config.js").writeText("export default { base: './' }\n")
            if (vendor.isNotEmpty()) {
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
}
