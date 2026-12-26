package com.webtoapp.ui.screens

import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.withStableCardColors

internal fun <T> draftValue(base: T, local: T, remote: T): T = if (local == base) remote else local

internal fun MultiWebConfig.editorValues() = copy(
    sites = withStableCardColors(),
    appearance = appearance ?: MultiWebAppearance()
)

internal fun mergeMultiWebDraft(base: MultiWebConfig, local: MultiWebConfig, remote: MultiWebConfig): MultiWebConfig {
    val old = base.editorValues()
    val next = remote.editorValues()
    return next.copy(
        sites = mergeSites(old.sites, local.sites, next.sites),
        appearance = mergeStyle(old.appearance!!, local.appearance ?: MultiWebAppearance(), next.appearance!!),
        displayMode = draftValue(old.displayMode, local.displayMode, next.displayMode),
        refreshInterval = draftValue(old.refreshInterval, local.refreshInterval, next.refreshInterval),
        showSiteIcons = draftValue(old.showSiteIcons, local.showSiteIcons, next.showSiteIcons),
        cardColumns = draftValue(old.cardColumns, local.cardColumns, next.cardColumns),
        drawerColumns = draftValue(old.drawerColumns, local.drawerColumns, next.drawerColumns),
        drawerEntry = draftValue(old.drawerEntry, local.drawerEntry, next.drawerEntry),
        drawerFabAnchor = draftValue(old.drawerFabAnchor, local.drawerFabAnchor, next.drawerFabAnchor),
        cardAspectRatio = draftValue(old.cardAspectRatio, local.cardAspectRatio, next.cardAspectRatio),
        sitesUseOwnConfig = draftValue(old.sitesUseOwnConfig, local.sitesUseOwnConfig, next.sitesUseOwnConfig),
        startTab = draftValue(old.startTab, local.startTab, next.startTab),
        startSiteId = draftValue(old.startSiteId, local.startSiteId, next.startSiteId),
        independentSessions = draftValue(old.independentSessions, local.independentSessions, next.independentSessions),
    )
}

private fun mergeStyle(old: MultiWebAppearance, local: MultiWebAppearance, next: MultiWebAppearance) =
    next.copy(
        background = draftValue(old.background, local.background, next.background),
        backgroundColor = draftValue(old.backgroundColor, local.backgroundColor, next.backgroundColor),
        showDomains = draftValue(old.showDomains, local.showDomains, next.showDomains),
        followPageColor = draftValue(old.followPageColor, local.followPageColor, next.followPageColor),
        tabContent = draftValue(old.tabContent, local.tabContent, next.tabContent),
        tabWidth = draftValue(old.tabWidth, local.tabWidth, next.tabWidth),
        tabIndicator = draftValue(old.tabIndicator, local.tabIndicator, next.tabIndicator),
        tabBackground = draftValue(old.tabBackground, local.tabBackground, next.tabBackground),
        hideTabsOnScroll = draftValue(old.hideTabsOnScroll, local.hideTabsOnScroll, next.hideTabsOnScroll),
        swipeEnabled = draftValue(old.swipeEnabled, local.swipeEnabled, next.swipeEnabled),
        swipeArea = draftValue(old.swipeArea, local.swipeArea, next.swipeArea),
        preferSiteSwitch = draftValue(old.preferSiteSwitch, local.preferSiteSwitch, next.preferSiteSwitch),
        tabAnimation = draftValue(old.tabAnimation, local.tabAnimation, next.tabAnimation),
        loopTabs = draftValue(old.loopTabs, local.loopTabs, next.loopTabs),
        reselectAction = draftValue(old.reselectAction, local.reselectAction, next.reselectAction),
        cardRadius = draftValue(old.cardRadius, local.cardRadius, next.cardRadius),
        cardSpacing = draftValue(old.cardSpacing, local.cardSpacing, next.cardSpacing),
        coverPercent = draftValue(old.coverPercent, local.coverPercent, next.coverPercent),
        coverScale = draftValue(old.coverScale, local.coverScale, next.coverScale),
        cardTitle = draftValue(old.cardTitle, local.cardTitle, next.cardTitle),
        cardShadow = draftValue(old.cardShadow, local.cardShadow, next.cardShadow),
        cardBorder = draftValue(old.cardBorder, local.cardBorder, next.cardBorder),
        cardOpacity = draftValue(old.cardOpacity, local.cardOpacity, next.cardOpacity),
        drawerEnd = draftValue(old.drawerEnd, local.drawerEnd, next.drawerEnd),
        drawerWidth = draftValue(old.drawerWidth, local.drawerWidth, next.drawerWidth),
        drawerGesture = draftValue(old.drawerGesture, local.drawerGesture, next.drawerGesture),
        drawerSearch = draftValue(old.drawerSearch, local.drawerSearch, next.drawerSearch),
        drawerFavorites = draftValue(old.drawerFavorites, local.drawerFavorites, next.drawerFavorites),
    )

private fun mergeSites(base: List<MultiWebSite>, local: List<MultiWebSite>, remote: List<MultiWebSite>): List<MultiWebSite> {
    if (base == local) return remote
    if (base == remote) return local
    val before = base.associateBy { it.id }
    val mine = local.associateBy { it.id }
    val after = remote.associateBy { it.id }
    val order = if (mine.keys.toList() == before.keys.toList()) after.keys + mine.keys else mine.keys + after.keys
    return order.mapNotNull { id ->
        val old = before[id]
        val current = mine[id]
        val next = after[id]
        when {
            old == null -> current ?: next
            current == null -> null
            next == null -> current.takeUnless { it.copy(sortIndex = old.sortIndex) == old }
            else -> next.copy(
                name = draftValue(old.name, current.name, next.name),
                url = draftValue(old.url, current.url, next.url),
                faviconUrl = draftValue(old.faviconUrl, current.faviconUrl, next.faviconUrl),
                artwork = draftValue(old.artwork, current.artwork, next.artwork),
                enabled = draftValue(old.enabled, current.enabled, next.enabled)
            )
        }
    }.mapIndexed { index, site -> site.copy(sortIndex = index) }
}
