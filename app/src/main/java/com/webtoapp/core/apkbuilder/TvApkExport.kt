package com.webtoapp.core.apkbuilder

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import java.io.ByteArrayOutputStream
import java.io.File

internal object TvApkExport {
    const val CURSOR_ID = "wta-tv-dpad-cursor"

    fun cursor(context: Context): EmbeddedPlugin {
        fun asset(name: String) = context.assets.open("tv-dpad-cursor/$name").bufferedReader().use { it.readText() }
        return EmbeddedPlugin(
            id = CURSOR_ID,
            name = "TV D-Pad Cursor",
            matches = listOf(EmbeddedMatchPattern("*")),
            runAt = "DOCUMENT_START",
            toolbar = false,
            permissions = listOf("STORAGE"),
            mainJs = asset("main.js"),
            css = asset("style.css")
        )
    }

    fun bannerPath(context: Context, template: File): String {
        val pm = context.packageManager
        val info = checkNotNull(pm.getPackageArchiveInfo(template.path, PackageManager.GET_ACTIVITIES))
        val launcher = checkNotNull(info.activities?.singleOrNull { it.name == "com.webtoapp.ui.shell.TvLauncher" }) {
            "Shell template is missing the Android TV launcher"
        }
        val app = launcher.applicationInfo.apply {
            sourceDir = template.path
            publicSourceDir = template.path
        }
        val value = TypedValue()
        pm.getResourcesForApplication(app).getValue(launcher.banner, value, true)
        return checkNotNull(value.string).toString()
    }

    fun banner(icon: Bitmap, name: String): ByteArray {
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(28, 32, 40))
        val size = 100f / maxOf(icon.width, icon.height)
        val halfWidth = icon.width * size / 2
        val halfHeight = icon.height * size / 2
        canvas.drawBitmap(icon, null, RectF(160 - halfWidth, 68 - halfHeight, 160 + halfWidth, 68 + halfHeight),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = 25f
            textAlign = Paint.Align.CENTER
        }
        val label = TextUtils.ellipsize(name, paint, 292f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(label, 160f, 155f, paint)
        return ByteArrayOutputStream().use { bytes ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
            bitmap.recycle()
            bytes.toByteArray()
        }
    }
}
