package com.webtoapp.ui.widget

import android.content.res.Configuration
import kotlinx.coroutines.flow.first
import com.webtoapp.ui.theme.tonalSurfaces
import com.webtoapp.ui.appearance.appearanceColors
import com.webtoapp.ui.appearance.AppearanceStore
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.AtomicFile
import com.webtoapp.util.BoundedBitmaps
import com.webtoapp.util.GsonProvider
import java.io.File
import java.io.IOException
import java.util.UUID

internal class WidgetStore(private val context: Context) {
    private companion object {
        val files = Any()
    }

    private val prefs = context.getSharedPreferences("desktop_cards", Context.MODE_PRIVATE)
    private val root = File(context.filesDir, "desktop_cards")

    suspend fun factsFor(card: DesktopCard): WidgetFacts? {
        if (card.layers.none { it.template != null }) return null
        val facts = WidgetFacts.read(context, card.layers.any { it.template?.type == TemplateType.DEVICE })
        if (card.layers.none { it.template?.color == -1 }) return facts
        val appearance = AppearanceStore(context.applicationContext).settings.first()
        val colors = context.appearanceColors(appearance.key, appearance.tint)
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val dark = appearance.darkMode.isDark(night == Configuration.UI_MODE_NIGHT_YES)
        return facts.copy(palette = (if (dark) colors.dark else colors.light).tonalSurfaces())
    }

    fun saveEditor(card: DesktopCard): DesktopCard = synchronized(files) {
        card.retainChecks(get(card.id)).also { save(it) }
    }

    fun toggleHabit(id: Int, key: String, day: Int): DesktopCard? = synchronized(files) {
        if (binding(id) != key) return null
        val current = get(key) ?: return null
        if (current.habit == null) return null
        current.checkIn(day).copy(lastUpdate = System.currentTimeMillis()).also { save(it) }
    }

    fun cards() = prefs.all.keys.filter { it.startsWith("card:") }
        .mapNotNull { get(it.removePrefix("card:")) }.sortedByDescending { it.lastUpdate }

    fun get(key: String): DesktopCard? = prefs.getString("card:$key", null)?.let {
        GsonProvider.gson.fromJson(it, DesktopCard::class.java)
    }

    fun save(card: DesktopCard) = synchronized(files) {
        check(prefs.edit().putString("card:${card.id}", GsonProvider.gson.toJson(card)).commit())
    }

    fun refreshImage(card: DesktopCard, layer: WidgetLayer, image: Bitmap): Boolean = synchronized(files) {
        if (get(card.id) != card) return false
        write(card.id, layer.id, image)
        true
    }

    fun finishRefresh(card: DesktopCard, failed: Boolean) = synchronized(files) {
        if (get(card.id) == card) {
            save(card.copy(failed = failed, lastUpdate = if (failed) card.lastUpdate else System.currentTimeMillis()))
        }
    }

    fun binding(id: Int): String? = prefs.getString("binding:$id", null)

    fun bind(id: Int, key: String) {
        check(prefs.edit().putString("binding:$id", key).commit())
    }

    fun unbind(ids: IntArray) {
        val edit = prefs.edit()
        ids.forEach { edit.remove("binding:$it") }
        edit.apply()
    }

    fun ids() = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, DesktopWidgetProvider::class.java))

    fun remove(card: DesktopCard) = synchronized(files) {
        check(prefs.edit().remove("card:${card.id}").commit())
        directory(card.id).deleteRecursively()
    }

    private fun directory(key: String) = File(root, UUID.fromString(key).toString())

    private fun asset(key: String, layer: String, suffix: String) =
        File(directory(key), "${UUID.fromString(layer)}.$suffix")

    fun read(key: String, layer: String, limit: Int): Bitmap = synchronized(files) {
        val file = AtomicFile(asset(key, layer, "png"))
        BoundedBitmaps.decodeReopenableBitmap(limit) { file.openRead() } ?: throw IOException()
    }

    fun html(key: String, layer: String) = asset(key, layer, "html").readText()

    fun write(key: String, layer: String, image: Bitmap, html: String? = null) = synchronized(files) {
        directory(key).mkdirs()
        if (html != null) asset(key, layer, "html").writeText(html)
        val file = AtomicFile(asset(key, layer, "png"))
        val output = file.startWrite()
        try {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException()
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
    }

    fun prune(key: String) = synchronized(files) {
        val saved = get(key)
        if (saved == null) {
            directory(key).deleteRecursively()
        } else {
            val keep = saved.layers.map { it.id }.toSet()
            directory(key).listFiles()?.filter { it.name.substringBefore('.') !in keep }?.forEach { it.delete() }
        }
    }
}
