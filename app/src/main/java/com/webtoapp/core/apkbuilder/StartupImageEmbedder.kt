package com.webtoapp.core.apkbuilder

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.util.zip.ZipOutputStream

internal fun embedStartupImage(zip: ZipOutputStream, image: File, assetName: String) {
    if (!image.extension.equals("png", true) || !supportsSampledPng(image)) return
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(image.absolutePath, bounds)
    val dimension = maxOf(bounds.outWidth, bounds.outHeight)
    if (dimension < 2304) return
    for (target in listOf(960, 1920)) {
        val options = BitmapFactory.Options()
        var sample = 1
        while (dimension / sample > target) sample *= 2
        if (sample < 2) continue
        options.inSampleSize = sample
        val decoded = BitmapFactory.decodeFile(image.absolutePath, options) ?: continue
        try {
            val output = ByteArrayOutputStream()
            if (decoded.compress(Bitmap.CompressFormat.PNG, 100, output) && output.size() <= minOf(8 * 1024 * 1024L, image.length() / 3)) {
                ZipUtils.writeEntryStoredSimple(zip, "assets/wta_startup/images/$assetName.$target.png", output.toByteArray())
            }
        } finally {
            decoded.recycle()
        }
    }
}

private fun supportsSampledPng(image: File): Boolean = runCatching {
    DataInputStream(image.inputStream().buffered()).use { input ->
        if (input.readLong() != 0x89504e470d0a1a0aUL.toLong()) return false
        var chunkCount = 0
        while (chunkCount++ < 128) {
            val size = input.readInt()
            val type = input.readInt()
            if (size < 0 || type in setOf(0x6163544c, 0x69434350, 0x67414d41, 0x6348524d, 0x65584966)) {
                return false
            }
            if (type == 0x49444154) return true
            if (input.skip(size.toLong() + 4) != size.toLong() + 4) return false
        }
        false
    }
}.getOrDefault(false)
