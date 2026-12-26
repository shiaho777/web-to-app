package com.webtoapp.data.model

import java.io.File

data class MultiWebPicture(
    val asset: String = "",
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    @Transient val pickedUri: String? = null,
    val fetched: Boolean = false
) {
    fun hasStoredAsset(): Boolean = assetName.matches(asset)

    fun file(root: File): File {
        require(hasStoredAsset())
        return File(File(root, DIRECTORY), asset)
    }

    fun packagedPath(): String {
        require(hasStoredAsset())
        return "multi_web/$DIRECTORY/$asset"
    }

    companion object {
        const val DIRECTORY = ".wta-multiweb-art"
        private val assetName = Regex("[a-f0-9]{64}\\.webp")
    }
}

data class MultiWebAppearance(
    val background: MultiWebPicture? = null,
    val backgroundColor: String = "",
    val showDomains: Boolean = true,
    val followPageColor: Boolean = true,
    val tabContent: String = "AUTO",
    val tabWidth: String = "AUTO",
    val tabIndicator: String = "AUTO",
    val tabBackground: String = "AUTO",
    val hideTabsOnScroll: Boolean = false,
    val swipeEnabled: Boolean? = null,
    val swipeArea: String = "PAGE",
    val preferSiteSwitch: Boolean = false,
    val tabAnimation: String = "AUTO",
    val loopTabs: Boolean = false,
    val reselectAction: String = "NONE",
    val cardRadius: Int = 12,
    val cardSpacing: Int = 8,
    val coverPercent: Int = 100,
    val coverScale: String = "CROP",
    val cardTitle: String = "BOTTOM",
    val cardShadow: Int = 0,
    val cardBorder: Boolean = false,
    val cardOpacity: Int = 100,
    val drawerEnd: Boolean = false,
    val drawerWidth: Int = 0,
    val drawerGesture: String = "OFF",
    val drawerSearch: Boolean = true,
    val drawerFavorites: Boolean = true
) {
    fun canSwipe(top: Boolean) = swipeEnabled ?: top

    fun animation(top: Boolean) = when (tabAnimation) {
        "SLIDE", "FADE", "NONE" -> tabAnimation
        else -> if (top || canSwipe(top)) "SLIDE" else "NONE"
    }

    fun backgroundMode(top: Boolean) = when (tabBackground) {
        "PAGE", "THEME", "CUSTOM" -> tabBackground
        else -> if (top && followPageColor) "PAGE" else "CUSTOM"
    }

    fun contentMode(icons: Boolean) = when (tabContent) {
        "BOTH", "ICONS", "TEXT" -> tabContent
        else -> if (icons) "BOTH" else "TEXT"
    }

    fun indicator(top: Boolean) = when (tabIndicator) {
        "DOT", "LINE", "FILL" -> tabIndicator
        else -> if (top) "DOT" else "FILL"
    }

    fun customizedCards() = cardRadius != 12 || cardBorder || cardShadow != 0 ||
        cardOpacity != 100 || cardTitle != "BOTTOM"
}

data class MultiWebSiteArtwork(
    val icon: MultiWebPicture? = null,
    val cover: MultiWebPicture? = null,
    val accent: String = "",
    val legacyPaletteIndex: Int? = null
)

internal fun MultiWebConfig.withStableCardColors(): List<MultiWebSite> {
    if (appearance != null) return sites
    val originalOrder = sites.filter { it.enabled }.mapIndexed { index, site -> site.id to index }.toMap()
    return sites.mapIndexed { index, site ->
        val art = site.artwork ?: MultiWebSiteArtwork()
        site.copy(artwork = art.copy(legacyPaletteIndex = art.legacyPaletteIndex ?: originalOrder[site.id] ?: index))
    }
}
