package com.webtoapp.core.shell

internal object GalleryLaunchCatalog {
    const val PAGE_SIZE = 96
    const val MINIMUM_ITEMS = PAGE_SIZE * 2

    fun path(page: Int): String = "wta_startup/gallery/v1/$page.json"
}
