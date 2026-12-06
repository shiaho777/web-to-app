package com.webtoapp.core.iconeditor

import android.content.Context
import android.graphics.Typeface
import java.util.Locale

internal data class MaterialSymbol(val codepoint: Int, val names: List<String>) {
    val name: String = names.firstOrNull(commonKeywords::containsKey) ?: names.first()
    val searchNames = names.map { it.replace('_', ' ') } + names.flatMap { commonKeywords[it].orEmpty() }
}

internal class MaterialSymbolCatalog private constructor(
    val typeface: Typeface,
    val symbols: List<MaterialSymbol>,
    val suggested: List<MaterialSymbol>
) {
    fun search(query: String): List<MaterialSymbol> {
        val normalized = query.lowercase(Locale.ROOT).replace(wordSeparators, " ").trim()
        if (normalized.isBlank()) return symbols

        val words = normalized.split(' ')
        return symbols.mapNotNull { symbol ->
            val rank = when {
                normalized in symbol.searchNames -> 0
                symbol.searchNames.any { it.startsWith(normalized) } -> 1
                symbol.searchNames.any { name -> words.all { it in name } } -> 2
                else -> return@mapNotNull null
            }
            symbol to rank
        }.sortedBy { it.second }.map { it.first }
    }

    companion object {
        fun load(context: Context): MaterialSymbolCatalog {
            val namesByCodepoint = context.assets.open("material_symbols/rounded.codepoints").bufferedReader().useLines { lines ->
                lines.map { line ->
                    val (name, codepoint) = line.split(' ', limit = 2)
                    codepoint.toInt(16) to name
                }.groupBy({ it.first }, { it.second })
            }
            check(namesByCodepoint.isNotEmpty())
            val symbols = namesByCodepoint.map { (codepoint, names) -> MaterialSymbol(codepoint, names) }
            val byName = symbols.flatMap { symbol -> symbol.names.map { it to symbol } }.toMap()
            val suggested = listOf(
                "language", "home", "apps", "favorite", "star", "rocket_launch",
                "auto_stories", "photo_camera", "music_note", "shopping_bag", "terminal", "travel_explore",
                "cloud", "mail", "local_cafe", "sports_esports", "calendar_month", "pets",
                "sunny", "dark_mode", "work", "map", "storefront", "restaurant",
                "folder", "forum", "headphones", "palette", "eco", "lightbulb",
                "search", "flight", "videocam", "settings", "school", "lock",
                "local_florist", "schedule", "location_on", "extension", "code", "play_circle",
                "wifi", "notifications", "menu_book", "health_and_safety", "edit", "check_circle"
            ).mapNotNull(byName::get).distinct()
            return MaterialSymbolCatalog(
                typeface = Typeface.createFromAsset(context.assets, "material_symbols/rounded.ttf"),
                symbols = suggested + symbols.filterNot { it in suggested },
                suggested = suggested.ifEmpty { symbols.take(12) }
            )
        }
    }
}

private val wordSeparators = Regex("[\\s_-]+")

private val commonKeywords = mapOf(
    "apps" to listOf("应用", "工具"),
    "auto_stories" to listOf("书", "阅读"),
    "calendar_month" to listOf("日历", "日期"),
    "cloud" to listOf("云"),
    "code" to listOf("代码", "编程"),
    "dark_mode" to listOf("夜间", "月亮"),
    "favorite" to listOf("喜欢", "心"),
    "folder" to listOf("文件夹", "目录"),
    "home" to listOf("首页", "家", "主页"),
    "language" to listOf("地球", "网页", "网站", "浏览器", "语言"),
    "mail" to listOf("邮箱", "邮件", "信封"),
    "music_note" to listOf("音乐", "音符"),
    "notifications" to listOf("铃铛", "通知"),
    "pets" to listOf("宠物", "爪印"),
    "photo_camera" to listOf("摄影", "相机"),
    "rocket_launch" to listOf("火箭"),
    "schedule" to listOf("时间", "时钟"),
    "settings" to listOf("设置", "齿轮"),
    "shopping_bag" to listOf("购物", "购物袋"),
    "star" to listOf("星星", "星标"),
    "terminal" to listOf("终端"),
    "travel_explore" to listOf("旅行", "探索"),
    "videocam" to listOf("视频", "摄像机")
)
