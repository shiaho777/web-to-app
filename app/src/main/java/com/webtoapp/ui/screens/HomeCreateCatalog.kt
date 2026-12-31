package com.webtoapp.ui.screens

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import java.text.Normalizer
import java.util.Locale

internal enum class CreateGroup(val heading: () -> String) {
    Website(Strings::createFromUrl),
    File(Strings::createFromFiles),
    Server(Strings::createServerProjects)
}

internal enum class CreateRoute(
    val group: CreateGroup,
    val type: AppType?,
    val title: () -> String,
    val description: () -> String,
    private val keywords: String
) {
    Web(CreateGroup.Website, AppType.WEB, Strings::appTypeWeb, Strings::typeDescWeb, "url web website http https webview"),
    MultiWeb(CreateGroup.Website, AppType.MULTI_WEB, Strings::appTypeMultiWeb, Strings::typeDescMultiWeb, "url multiweb tabs"),
    Offline(CreateGroup.Website, null, Strings::websiteOfflinePack, Strings::typeDescOfflinePack, "url offline"),
    Html(CreateGroup.File, AppType.HTML, Strings::appTypeHtml, Strings::typeDescHtml, "index.html htm h5 zip"),
    Frontend(CreateGroup.File, AppType.FRONTEND, Strings::appTypeFrontend, Strings::typeDescFrontend, "frontend vue react vite angular nextjs nuxt svelte package.json dist zip github"),
    Gallery(CreateGroup.File, AppType.GALLERY, Strings::galleryApp, Strings::mediaCollectionHint, "gallery media jpg jpeg png mp4"),
    Widget(CreateGroup.File, null, Strings::desktopWidget, Strings::desktopWidgetHint, "widget appwidget"),
    Php(CreateGroup.Server, AppType.PHP_APP, Strings::appTypePhp, Strings::typeDescPhp, "index.php composer.json laravel thinkphp codeigniter slim zip"),
    WordPress(CreateGroup.Server, AppType.WORDPRESS, Strings::appTypeWordPress, Strings::typeDescWordPress, "wp wp-config.php"),
    Node(CreateGroup.Server, AppType.NODEJS_APP, Strings::appTypeNodeJs, Strings::typeDescNodeJs, "nodejs javascript express package.json server.js"),
    Python(CreateGroup.Server, AppType.PYTHON_APP, Strings::appTypePython, Strings::typeDescPython, "app.py main.py requirements.txt flask django fastapi tornado"),
    Go(CreateGroup.Server, AppType.GO_APP, Strings::appTypeGo, Strings::typeDescGo, "golang go.mod main.go gin fiber echo chi");

    fun available(advanced: Boolean) = advanced || group != CreateGroup.Server

    fun accepts(extension: String): Boolean = when (extension) {
        "htm", "html" -> this == Html
        "zip" -> this == Html || this == Frontend || this == Php
        "jpg", "jpeg", "png", "mp4" -> this == Gallery
        "php" -> this == Php
        "py" -> this == Python
        "go" -> this == Go
        "vue" -> this == Frontend
        else -> false
    }

    fun searchText(): String {
        val aliases = if (this == Gallery) "${Strings.createMediaApp} ${Strings.appTypeGallery}" else ""
        return "${group.heading()} ${title()} ${description()} $keywords $aliases".searchKey()
    }
}

private val separators = Regex("[._-]")
private val whitespace = Regex("\\s+")

private fun String.searchKey() = Normalizer.normalize(this, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT)
    .replace(separators, "")

internal class HomeCreateCatalog(advanced: Boolean) {
    val routes = CreateRoute.entries.filter { it.available(advanced) }
    private val index by lazy { routes.associateWith { it.searchText() } }

    fun search(query: String): List<CreateRoute> {
        val filename = query.trim().substringAfterLast('/').substringAfterLast('\\')
        val input = filename.searchKey()
        if (input.isEmpty()) return routes
        val exact = routes.filter { it.title().searchKey() == input }
        if (exact.isNotEmpty()) return exact
        val terms = input.split(whitespace)
        val matches = routes.filter { route -> terms.all { it in index.getValue(route) } }
        if (matches.isNotEmpty()) return matches
        val extension = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return routes.filter { it.accepts(extension) }
    }
}

internal val CreateRoute.runtime: RuntimeKind?
    get() = when (this) {
        CreateRoute.Php -> RuntimeKind.PHP
        CreateRoute.WordPress -> RuntimeKind.WORDPRESS
        CreateRoute.Node -> RuntimeKind.NODE
        CreateRoute.Python -> RuntimeKind.PYTHON
        CreateRoute.Go -> RuntimeKind.GO
        else -> null
    }

internal class CreateRuntimeStatus(private val abi: String, private val ready: Set<RuntimeKind>) {
    fun status(runtime: RuntimeKind): String {
        val required = if (runtime == RuntimeKind.WORDPRESS) {
            setOf(RuntimeKind.PHP, RuntimeKind.WORDPRESS, RuntimeKind.SQLITE)
        } else {
            setOf(runtime)
        }
        val missing = required - ready
        return when {
            missing.isEmpty() -> Strings.depStatusReady
            missing.any { !it.supported(abi) } -> Strings.runtimeUnavailable
            missing.size < required.size -> Strings.depSomeNotReady
            else -> Strings.depStatusNotInstalled
        }
    }
}
