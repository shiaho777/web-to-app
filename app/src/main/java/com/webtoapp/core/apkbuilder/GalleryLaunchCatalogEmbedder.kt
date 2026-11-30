package com.webtoapp.core.apkbuilder

import com.webtoapp.core.crypto.AssetEncryptor
import com.webtoapp.core.shell.GalleryLaunchCatalog
import com.webtoapp.util.GsonProvider
import java.util.zip.ZipOutputStream

internal fun embedGalleryLaunchCatalog(zip: ZipOutputStream, config: ApkConfig, encryptor: AssetEncryptor?) {
    if (!config.gallery.useLaunchCatalog) return
    config.gallery.items.sortedBy { it.sortIndex }.chunked(GalleryLaunchCatalog.PAGE_SIZE)
        .forEachIndexed { index, page ->
            val path = GalleryLaunchCatalog.path(index)
            val bytes = GsonProvider.gson.toJson(page).toByteArray(Charsets.UTF_8)
            if (encryptor == null) ZipUtils.writeEntryDeflated(zip, "assets/$path", bytes)
            else ZipUtils.writeEntryDeflated(zip, "assets/$path.enc", encryptor.encrypt(bytes, path))
        }
}
