package com.webtoapp.data.home

import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.AppType
import java.io.Serializable
import java.text.Normalizer
import java.util.Locale

internal enum class ProjectFeature {
    ACTIVATION, AD_BLOCK, ANNOUNCEMENT;

    fun enabled(app: WebAppSummary): Boolean = when (this) {
        ACTIVATION -> app.activationEnabled
        AD_BLOCK -> app.adBlockEnabled
        ANNOUNCEMENT -> app.announcementEnabled
    }
}

internal data class ProjectFilter(
    val types: Set<AppType> = emptySet(),
    val features: Set<ProjectFeature> = emptySet()
) : Serializable {
    val active get() = types.isNotEmpty() || features.isNotEmpty()

    fun matches(app: WebAppSummary) =
        (types.isEmpty() || app.appType in types) && features.all { it.enabled(app) }

    fun toggle(type: AppType) = copy(types = types.toggle(type))
    fun toggle(feature: ProjectFeature) = copy(features = features.toggle(feature))

    private fun <T> Set<T>.toggle(value: T) = if (value in this) this - value else this + value
}

internal class HomeFilterCounts(candidates: List<WebAppSummary>, filter: ProjectFilter) {
    val total = candidates.count(filter::matches)
    val types = candidates.asSequence()
        .filter { app -> filter.features.all { it.enabled(app) } }
        .groupingBy { it.appType }
        .eachCount()
    val features = ProjectFeature.entries.associateWith { feature ->
        candidates.count { app -> filter.matches(app) && feature.enabled(app) }
    }
}

internal class HomeProjectIndex(
    private val apps: List<WebAppSummary>,
    private val categories: Map<Long?, String> = emptyMap(),
    private val types: Map<AppType, String> = emptyMap(),
    private val features: Map<ProjectFeature, String> = emptyMap(),
    private val phonetics: ((String) -> String)? = null
) {
    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

    private val documents by lazy {
        apps.map { app ->
            normalize(buildString {
                appendLine(app.name)
                phonetics?.let {
                    appendLine(it(app.name))
                    appendLine(it(categories[app.categoryId].orEmpty()))
                }
                appendLine(app.url)
                appendLine(categories[app.categoryId].orEmpty())
                appendLine(types[app.appType].orEmpty())
                for ((feature, label) in features) if (feature.enabled(app)) appendLine(label)
            })
        }
    }

    fun search(query: String): List<WebAppSummary> {
        if (query.isBlank()) return apps
        val words = normalize(query).trim().split(Regex("\\s+"))
        return apps.filterIndexed { index, _ -> words.all(documents[index]::contains) }
    }
}

internal class HomeProjects(matches: List<WebAppSummary>, filter: ProjectFilter) {
    constructor(sorted: List<WebAppSummary>, query: String) : this(HomeProjectIndex(sorted).search(query), ProjectFilter())

    private val results = if (filter.active) matches.filter(filter::matches) else matches

    val counts = results.groupingBy { it.categoryId ?: -1L }.eachCount() + (0L to results.size)

    fun visible(category: Long?): List<WebAppSummary> = results.inCategory(category)
}

internal fun List<WebAppSummary>.inCategory(category: Long?): List<WebAppSummary> =
    if (category == null) this else filter { (it.categoryId ?: -1L) == category }

internal class HomeSelection(sorted: List<WebAppSummary>, ids: Set<Long>, visible: List<WebAppSummary>) {
    val apps = if (ids.isEmpty()) emptyList() else sorted.filter { it.id in ids }
    private val visibleIds = if (apps.isEmpty()) emptySet() else visible.mapTo(hashSetOf()) { it.id }
    val outside = apps.filterNot { it.id in visibleIds }
    val inside = apps.filter { it.id in visibleIds }
    val allVisibleSelected = visible.isNotEmpty() && inside.size == visible.size

    fun retained(excluded: Set<Long>): LongArray = apps.filterNot { it.id in excluded }.map { it.id }.toLongArray()
}

internal fun Set<Long>.toggleVisible(visible: List<WebAppSummary>): Set<Long> {
    val ids = visible.mapTo(mutableSetOf()) { it.id }
    return if (containsAll(ids)) this - ids else this + ids
}
