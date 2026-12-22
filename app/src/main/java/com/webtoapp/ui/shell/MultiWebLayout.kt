package com.webtoapp.ui.shell

internal const val MULTI_WEB_DEFAULT_CARD_COLUMNS = 2
internal const val MULTI_WEB_MAX_CARD_COLUMNS = 4
internal const val MULTI_WEB_DEFAULT_DRAWER_COLUMNS = 1
internal const val MULTI_WEB_MAX_DRAWER_COLUMNS = 3
internal const val MULTI_WEB_DEFAULT_CARD_ASPECT = 1.2f

internal const val MULTI_WEB_START_LAST = "LAST"

internal const val MULTI_WEB_START_SITE = "SITE"
internal const val MULTI_WEB_MIN_CARD_ASPECT = 0.9f
internal const val MULTI_WEB_MAX_CARD_ASPECT = 3.2f

internal const val MULTI_WEB_DRAWER_ENTRY_FLOATING = "FLOATING"
internal const val MULTI_WEB_DRAWER_ENTRY_BAR = "BAR"
internal const val MULTI_WEB_FAB_ANCHOR_TOP_END = "TOP_END"
internal const val MULTI_WEB_FAB_ANCHOR_BOTTOM_START = "BOTTOM_START"

internal fun resolvedGridColumns(raw: Int, default: Int, max: Int): Int {
    val value = if (raw <= 0) default else raw
    return value.coerceIn(1, max)
}

internal fun resolvedCardAspect(raw: Float): Float {
    if (raw.isNaN() || raw <= 0f) return MULTI_WEB_DEFAULT_CARD_ASPECT
    return raw.coerceIn(MULTI_WEB_MIN_CARD_ASPECT, MULTI_WEB_MAX_CARD_ASPECT)
}

internal fun drawerSheetWidthDp(columns: Int, screenWidthDp: Int = Int.MAX_VALUE): Int = when (
    resolvedGridColumns(columns, MULTI_WEB_DEFAULT_DRAWER_COLUMNS, MULTI_WEB_MAX_DRAWER_COLUMNS)
) {
    1 -> 300
    2 -> 440
    else -> 560
}.coerceAtMost((screenWidthDp - 48).coerceAtLeast(200))

internal data class SiteCardMetrics(
    val iconDp: Int,
    val paddingDp: Int,
    val cornerDp: Int
)

internal fun siteCardMetrics(columns: Int, aspect: Float): SiteCardMetrics {
    val cols = resolvedGridColumns(columns, MULTI_WEB_DEFAULT_CARD_COLUMNS, MULTI_WEB_MAX_CARD_COLUMNS)
    val ratio = resolvedCardAspect(aspect)
    val compact = cols >= 3 || ratio >= 2f
    val tight = ratio >= 2.2f || cols >= 4
    return SiteCardMetrics(
        iconDp = if (tight) 28 else if (compact) 34 else 44,
        paddingDp = if (tight) 10 else if (compact) 12 else 16,
        cornerDp = if (compact) 14 else 20
    )
}

internal fun resolveMultiWebStartSiteId(
    startTab: String,
    startSiteId: String,
    siteIds: List<String>,
    resumedSiteId: String?
): String? {
    if (siteIds.isEmpty()) return null
    if (startTab == MULTI_WEB_START_SITE) {
        return startSiteId.takeIf { it in siteIds } ?: siteIds.first()
    }
    return resumedSiteId?.takeIf { it in siteIds }
}

internal fun <T> moveListItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex) return items
    if (fromIndex !in items.indices || toIndex !in items.indices) return items
    val next = items.toMutableList()
    val moved = next.removeAt(fromIndex)
    next.add(toIndex, moved)
    return next
}
