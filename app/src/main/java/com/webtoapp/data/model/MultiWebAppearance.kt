package com.webtoapp.data.model

import java.io.File

data class MultiWebPicture(
    val asset: String = "",
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    @Transient val pickedUri: String? = null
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
    val followPageColor: Boolean = true
)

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
