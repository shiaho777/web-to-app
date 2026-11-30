package com.webtoapp.ui.shell

import android.content.Context
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.shell.GalleryLaunchCatalog
import com.webtoapp.core.shell.GalleryShellItem
import com.webtoapp.util.GsonProvider

internal class PagedGalleryItems(context: Context, override val size: Int) : AbstractList<GalleryShellItem>() {
    private val decryptor = AssetDecryptor(context.applicationContext)
    private val pages = object : LinkedHashMap<Int, Array<GalleryShellItem>>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Array<GalleryShellItem>>?): Boolean = size > 3
    }

    override fun get(index: Int): GalleryShellItem {
        if (index !in indices) throw IndexOutOfBoundsException(index.toString())
        val page = index / GalleryLaunchCatalog.PAGE_SIZE
        return synchronized(pages) {
            val items = pages.getOrPut(page) {
                val json = decryptor.loadAssetAsString(GalleryLaunchCatalog.path(page))
                val decoded = GsonProvider.gson.fromJson(json, Array<GalleryShellItem>::class.java)
                check(decoded.size == minOf(size - page * GalleryLaunchCatalog.PAGE_SIZE, GalleryLaunchCatalog.PAGE_SIZE))
                decoded
            }
            items[index % GalleryLaunchCatalog.PAGE_SIZE]
        }
    }
}
