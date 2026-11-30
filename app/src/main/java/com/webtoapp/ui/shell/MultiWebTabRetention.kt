package com.webtoapp.ui.shell

import androidx.compose.runtime.mutableStateListOf

internal class MultiWebTabRetention(private val liveTabLimit: Int) {
    val liveSites = mutableStateListOf<String>()
    private var lastSelectedSite: String? = null

    fun update(
        selected: String?,
        visibleSites: Set<String>,
        canEvict: (String) -> Boolean,
        saveAndEvict: (String) -> Boolean
    ) {
        visibleSites.forEach { id ->
            if (id !in liveSites) liveSites.add(id)
        }
        if (selected != null && selected != lastSelectedSite) {
            liveSites.remove(selected)
            liveSites.add(selected)
        }
        lastSelectedSite = selected

        trim(visibleSites, liveTabLimit, canEvict, saveAndEvict)
    }

    fun trim(
        visibleSites: Set<String>,
        limit: Int,
        canEvict: (String) -> Boolean,
        saveAndEvict: (String) -> Boolean
    ) {
        val candidates = liveSites.filter(canEvict)
        var toEvict = candidates.size - limit
        for (id in candidates) {
            if (toEvict <= 0) break
            if (id != lastSelectedSite && id !in visibleSites && saveAndEvict(id)) {
                liveSites.remove(id)
                toEvict--
            }
        }
    }
}
