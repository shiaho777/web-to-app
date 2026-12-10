package com.webtoapp.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.util.BoundedBitmaps.toBoundedBitmap
import java.io.File
import java.io.IOException
import java.security.DigestOutputStream
import java.security.MessageDigest

internal suspend fun MultiWebConfig.materializeArtwork(context: Context, previous: File?, destination: File): MultiWebConfig {
    suspend fun store(picture: MultiWebPicture?, maxSize: Int, label: String): MultiWebPicture? {
        if (picture == null) return null
        val source = picture.pickedUri
        val dir = File(destination, MultiWebPicture.DIRECTORY).apply { mkdirs() }
        if (source == null) {
            val old = previous?.let(picture::file)
            if (old == null || !old.isFile) throw IOException("$label · ${Strings.cannotOpenImage}")
            val target = picture.file(destination)
            if (!target.exists()) old.copyTo(target)
            return picture
        }
        val uri = Uri.parse(source)
        require(uri.scheme in listOf("content", "file", "android.resource"))
        val image = context.imageLoader.execute(
            ImageRequest.Builder(context).data(uri).size(maxSize, maxSize).allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build()
        ).drawable?.toBoundedBitmap(maxSize) ?: throw IOException("$label · ${Strings.cannotOpenImage}")
        val temp = File.createTempFile("import-", ".tmp", dir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            DigestOutputStream(temp.outputStream(), digest).use { out ->
                @Suppress("DEPRECATION")
                if (!image.compress(Bitmap.CompressFormat.WEBP, 90, out)) throw IOException(label)
            }
            val saved = picture.copy(asset = digest.digest().joinToString("") { "%02x".format(it) } + ".webp", pickedUri = null)
            val target = saved.file(destination)
            if (!target.exists() && !temp.renameTo(target)) throw IOException(label)
            return saved
        } finally {
            temp.delete()
        }
    }

    return copy(
        appearance = appearance?.copy(background = store(appearance.background, 2048, Strings.multiWebBackground)),
        sites = sites.map { site ->
            val art = site.artwork
            site.copy(artwork = art?.copy(
                icon = store(art.icon, 256, "${site.name} · ${Strings.icon}"),
                cover = store(art.cover, 1280, "${site.name} · ${Strings.multiWebCover}")
            ))
        }
    )
}
